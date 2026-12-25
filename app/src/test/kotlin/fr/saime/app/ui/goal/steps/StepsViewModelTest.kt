package fr.saime.app.ui.goal.steps

import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cash.turbine.test
import fr.saime.app.data.health.FakeHealthConnect
import fr.saime.app.data.health.HealthReadPermission
import fr.saime.app.data.health.StepsSource
import fr.saime.app.sync.DaySync
import fr.saime.domain.repo.InMemoryDayRepository
import fr.saime.domain.repo.InMemoryEntryRepository
import fr.saime.domain.repo.InMemoryPlayerRepository
import fr.saime.domain.repo.InMemorySettingsRepository
import fr.saime.domain.time.FixedClock
import fr.saime.domain.usecase.RefreshDay
import java.time.Duration
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Le modèle de vue sur la vraie source de pas, face à un Health Connect simulé. La date est passée : Health Connect
 * refuse une mesure postérieure à l'heure réelle.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class StepsViewModelTest {

    private val clock = FixedClock("2026-12-23T15:00")
    private val today = clock.today()
    private val health = FakeHealthConnect()
    private val entries = InMemoryEntryRepository()
    private val refreshDay = RefreshDay(
        clock,
        InMemorySettingsRepository(),
        entries,
        InMemoryDayRepository(),
        InMemoryPlayerRepository(),
        setOf(StepsSource(health.connect, entries)),
        emptySet(),
    )
    private val viewModel = StepsViewModel(clock, entries, health.connect, DaySync(refreshDay))

    @BeforeTest
    fun setMain() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun resetMain() = Dispatchers.resetMain()

    @Test
    fun `accorder l'acces affiche les pas sans attendre la prochaine synchro`() = runTest {
        health.addSteps(6_200, "2026-12-23T14:00", "2026-12-23T14:30")
        health.granted = emptySet()
        viewModel.checkAccess()
        assertEquals(false, viewModel.canRead.value)
        viewModel.onAccessAnswered()
        assertNull(viewModel.day(today, 10_000).first().steps)

        health.granted = setOf(HealthReadPermission.STEPS)
        viewModel.onAccessAnswered()
        assertEquals(true, viewModel.canRead.value)
        assertEquals(6_200, viewModel.day(today, 10_000).first { it.steps != null }.steps)
    }

    @Test
    fun `une mesure devient ancienne ecran ouvert, sans nouvelle donnee`() = runTest {
        health.addSteps(6_200, "2026-12-23T14:00", "2026-12-23T14:30")
        refreshDay()
        viewModel.day(today, 10_000).test {
            assertFalse(awaitItem().stale)
            clock.advance(Duration.ofHours(2))
            assertTrue(awaitItem().stale)
        }
    }
}
