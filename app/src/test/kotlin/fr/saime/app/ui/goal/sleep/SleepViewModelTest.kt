package fr.saime.app.ui.goal.sleep

import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import fr.saime.domain.engine.sleep.NightCheck
import fr.saime.domain.engine.sleep.NightInput
import fr.saime.domain.engine.sleep.NightOrigin
import fr.saime.domain.model.Entry
import fr.saime.domain.model.EntryKeys
import fr.saime.domain.model.EntrySource
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalStatus
import fr.saime.domain.repo.InMemoryDayRepository
import fr.saime.domain.repo.InMemoryEntryRepository
import fr.saime.domain.repo.InMemoryPlayerRepository
import fr.saime.domain.repo.InMemorySettingsRepository
import fr.saime.domain.time.FixedClock
import fr.saime.domain.usecase.NightActions
import fr.saime.domain.usecase.RefreshDay
import fr.saime.domain.usecase.UserGesture
import java.time.LocalDate
import java.time.LocalTime
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Test

/** Le modèle de vue sur les vrais gestes, avec des dépôts en mémoire. */
@OptIn(ExperimentalCoroutinesApi::class)
class SleepViewModelTest {

    private val clock = FixedClock("2026-12-25T10:00")
    private val today = clock.today()
    private val settings = InMemorySettingsRepository()
    private val entries = InMemoryEntryRepository()
    private val days = InMemoryDayRepository()
    private val player = InMemoryPlayerRepository()
    private val refreshDay = RefreshDay(clock, settings, entries, days, player, emptySet(), emptySet())
    private val viewModel = SleepViewModel(
        clock,
        entries,
        settings,
        NightActions(clock, entries, UserGesture(clock, player, refreshDay)),
    )

    @BeforeTest
    fun setMain() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun resetMain() = Dispatchers.resetMain()

    private suspend fun ReceiveTurbine<NightState>.awaitNight(matches: (NightState) -> Boolean): NightState {
        while (true) awaitItem().takeIf(matches)?.let { return it }
    }

    private suspend fun status(goal: GoalId, date: LocalDate = today) = days.getDay(date)?.goals?.single { it.goal == goal }?.status

    @Test
    fun `une nuit saisie de 23 h 40 a 7 h dure 7 h 20, trop courte et trop tardive`() = runTest {
        // Saime est installée depuis hier : le coucher de cette nuit est celui d'hier.
        val yesterday = today.minusDays(1)
        settings.update { it.copy(startDate = yesterday) }
        refreshDay()
        viewModel.night(GoalId.SLEEP_DURATION, today).test {
            assertNull(awaitItem().night.origin)
            viewModel.save(today, NightInput(LocalTime.of(23, 40), LocalTime.of(7, 0)))
            val night = awaitNight { it.night.sleepMinutes != null && it.night.bedtime != null }.night
            assertEquals(440, night.sleepMinutes)
            assertEquals(LocalTime.of(7, 0), night.wake)
            assertEquals(NightOrigin.MANUAL, night.origin)
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(GoalStatus.MISSED, status(GoalId.SLEEP_DURATION))
        assertEquals(GoalStatus.MISSED, status(GoalId.BEDTIME, yesterday))
    }

    @Test
    fun `le coucher d'hier se saisit apres minuit avec la nuit de ce matin`() = runTest {
        val yesterday = today.minusDays(1)
        settings.update { it.copy(startDate = yesterday) }
        refreshDay()
        viewModel.night(GoalId.BEDTIME, yesterday).test {
            val asked = awaitItem()
            assertEquals(today, asked.wakeDate)
            assertFalse(asked.upcoming)
            viewModel.save(asked.wakeDate, NightInput(LocalTime.of(0, 30), LocalTime.of(8, 0)))
            assertEquals(450, awaitNight { it.night.bedtime == LocalTime.of(0, 30) }.night.sleepMinutes)
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(GoalStatus.MET, status(GoalId.SLEEP_DURATION))
        assertEquals(GoalStatus.MISSED, status(GoalId.BEDTIME, yesterday))
        assertEquals(GoalStatus.PENDING, status(GoalId.BEDTIME))

        // Celui de ce soir attend la nuit qui vient.
        viewModel.night(GoalId.BEDTIME, today).test {
            val tonight = awaitItem()
            assertEquals(today.plusDays(1), tonight.wakeDate)
            assertTrue(tonight.upcoming)
            assertNull(tonight.night.origin)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `effacer la correction rend la nuit de la montre`() = runTest {
        listOf(GoalId.SLEEP_DURATION to 470.0, GoalId.BEDTIME to 650.0).forEach { (goal, value) ->
            entries.put(
                Entry(0, goal, today, clock.now(), value, EntrySource.HEALTH_CONNECT, EntryKeys.NIGHT),
            )
        }
        viewModel.night(GoalId.SLEEP_DURATION, today).test {
            val watch = awaitItem().night
            assertEquals(NightOrigin.WATCH, watch.origin)
            viewModel.save(today, NightInput(LocalTime.of(0, 30), LocalTime.of(8, 0)))
            assertEquals(450, awaitNight { it.night.bedtime == LocalTime.of(0, 30) }.night.sleepMinutes)
            viewModel.clearCorrection(today)
            assertEquals(watch, awaitNight { it.night.origin == NightOrigin.WATCH }.night)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `une saisie incoherente n'enregistre rien`() = runTest {
        val refused = mapOf(
            NightInput(LocalTime.of(8, 0), LocalTime.of(7, 0)) to NightCheck.Invalid.WAKE_BEFORE_BEDTIME,
            NightInput(LocalTime.of(15, 0), LocalTime.of(8, 0)) to NightCheck.Invalid.TOO_LONG,
            NightInput(LocalTime.of(23, 0), LocalTime.of(11, 0)) to NightCheck.Invalid.NOT_OVER,
        )
        refused.forEach { (input, reason) ->
            assertEquals(reason, viewModel.check(today, input))
            viewModel.save(today, input)
        }
        assertEquals(emptyList(), entries.getDay(today))
    }
}
