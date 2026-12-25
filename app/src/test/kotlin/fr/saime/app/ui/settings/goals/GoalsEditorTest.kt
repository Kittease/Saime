package fr.saime.app.ui.settings.goals

import fr.saime.domain.engine.settings.GoalsEdit
import fr.saime.domain.engine.settings.NumberSetting
import fr.saime.domain.model.Celebration
import fr.saime.domain.model.Entry
import fr.saime.domain.model.EntrySource
import fr.saime.domain.model.GoalId
import fr.saime.domain.repo.InMemoryDayRepository
import fr.saime.domain.repo.InMemoryEntryRepository
import fr.saime.domain.repo.InMemoryPlayerRepository
import fr.saime.domain.repo.InMemorySettingsRepository
import fr.saime.domain.source.DayListener
import fr.saime.domain.time.FixedClock
import fr.saime.domain.usecase.GoalSettingsActions
import fr.saime.domain.usecase.RefreshDay
import fr.saime.domain.usecase.UserGesture
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class GoalsEditorTest {
    private val dispatcher = StandardTestDispatcher()
    private val clock = FixedClock("2026-12-25T10:00")
    private val settings = InMemorySettingsRepository()
    private val entries = InMemoryEntryRepository()
    private val player = InMemoryPlayerRepository()
    private var refreshes = 0
    private val refreshDay = RefreshDay(
        clock, settings, entries, InMemoryDayRepository(), player, emptySet(),
        setOf(DayListener { _, _ -> refreshes++ }),
    )
    private val editor by lazy {
        GoalsEditor(GoalSettingsActions(clock, settings, refreshDay, UserGesture(clock, player, refreshDay)))
    }

    @BeforeTest
    fun setMain() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun resetMain() = Dispatchers.resetMain()

    private fun step(up: Boolean, times: Int) =
        repeat(times) { editor.edit(GoalsEdit.Step(NumberSetting.STEPS, up)) }

    @Test
    fun `une rafale d'appuis s'enregistre tout de suite et ne recalcule la journee qu'une fois`() = runTest(dispatcher) {
        refreshDay()
        step(up = false, times = 4)
        runCurrent()
        assertEquals(8_000, settings.get().targets.steps)
        assertEquals(1, refreshes)

        advanceTimeBy(GoalsEditor.QUIET_MILLIS + 1)
        assertEquals(2, refreshes)
        assertEquals(8_000.0, refreshDay.latest.value!!.today.goals.single { it.goal == GoalId.STEPS }.target)
    }

    @Test
    fun `une cible seulement traversee ne fait rien feter`() = runTest(dispatcher) {
        entries.put(Entry(0, GoalId.STEPS, clock.today(), clock.now(), 9_200.0, EntrySource.MANUAL))
        refreshDay()
        step(up = false, times = 2)
        advanceTimeBy(100)
        step(up = true, times = 1)
        advanceTimeBy(GoalsEditor.QUIET_MILLIS + 1)

        assertEquals(9_500, settings.get().targets.steps)
        assertEquals(emptyList(), player.get().pendingCelebrations.filterIsInstance<Celebration.GoalMet>())
    }

    @Test
    fun `un changement refuse ne recalcule rien`() = runTest(dispatcher) {
        refreshDay()
        editor.edit(GoalsEdit.Resume)
        advanceTimeBy(GoalsEditor.QUIET_MILLIS + 1)
        assertEquals(1, refreshes)
    }
}
