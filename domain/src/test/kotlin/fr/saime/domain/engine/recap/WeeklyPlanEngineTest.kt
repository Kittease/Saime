package fr.saime.domain.engine.recap

import fr.saime.domain.model.ChosenPlan
import fr.saime.domain.model.DayOutcome
import fr.saime.domain.model.DaySummary
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalProgress
import fr.saime.domain.model.GoalStatus
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class WeeklyPlanEngineTest {
    private val monday = LocalDate.of(2026, 12, 21)
    private val sunday = monday.plusDays(6)
    private val nextMonday = monday.plusWeeks(1)
    private val water = ChosenPlan(monday, "water_2")

    private fun recap(weakest: GoalId?) = WeeklyRecap(
        weekStart = monday,
        validated = DayCount(3, 7, 7, null),
        perfect = DayCount(0, 7, 7, null),
        xp = 0,
        goals = emptyList(),
        weakest = weakest,
        bestProgress = null,
        trend = WeekTrend.NO_COMPARISON,
        awaitsBedtime = false,
        message = "",
    )

    private fun day(date: LocalDate, goals: Collection<GoalId> = GoalId.entries) = DaySummary(
        date = date,
        goals = goals.map { GoalProgress(it, GoalStatus.PENDING, 0.0, 1.0, 0f, halfDone = false) },
        metCount = 0,
        activeCount = goals.size,
        threshold = 5,
        closed = false,
        paused = false,
        outcome = DayOutcome.IN_PROGRESS,
        xp = 0,
    )

    @Test
    fun `trois plans pour l'objectif le plus faible, aucun choisi d'avance`() {
        val choice = assertNotNull(WeeklyPlanEngine.choice(recap(GoalId.SPORT), emptyList(), sunday))
        assertEquals(PlanChoice(GoalId.SPORT, WeeklyPlans.forGoal(GoalId.SPORT), null, true, nextMonday), choice)
    }

    @Test
    fun `sans objectif faible ni plan choisi, rien à proposer`() {
        assertNull(WeeklyPlanEngine.choice(recap(null), emptyList(), sunday))
    }

    @Test
    fun `le plan choisi reste affiché même si un autre objectif devient le plus faible`() {
        for (weakest in listOf(GoalId.WATER, GoalId.SPORT, null)) {
            val choice = assertNotNull(WeeklyPlanEngine.choice(recap(weakest), listOf(water), nextMonday))
            assertEquals(GoalId.WATER, choice.goal)
            assertEquals(WeeklyPlans.byId("water_2"), choice.chosen)
            assertEquals(3, choice.plans.size)
        }
    }

    @Test
    fun `le plan d'un autre bilan ne compte pas`() {
        val other = ChosenPlan(monday.minusWeeks(1), "water_2")
        assertNull(assertNotNull(WeeklyPlanEngine.choice(recap(GoalId.SPORT), listOf(other), sunday)).chosen)
    }

    @Test
    fun `le choix se ferme à la fin de la semaine où suivre le plan`() {
        val lastDay = nextMonday.plusDays(6)
        assertEquals(true, WeeklyPlanEngine.choice(recap(GoalId.SPORT), listOf(water), lastDay)?.open)

        val closed = assertNotNull(WeeklyPlanEngine.choice(recap(GoalId.SPORT), listOf(water), lastDay.plusDays(1)))
        assertEquals(false, closed.open)
        assertEquals(listOf(WeeklyPlans.byId("water_2")), closed.plans)
        assertNull(WeeklyPlanEngine.choice(recap(GoalId.SPORT), emptyList(), lastDay.plusDays(1)))
    }

    @Test
    fun `le rappel n'est annoncé que s'il est à venir`() {
        assertEquals(nextMonday, WeeklyPlanEngine.choice(recap(GoalId.SPORT), emptyList(), sunday)?.reminderOn)
        assertNull(assertNotNull(WeeklyPlanEngine.choice(recap(GoalId.SPORT), emptyList(), nextMonday)).reminderOn)
    }

    @Test
    fun `le plan se rappelle le lundi qui suit le bilan, et seulement ce jour-là`() {
        val reminded = (0L..21L).map(monday::plusDays)
            .filter { WeeklyPlanEngine.reminder(listOf(water), day(it)) != null }
        assertEquals(listOf(nextMonday), reminded)
        assertEquals("water_2", WeeklyPlanEngine.reminder(listOf(water), day(nextMonday))?.id)
    }

    @Test
    fun `pas de rappel pour un objectif désactivé ou un plan disparu`() {
        assertNull(WeeklyPlanEngine.reminder(listOf(water), day(nextMonday, GoalId.entries - GoalId.WATER)))
        assertNull(WeeklyPlanEngine.reminder(listOf(ChosenPlan(monday, "water_9")), day(nextMonday)))
    }

    @Test
    fun `une semaine est à venir, en cours jusqu'au dimanche, puis finie`() {
        fun phase(today: LocalDate) = WeeklyRecapEngine.phase(monday.plusDays(2), today)
        assertEquals(WeekPhase.UPCOMING, phase(monday.minusDays(1)))
        assertEquals(WeekPhase.IN_PROGRESS, phase(monday))
        assertEquals(WeekPhase.IN_PROGRESS, phase(sunday))
        assertEquals(WeekPhase.OVER, phase(nextMonday))
    }
}
