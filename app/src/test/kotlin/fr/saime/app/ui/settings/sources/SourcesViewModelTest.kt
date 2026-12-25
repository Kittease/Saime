package fr.saime.app.ui.settings.sources

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.saime.app.data.health.FakeHealthConnect
import fr.saime.app.data.health.HealthReadPermission
import fr.saime.app.data.health.StepsSource
import fr.saime.app.data.usage.UsageAccess
import fr.saime.app.notif.NotificationAccess
import fr.saime.app.screentime.WatchStarter
import fr.saime.app.screentime.WatchStats
import fr.saime.app.sync.DaySync
import fr.saime.app.sync.TodayStateHolder
import fr.saime.domain.engine.checkup.CheckIssue
import fr.saime.domain.engine.checkup.CheckItem
import fr.saime.domain.engine.checkup.CheckState
import fr.saime.domain.repo.InMemoryDayRepository
import fr.saime.domain.repo.InMemoryEntryRepository
import fr.saime.domain.repo.InMemoryPlayerRepository
import fr.saime.domain.repo.InMemorySettingsRepository
import fr.saime.domain.time.FixedClock
import fr.saime.domain.usecase.RefreshDay
import java.time.Duration
import java.time.LocalTime
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class SourcesViewModelTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val clock = FixedClock("2026-12-23T15:00")
    private val health = FakeHealthConnect()
    private val entries = InMemoryEntryRepository()
    private val settings = InMemorySettingsRepository()
    private val refreshDay = RefreshDay(
        clock,
        settings,
        entries,
        InMemoryDayRepository(),
        InMemoryPlayerRepository(),
        setOf(StepsSource(health.connect, entries)),
        emptySet(),
    )
    private val watch = WatchStarter(context, settings, NotificationAccess(context), WatchStats(clock))
    private val phone = PhoneCheck(
        context,
        health.connect,
        UsageAccess(context),
        NotificationAccess(context),
        entries,
        settings,
        watch,
        clock,
    )

    @BeforeTest
    fun setMain() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun resetMain() = Dispatchers.resetMain()

    private fun viewModel() = SourcesViewModel(phone, TodayStateHolder(refreshDay), DaySync(refreshDay), clock)

    private val SourcesViewModel.steps get() = checkNotNull(state.value).checkup[CheckItem.STEPS]

    @Test
    fun `une autorisation retirée se voit au retour sur la page`() = runTest {
        val viewModel = viewModel()
        assertEquals(CheckState.OK, viewModel.steps.state)

        health.granted -= HealthReadPermission.STEPS
        clock.advance(Duration.ofMinutes(5))
        viewModel.read()
        assertEquals(CheckIssue.ACCESS_MISSING, viewModel.steps.issue)
        assertEquals(LocalTime.of(15, 5), viewModel.state.value?.checkedAt?.toLocalTime())
    }

    @Test
    fun `tout vérifier relit les sources, en échec puis réparées`() = runTest {
        health.addSteps(900, "2026-12-23T09:00", "2026-12-23T09:30")
        val counted = health.aggregated
        health.aggregated = emptySet()
        val viewModel = viewModel()
        assertEquals(CheckState.OK, viewModel.steps.state)

        viewModel.verify()
        assertEquals(CheckIssue.STEPS_NOT_COUNTED, viewModel.steps.issue)

        health.aggregated = counted
        viewModel.verify()
        assertEquals(CheckState.OK, viewModel.steps.state)
        assertFalse(viewModel.checking.value)
    }

    @Test
    fun `un rafraîchissement venu d'ailleurs met la page à jour`() = runTest {
        health.addSteps(900, "2026-12-23T09:00", "2026-12-23T09:30")
        health.aggregated = emptySet()
        val viewModel = viewModel()
        refreshDay()
        assertEquals(CheckIssue.STEPS_NOT_COUNTED, viewModel.steps.issue)
    }
}
