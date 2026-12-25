package fr.saime.domain.engine.day

import fr.saime.domain.engine.streak.StreakEngine
import fr.saime.domain.model.DayOutcome
import fr.saime.domain.model.DaySummary
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalProgress
import fr.saime.domain.model.GoalStatus
import java.time.LocalDate
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals

class DayNoticeTest {
    private val date = LocalDate.of(2026, 12, 25)
    private val noon = LocalTime.NOON
    private val evening = LocalTime.of(18, 0)

    /** [met] objectifs atteints et [missed] ratés sur 7. */
    private fun day(met: Int, missed: Int = 0, threshold: Int = 5, paused: Boolean = false, on: LocalDate = date): DaySummary {
        val goals = GoalId.entries.mapIndexed { index, goal ->
            val status = when {
                index < met -> GoalStatus.MET
                index < met + missed -> GoalStatus.MISSED
                else -> GoalStatus.PENDING
            }
            GoalProgress(goal, status, 0.0, 1.0, 0f, halfDone = false)
        }
        return DaySummary(on, goals, met, goals.size, threshold, closed = false, paused, DayOutcome.IN_PROGRESS, xp = 0)
    }

    /** [streak] journées validées avant aujourd'hui. */
    private fun notice(today: DaySummary, time: LocalTime = noon, streak: Int = 3): DayNotice {
        val past = (streak downTo 1).map { day(met = 5, on = date.minusDays(it.toLong())) }
        return DayNotice.of(today, StreakEngine.replay(past, today), time)
    }

    @Test
    fun `ce qu'il manque, puis validee, puis parfaite`() {
        assertEquals(DayNotice.Remaining(5, urgent = false), notice(day(met = 0)))
        assertEquals(DayNotice.Remaining(1, urgent = false), notice(day(met = 4)))
        assertEquals(DayNotice.Validated, notice(day(met = 5)))
        assertEquals(DayNotice.Validated, notice(day(met = 6, missed = 1)))
        assertEquals(DayNotice.Perfect, notice(day(met = 7)))
    }

    @Test
    fun `le coucher a venir laisse la journee validee, jamais parfaite`() {
        val sixMet = day(met = 7).run {
            copy(goals = goals.map { if (it.goal == GoalId.BEDTIME) it.copy(status = GoalStatus.PENDING) else it }, metCount = 6)
        }
        for (time in listOf(noon, evening, LocalTime.of(23, 59))) assertEquals(DayNotice.Validated, notice(sixMet, time))
    }

    @Test
    fun `urgent le soir, s'il y a une serie a perdre`() {
        assertEquals(DayNotice.Remaining(2, urgent = false), notice(day(met = 3), evening.minusMinutes(1)))
        assertEquals(DayNotice.Remaining(2, urgent = true), notice(day(met = 3), evening))
        assertEquals(DayNotice.Remaining(2, urgent = false), notice(day(met = 3), evening, streak = 0))
        assertEquals(DayNotice.Validated, notice(day(met = 5), evening))
    }

    @Test
    fun `hors d'atteinte des que trop d'objectifs sont rates`() {
        assertEquals(DayNotice.Remaining(2, urgent = true), notice(day(met = 3, missed = 2), evening))
        assertEquals(DayNotice.OutOfReach, notice(day(met = 3, missed = 3), evening))
    }

    @Test
    fun `la pause passe avant tout`() {
        for (met in listOf(0, 5, 7)) assertEquals(DayNotice.Paused, notice(day(met, paused = true), evening))
    }

    @Test
    fun `le cercle a un morceau par objectif a atteindre, et se ferme a la validation`() {
        assertEquals(DayCircle(pieces = 5, lit = 0), day(met = 0).circle)
        assertEquals(DayCircle(pieces = 5, lit = 4), day(met = 4).circle)
        assertEquals(DayCircle(pieces = 5, lit = 5), day(met = 5).circle)
        assertEquals(DayCircle(pieces = 5, lit = 5), day(met = 7).circle)
        assertEquals(DayCircle(pieces = 1, lit = 1), day(met = 3, threshold = 1).circle)
    }
}
