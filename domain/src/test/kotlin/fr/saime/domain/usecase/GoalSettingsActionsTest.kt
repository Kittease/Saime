package fr.saime.domain.usecase

import fr.saime.domain.engine.settings.GoalsEdit
import fr.saime.domain.engine.settings.NumberSetting
import fr.saime.domain.model.DayOutcome
import fr.saime.domain.model.DaySummary
import fr.saime.domain.model.Entry
import fr.saime.domain.model.EntrySource
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.Settings
import fr.saime.domain.repo.InMemoryDayRepository
import fr.saime.domain.repo.InMemoryEntryRepository
import fr.saime.domain.repo.InMemoryPlayerRepository
import fr.saime.domain.repo.InMemorySettingsRepository
import fr.saime.domain.time.FixedClock
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class GoalSettingsActionsTest {
    private val today = LocalDate.of(2026, 12, 25)
    private val yesterday = today.minusDays(1)
    private val tomorrow = today.plusDays(1)

    private val clock = FixedClock(yesterday.atTime(12, 0))

    /** Trois objectifs manuels, tous demandés. */
    private val settings = InMemorySettingsRepository(
        Settings(
            enabledGoals = setOf(GoalId.STEPS, GoalId.READING, GoalId.WATER),
            validationThreshold = 3,
            startDate = yesterday,
        ),
    )
    private val entries = InMemoryEntryRepository()
    private val days = InMemoryDayRepository()
    private val player = InMemoryPlayerRepository()
    private val refreshDay = RefreshDay(clock, settings, entries, days, player, emptySet(), emptySet())
    private val actions = GoalSettingsActions(clock, settings, refreshDay, UserGesture(clock, player, refreshDay))

    private suspend fun fill(date: LocalDate, steps: Int = 10_000) {
        mapOf(GoalId.STEPS to steps, GoalId.READING to 1, GoalId.WATER to 2_000).forEach { (goal, value) ->
            entries.put(Entry(0, goal, date, clock.now(), value.toDouble(), EntrySource.MANUAL))
        }
    }

    private suspend fun lowerStepsTo8000() =
        repeat(4) { assertTrue(actions.edit(GoalsEdit.Step(NumberSetting.STEPS, up = false))) }

    private suspend fun apply() = assertIs<ActionResult.Applied>(actions.apply()).refresh
    private suspend fun day(date: LocalDate): DaySummary = days.getRange(date..date).single()
    private fun DaySummary.stepsTarget() = goals.single { it.goal == GoalId.STEPS }.target

    @Test
    fun `une nouvelle cible vaut pour aujourd'hui, pas pour les journées clôturées`() = runTest {
        fill(yesterday, steps = 8_500)
        refreshDay()
        clock.set(today.atTime(10, 0))
        refreshDay()
        val closed = day(yesterday)

        lowerStepsTo8000()
        val result = apply()

        assertEquals(8_000.0, result.today.stepsTarget())
        assertEquals(closed, day(yesterday))
        assertEquals(10_000.0, closed.stepsTarget())
    }

    @Test
    fun `un réglage changé juste après minuit ne touche pas la veille`() = runTest {
        fill(yesterday, steps = 8_500)
        refreshDay()
        // Aucun rafraîchissement depuis minuit : hier n'est pas encore clôturé.
        clock.set(today.atTime(0, 1))

        lowerStepsTo8000()
        apply()

        assertEquals(10_000.0, day(yesterday).stepsTarget())
        assertEquals(8_000.0, day(today).stepsTarget())
    }

    @Test
    fun `désactiver un objectif le retire de la journée et borne le seuil`() = runTest {
        actions.edit(GoalsEdit.SetEnabled(GoalId.READING, enabled = false))
        val result = apply().today

        assertEquals(listOf(GoalId.STEPS, GoalId.WATER), result.goals.map { it.goal })
        assertEquals(2, result.threshold)
    }

    @Test
    fun `un changement refusé ou sans effet n'enregistre rien`() = runTest {
        repeat(18) { assertTrue(actions.edit(GoalsEdit.Step(NumberSetting.STEPS, up = false))) }
        assertFalse(actions.edit(GoalsEdit.Step(NumberSetting.STEPS, up = false)))
        assertEquals(1_000, settings.get().targets.steps)
        assertFalse(actions.edit(GoalsEdit.SetFirstName("  ")))
    }

    @Test
    fun `une journée en pause n'avance ni ne casse la série`() = runTest {
        fill(yesterday)
        refreshDay()
        clock.set(today.atTime(10, 0))
        actions.edit(GoalsEdit.Pause())
        val paused = apply()
        assertTrue(paused.today.paused)
        assertEquals(1, paused.streak.current)

        clock.set(tomorrow.atTime(10, 0))
        val next = refreshDay()

        assertEquals(DayOutcome.PAUSED, day(today).outcome)
        assertEquals(1, next.streak.current)
        assertTrue(next.today.paused)
        assertEquals(paused.streak.freezeStock, next.streak.freezeStock)
    }

    @Test
    fun `reprendre après une nuit sans rafraîchissement laisse la veille en pause`() = runTest {
        fill(yesterday)
        refreshDay()
        clock.set(today.atTime(10, 0))
        actions.edit(GoalsEdit.Pause())
        apply()

        clock.set(tomorrow.atTime(10, 0))
        assertTrue(actions.edit(GoalsEdit.Resume))
        val resumed = apply()

        assertFalse(resumed.today.paused)
        assertEquals(DayOutcome.PAUSED, day(today).outcome)
        assertEquals(1, resumed.streak.current)
    }
}
