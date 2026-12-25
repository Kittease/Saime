package fr.saime.domain.engine.journey

import fr.saime.domain.engine.day.measured
import fr.saime.domain.engine.streak.StreakEngine
import fr.saime.domain.model.DayOutcome
import fr.saime.domain.model.DaySummary
import fr.saime.domain.model.FreezeEvent
import fr.saime.domain.model.FreezeEventKind
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalProgress
import fr.saime.domain.model.GoalStatus
import java.time.LocalDate
import java.time.YearMonth
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class JourneyEngineTest {
    /** Un vendredi. */
    private val today = LocalDate.of(2026, 12, 25)
    private val december = YearMonth.of(2026, 12)

    private fun progress(goal: GoalId, status: GoalStatus, value: Double = 0.0) =
        GoalProgress(goal, status, value, target = 1.0, ratio = 0f, halfDone = false)

    private fun day(
        date: LocalDate,
        outcome: DayOutcome = DayOutcome.VALIDATED,
        met: Int = 5,
        paused: Boolean = false,
    ) = DaySummary(
        date = date,
        goals = GoalId.entries.mapIndexed { i, goal ->
            progress(goal, if (i < met) GoalStatus.MET else GoalStatus.MISSED)
        },
        metCount = met,
        activeCount = 7,
        threshold = 5,
        closed = date < today,
        paused = paused,
        outcome = outcome,
        xp = 70,
    )

    /** [count] journées validées, puis aujourd'hui avec [todayMet] objectifs. */
    private fun history(count: Int, todayMet: Int = 4): List<DaySummary> =
        (count downTo 1).map { day(today.minusDays(it.toLong())) } + day(today, DayOutcome.IN_PROGRESS, todayMet)

    private fun streak(days: List<DaySummary>, freezeEvents: List<FreezeEvent> = emptyList()) =
        StreakEngine.replay(days.dropLast(1), days.last(), freezeEvents)

    private fun CalendarMonth.cell(date: LocalDate) = weeks.flatten().filterNotNull().single { it.date == date }

    @Test
    fun `les semaines vont du lundi au dimanche et couvrent tout le mois`() {
        val month = JourneyEngine.month(december, history(30), today)
        // Le 1er décembre 2026 est un mardi.
        assertNull(month.weeks.first()[0])
        assertEquals(LocalDate.of(2026, 12, 1), month.weeks.first()[1]?.date)
        assertTrue(month.weeks.all { it.size == 7 })
        assertEquals((1..31).toList(), month.weeks.flatten().filterNotNull().map { it.date.dayOfMonth })
    }

    @Test
    fun `chaque résultat de journée a son statut`() {
        val expected = mapOf(
            DayOutcome.PERFECT to CalendarStatus.PERFECT,
            DayOutcome.VALIDATED to CalendarStatus.VALIDATED,
            DayOutcome.FROZEN to CalendarStatus.FROZEN,
            DayOutcome.REPAIRED to CalendarStatus.REPAIRED,
            DayOutcome.PAUSED to CalendarStatus.PAUSED,
            DayOutcome.MISSED to CalendarStatus.MISSED,
            DayOutcome.IN_PROGRESS to CalendarStatus.IN_PROGRESS,
        )
        assertEquals(DayOutcome.entries.toSet(), expected.keys)
        val dates = expected.keys.mapIndexed { i, outcome -> outcome to today.minusDays(6L - i) }
        val month = JourneyEngine.month(december, dates.map { (outcome, date) -> day(date, outcome) }, today)
        assertEquals(expected.values.toList(), dates.map { (_, date) -> month.cell(date).status })
    }

    @Test
    fun `hier, dont le verdict dépend de la nuit, l'attend au lieu d'être en cours`() {
        val yesterday = today.minusDays(1)
        val days = listOf(day(yesterday, DayOutcome.IN_PROGRESS), day(today, DayOutcome.IN_PROGRESS))
        val month = JourneyEngine.month(december, days, today)
        assertEquals(CalendarStatus.AWAITING_NIGHT, month.cell(yesterday).status)
        assertEquals(CalendarStatus.IN_PROGRESS, month.cell(today).status)
    }

    @Test
    fun `avant l'installation et après aujourd'hui, un jour n'a ni résultat ni détail`() {
        val month = JourneyEngine.month(december, history(3), today)
        val before = month.cell(today.minusDays(4))
        val after = month.cell(today.plusDays(1))
        assertEquals(CalendarStatus.UNTRACKED to null, before.status to before.summary)
        assertEquals(CalendarStatus.UPCOMING to null, after.status to after.summary)
        assertEquals(today.minusDays(3), month.cell(today.minusDays(3)).summary?.date)
    }

    @Test
    fun `aujourd'hui reste en cours, sauf en pause`() {
        val open = history(1, todayMet = 7)
        assertEquals(CalendarStatus.IN_PROGRESS, JourneyEngine.month(december, open, today).cell(today).status)
        val paused = listOf(day(today, DayOutcome.IN_PROGRESS, paused = true))
        assertEquals(CalendarStatus.PAUSED, JourneyEngine.month(december, paused, today).cell(today).status)
    }

    @Test
    fun `on navigue du mois de la première journée au mois en cours`() {
        val days = history(30)
        val current = JourneyEngine.month(december, days, today)
        assertTrue(current.hasPrevious)
        assertFalse(current.hasNext)

        val previous = JourneyEngine.month(december.minusMonths(1), days, today)
        assertFalse(previous.hasPrevious)
        assertTrue(previous.hasNext)
        assertEquals(CalendarStatus.UNTRACKED, previous.cell(LocalDate.of(2026, 11, 24)).status)
        assertEquals(CalendarStatus.VALIDATED, previous.cell(LocalDate.of(2026, 11, 25)).status)

        assertEquals(previous, JourneyEngine.month(december.minusMonths(5), days, today))
        assertEquals(current, JourneyEngine.month(december.plusMonths(1), days, today))
    }

    @Test
    fun `sans aucune journée, le mois en cours s'affiche seul`() {
        val month = JourneyEngine.month(december, emptyList(), today)
        assertFalse(month.hasPrevious || month.hasNext)
        assertEquals(CalendarStatus.UNTRACKED, month.cell(today).status)
    }

    @Test
    fun `prochain gel`() {
        assertEquals(7, JourneyEngine.daysToNextFreeze(streak(history(0))))
        assertEquals(1, JourneyEngine.daysToNextFreeze(streak(history(6))))
        assertEquals(2, JourneyEngine.daysToNextFreeze(streak(history(4, todayMet = 5))))
        // La journée en cours vient de donner le deuxième gel.
        assertNull(JourneyEngine.daysToNextFreeze(streak(history(6, todayMet = 5))))
    }

    @Test
    fun `un gel de coffre remplit aussi le stock`() {
        val chest = FreezeEvent(today, FreezeEventKind.CHEST)
        assertNull(JourneyEngine.daysToNextFreeze(streak(history(2), listOf(chest))))
    }

    @Test
    fun `engagement en cours, tenu, ou absent`() {
        assertEquals(CommitmentProgress(14, 6, kept = false), JourneyEngine.commitment(14, streak(history(6))))
        assertEquals(CommitmentProgress(7, 7, kept = true), JourneyEngine.commitment(7, streak(history(10))))
        assertNull(JourneyEngine.commitment(null, streak(history(6))))
    }

    @Test
    fun `un engagement tenu le reste après une rupture`() {
        val lost = (12 downTo 5).map { day(today.minusDays(it.toLong())) } +
            (4 downTo 1).map { day(today.minusDays(it.toLong()), met = 0) } + day(today, met = 0)
        val streak = streak(lost)
        assertEquals(0, streak.current)
        assertEquals(CommitmentProgress(7, 7, kept = true), JourneyEngine.commitment(7, streak))
        assertEquals(CommitmentProgress(14, 0, kept = false), JourneyEngine.commitment(14, streak))
    }

    @Test
    fun `les bilans vont de la dernière semaine terminée à la première entamée`() {
        // 12 jours avant le vendredi 25 : dimanche 13, dans la semaine du 7.
        val recaps = JourneyEngine.pastRecaps(history(12), today)
        assertEquals(listOf(LocalDate.of(2026, 12, 14), LocalDate.of(2026, 12, 7)), recaps.map { it.weekStart })
        assertEquals(listOf(7, 1), recaps.map { it.validated.reached })
    }

    @Test
    fun `pas de bilan avant la fin de la première semaine`() {
        assertEquals(emptyList(), JourneyEngine.pastRecaps(history(4), today))
        assertEquals(emptyList(), JourneyEngine.pastRecaps(emptyList(), today))
    }

    @Test
    fun `une donnée automatique jamais reçue n'est pas une mesure`() {
        assertFalse(progress(GoalId.STEPS, GoalStatus.MISSED).measured)
        assertFalse(progress(GoalId.BEDTIME, GoalStatus.UNKNOWN).measured)
        assertTrue(progress(GoalId.STEPS, GoalStatus.MISSED, value = 12.0).measured)
        assertTrue(progress(GoalId.SCREEN_TIME, GoalStatus.ON_TRACK).measured)
        assertTrue(progress(GoalId.WATER, GoalStatus.MISSED).measured)
    }
}
