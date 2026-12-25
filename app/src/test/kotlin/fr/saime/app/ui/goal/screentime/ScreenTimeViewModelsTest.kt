package fr.saime.app.ui.goal.screentime

import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import fr.saime.app.data.usage.InstalledApp
import fr.saime.app.data.usage.InstalledApps
import fr.saime.app.data.usage.UsageSource
import fr.saime.app.sync.TodayStateHolder
import fr.saime.domain.engine.screentime.LostScreenTime
import fr.saime.domain.model.Entry
import fr.saime.domain.model.EntrySource
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.TrackedApp
import fr.saime.domain.repo.InMemoryDayRepository
import fr.saime.domain.repo.InMemoryEntryRepository
import fr.saime.domain.repo.InMemoryPlayerRepository
import fr.saime.domain.repo.InMemorySettingsRepository
import fr.saime.domain.source.AutoSource
import fr.saime.domain.source.SourceResult
import fr.saime.domain.time.FixedClock
import fr.saime.domain.usecase.RefreshDay
import fr.saime.domain.usecase.TrackedAppActions
import fr.saime.domain.usecase.UserGesture
import io.mockk.coEvery
import io.mockk.mockk
import java.time.LocalDate
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Test

/** Les deux modèles de vue sur les vrais cas d'usage : une source mesure 20 min dans chaque application suivie. */
@OptIn(ExperimentalCoroutinesApi::class)
class ScreenTimeViewModelsTest {

    private val clock = FixedClock("2026-12-25T10:00")
    private val settings = InMemorySettingsRepository()
    private val entries = InMemoryEntryRepository()
    private val player = InMemoryPlayerRepository()
    private var accessGranted = true
    private val refreshDay =
        RefreshDay(clock, settings, entries, InMemoryDayRepository(), player, setOf(UsageStub()), emptySet())
    private val actions = TrackedAppActions(settings, UserGesture(clock, player, refreshDay))

    private val insta = TrackedApp("com.instagram.android", "Instagram", limitMinutes = 15)
    private val youtube = InstalledApp("com.google.android.youtube", "YouTube")
    private val installed = mockk<InstalledApps> {
        coEvery { launchable() } returns listOf(InstalledApp(insta.packageName, insta.label), youtube)
    }

    private inner class UsageStub : AutoSource {
        override val id = UsageSource.ID
        override suspend fun isAvailable() = accessGranted
        override suspend fun refresh(days: List<LocalDate>): SourceResult {
            val apps = settings.get().trackedApps
            entries.putAll(
                apps.map {
                    Entry(
                        0, GoalId.SCREEN_TIME, clock.today(), clock.now(), 20.0,
                        EntrySource.USAGE_STATS, it.packageName,
                    )
                },
            )
            return SourceResult.Success(apps.size)
        }
    }

    @BeforeTest
    fun setMain() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun resetMain() = Dispatchers.resetMain()

    private suspend fun <T> ReceiveTurbine<T?>.awaitState(matches: (T) -> Boolean): T {
        while (true) awaitItem()?.takeIf(matches)?.let { return it }
    }

    @Test
    fun `le détail suit la mesure, la limite et l'accès`() = runTest {
        val viewModel = ScreenTimeViewModel(TodayStateHolder(refreshDay), entries, settings, mockk(), mockk())
        viewModel.state.test {
            assertNull(awaitItem())
            refreshDay()
            val over = awaitState<ScreenTimeState> { it.lost != null }
            assertEquals(LostScreenTime.DAY_WINNABLE, over.lost)
            assertEquals(20, over.apps.single().wholeMinutes)
            assertFalse(over.accessLost)

            actions.track(insta.copy(limitMinutes = 30))
            assertFalse(awaitState<ScreenTimeState> { it.lost == null }.apps.single().exceeded)

            // La dernière mesure compte encore, mais l'écran sait qu'elle est arrêtée.
            accessGranted = false
            refreshDay()
            assertEquals(20, awaitState<ScreenTimeState> { it.accessLost }.apps.single().wholeMinutes)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `une application change de groupe quand on la suit, puis revient`() = runTest {
        val viewModel = TrackedAppsViewModel(settings, installed, actions, mockk())
        viewModel.choices.test {
            assertEquals(listOf(youtube), awaitState<AppChoices> { it.others != null }.others)

            viewModel.track(TrackedApp(youtube.packageName, youtube.label, limitMinutes = 30))
            assertEquals(emptyList(), awaitState<AppChoices> { it.tracked.size == 2 }.others)

            viewModel.untrack(youtube.packageName)
            assertEquals(listOf(youtube), awaitState<AppChoices> { it.tracked == listOf(insta) }.others)
            cancelAndIgnoreRemainingEvents()
        }
    }
}
