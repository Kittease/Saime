package fr.saime.domain.usecase

import fr.saime.domain.engine.focus.FocusAction
import fr.saime.domain.engine.focus.completedCount
import fr.saime.domain.model.FocusSegmentKind
import fr.saime.domain.model.FocusStep
import fr.saime.domain.model.FocusTimer
import fr.saime.domain.repo.InMemoryDayRepository
import fr.saime.domain.repo.InMemoryEntryRepository
import fr.saime.domain.repo.InMemoryFocusRepository
import fr.saime.domain.repo.InMemoryPlayerRepository
import fr.saime.domain.repo.InMemorySettingsRepository
import fr.saime.domain.time.FixedClock
import java.time.Duration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class FocusActionsTest {
    private val clock = FixedClock("2026-12-25T10:00")
    private val settings = InMemorySettingsRepository()
    private val player = InMemoryPlayerRepository()
    private val days = InMemoryDayRepository()
    private val focus = InMemoryFocusRepository()
    private val refreshDay =
        RefreshDay(clock, settings, InMemoryEntryRepository(), days, player, emptySet(), emptySet())
    private val actions = FocusActions(clock, settings, focus, UserGesture(clock, player, refreshDay))

    private suspend fun completedToday() = focus.observeDay(clock.today()).first().completedCount

    @Test
    fun `un focus mené au bout est au journal du jour, sans rien changer à la journée`() = runTest {
        actions.perform(FocusAction.START)
        assertEquals(clock.now(), player.get().lastOpenedAt)
        clock.advance(Duration.ofMinutes(25))

        assertEquals(1, actions.sync().ended.size)

        assertEquals(1, completedToday())
        assertNull(days.getDay(clock.today()))
        assertEquals(emptyList(), player.get().xpBonuses)
    }

    @Test
    fun `une fin de segment n'est rendue qu'à un seul appelant`() = runTest {
        actions.perform(FocusAction.START)
        clock.advance(Duration.ofMinutes(25))

        val ends = List(5) { async { actions.sync() } }.awaitAll().sumOf { it.ended.size }

        assertEquals(1, ends)
        assertEquals(1, completedToday())
    }

    @Test
    fun `une synchro n'est pas une interaction`() = runTest {
        actions.sync()
        assertNull(player.get().lastOpenedAt)
    }

    @Test
    fun `changer un réglage règle d'abord ce qui est fini, et reste entre les bornes`() = runTest {
        actions.perform(FocusAction.START)
        clock.advance(Duration.ofMinutes(26))

        val change = actions.edit { it.copy(focusMinutes = 300, shortBreakMinutes = 20) }

        assertEquals(1, change.ended.size)
        assertEquals(90, settings.get().focus.focusMinutes)
        // La pause avait déjà commencé : elle garde sa durée d'avant.
        val running = assertIs<FocusTimer.Running>(focus.getTimer())
        assertEquals(FocusStep(FocusSegmentKind.SHORT_BREAK, 1), running.segment.step)
        assertEquals(300, running.segment.plannedSeconds)
    }
}
