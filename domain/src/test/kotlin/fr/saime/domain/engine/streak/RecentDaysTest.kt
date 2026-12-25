package fr.saime.domain.engine.streak

import fr.saime.domain.model.DayOutcome
import fr.saime.domain.model.DaySummary
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalProgress
import fr.saime.domain.model.GoalStatus
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class RecentDaysTest {
    private val today = LocalDate.of(2026, 12, 25)

    /** Une journée d'un seul objectif, il y a [ago] jours. */
    private fun day(ago: Int, met: Boolean, paused: Boolean = false) = DaySummary(
        date = today.minusDays(ago.toLong()),
        goals = listOf(
            GoalProgress(GoalId.WATER, if (met) GoalStatus.MET else GoalStatus.MISSED, 0.0, 1.0, 0f, halfDone = false),
        ),
        metCount = if (met) 1 else 0,
        activeCount = 1,
        threshold = 1,
        closed = ago > 0,
        paused = paused,
        outcome = DayOutcome.IN_PROGRESS,
        xp = 0,
    )

    private fun marks(vararg past: DaySummary, date: DaySummary = day(0, met = false)) =
        StreakEngine.replay(past.toList(), date).recentDays(6).map { it.mark }

    @Test
    fun `chaque resultat a sa pastille`() {
        val expected = mapOf(
            DayOutcome.VALIDATED to DayMark.DONE,
            DayOutcome.PERFECT to DayMark.DONE,
            DayOutcome.REPAIRED to DayMark.DONE,
            DayOutcome.FROZEN to DayMark.FROZEN,
            DayOutcome.MISSED to DayMark.MISSED,
            DayOutcome.PAUSED to DayMark.PAUSED,
            DayOutcome.IN_PROGRESS to DayMark.PENDING,
            null to DayMark.NONE,
        )
        assertEquals(expected, (DayOutcome.entries + null).associateWith(::markOf))
    }

    @Test
    fun `les six jours precedents, du plus ancien a hier, sans aujourd'hui`() {
        val days = StreakEngine.replay((9 downTo 1).map { day(it, met = true) }, day(0, met = true)).recentDays(6)
        assertEquals((6L downTo 1L).map { today.minusDays(it) }, days.map { it.date })
        assertEquals(List(6) { DayMark.DONE }, days.map { it.mark })
    }

    @Test
    fun `les jours d'avant l'installation n'ont pas de resultat`() {
        assertEquals(
            listOf(DayMark.NONE, DayMark.NONE, DayMark.NONE, DayMark.NONE, DayMark.DONE, DayMark.DONE),
            marks(day(2, met = true), day(1, met = true)),
        )
        assertEquals(List(6) { DayMark.NONE }, marks())
    }

    @Test
    fun `gel, rupture et pause`() {
        assertEquals(
            listOf(DayMark.DONE, DayMark.PAUSED, DayMark.FROZEN, DayMark.DONE, DayMark.DONE, DayMark.MISSED),
            marks(
                day(6, met = true),
                day(5, met = false, paused = true),
                day(4, met = false), // Le gel de départ.
                day(3, met = true),
                day(2, met = true),
                day(1, met = false),
            ),
        )
    }

    @Test
    fun `une journee reparee compte comme les autres`() {
        val days = StreakEngine.replay(listOf(day(4, true), day(3, false), day(2, false), day(1, true)), day(0, false)).recentDays(6)
        assertEquals(DayOutcome.REPAIRED, days[4].outcome)
        assertEquals(DayMark.DONE, days[4].mark)
    }

    @Test
    fun `le lendemain, les pastilles se decalent d'un cran`() {
        val past = listOf(day(3, met = true), day(2, met = true), day(1, met = false, paused = true))
        val before = StreakEngine.replay(past, day(0, met = true)).recentDays(6)
        val after = StreakEngine.replay(past + day(0, met = true), day(-1, met = false)).recentDays(6)
        assertEquals(before.drop(1), after.dropLast(1))
        assertEquals(RecentDay(today, DayOutcome.PERFECT), after.last())
    }
}
