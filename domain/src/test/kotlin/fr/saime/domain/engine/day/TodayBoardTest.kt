package fr.saime.domain.engine.day

import fr.saime.domain.engine.streak.GoalStreak
import fr.saime.domain.model.Chest
import fr.saime.domain.model.DayOutcome
import fr.saime.domain.model.DaySummary
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalProgress
import fr.saime.domain.model.GoalStatus
import fr.saime.domain.model.GoalStatus.MET
import fr.saime.domain.model.GoalStatus.MISSED
import fr.saime.domain.model.GoalStatus.ON_TRACK
import fr.saime.domain.model.GoalStatus.PENDING
import fr.saime.domain.model.GoalStatus.UNKNOWN
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.jupiter.api.Test

class TodayBoardTest {

    private val date = LocalDate.of(2026, 12, 25)

    private fun goal(id: GoalId, status: GoalStatus) =
        GoalProgress(id, status, value = 0.0, target = 1.0, ratio = 0f, halfDone = false)

    /** Les objectifs dans l'ordre de `GoalId`, un par état donné. */
    private fun day(vararg statuses: GoalStatus, threshold: Int = 5): DaySummary {
        val goals = statuses.mapIndexed { index, status -> goal(GoalId.entries[index], status) }
        return DaySummary(
            date = date,
            goals = goals,
            metCount = goals.count { it.isAchieved },
            activeCount = goals.size,
            threshold = threshold,
            closed = false,
            paused = false,
            outcome = DayOutcome.IN_PROGRESS,
            xp = 0,
        )
    }

    private fun stage(vararg statuses: GoalStatus, threshold: Int = 5) =
        TodayBoard.of(day(*statuses, threshold = threshold), emptyList()).stage

    @Test
    fun `la journee passe de en cours a validee puis parfaite`() {
        assertEquals(DayStage.IN_PROGRESS, stage(MET, ON_TRACK, MET, MET, PENDING, PENDING, PENDING))
        assertEquals(DayStage.VALIDATED, stage(MET, ON_TRACK, MET, MET, MET, PENDING, PENDING))
        assertEquals(DayStage.VALIDATED, stage(MET, ON_TRACK, MET, MET, MET, MET, MISSED))
        assertEquals(DayStage.PERFECT, stage(MET, ON_TRACK, MET, MET, MET, MET, MET))
    }

    @Test
    fun `seuil egal au nombre d'objectifs - validee veut dire parfaite`() {
        assertEquals(DayStage.IN_PROGRESS, stage(MET, PENDING, threshold = 2))
        assertEquals(DayStage.PERFECT, stage(MET, MET, threshold = 2))
    }

    @Test
    fun `sans objectif actif la journee reste en cours`() {
        assertEquals(DayStage.IN_PROGRESS, stage(threshold = 0))
    }

    @Test
    fun `les objectifs atteints sont a part et les rates apres ceux a faire`() {
        val board = TodayBoard.of(day(PENDING, MISSED, MET, PENDING, UNKNOWN, MISSED, MET), emptyList())
        assertEquals(
            listOf(GoalId.STEPS, GoalId.SPORT, GoalId.SLEEP_DURATION, GoalId.SCREEN_TIME, GoalId.BEDTIME),
            board.remaining.map { it.goal },
        )
        assertEquals(listOf(GoalId.READING, GoalId.WATER), board.achieved.map { it.goal })
    }

    @Test
    fun `le temps d'ecran sous sa limite compte comme atteint`() {
        val board = TodayBoard.of(day(PENDING, ON_TRACK), emptyList())
        assertEquals(listOf(GoalId.SCREEN_TIME), board.achieved.map { it.goal })
    }

    @Test
    fun `un coffre s'ouvre le lendemain, une seule fois`() {
        val yesterday = Chest(date.minusDays(1))
        val older = Chest(date.minusDays(4))
        val opened = Chest(date.minusDays(2), openedOn = date)
        val tomorrow = Chest(date)
        val board = TodayBoard.of(day(PENDING), listOf(yesterday, opened, tomorrow, older))
        assertEquals(listOf(older, yesterday), board.chestsToOpen)
    }

    @Test
    fun `action rapide de chaque objectif`() {
        assertEquals(QuickAction.ADD_GLASS, goal(GoalId.WATER, PENDING).quickAction)
        assertEquals(QuickAction.ADD_GLASS, goal(GoalId.WATER, MET).quickAction)
        assertEquals(QuickAction.ADD_CHAPTER, goal(GoalId.READING, MET).quickAction)
        assertEquals(QuickAction.COMPLETE_SESSION, goal(GoalId.SPORT, PENDING).quickAction)
        assertNull(goal(GoalId.SPORT, MET).quickAction)
        listOf(GoalId.STEPS, GoalId.SCREEN_TIME, GoalId.SLEEP_DURATION, GoalId.BEDTIME)
            .forEach { assertNull(goal(it, PENDING).quickAction) }
    }

    @Test
    fun `l'anneau suit l'etat avant la progression`() {
        fun fill(status: GoalStatus) = goal(GoalId.BEDTIME, status).copy(ratio = 0.25f).ringFill
        assertEquals(1f, fill(MET))
        assertEquals(1f, fill(MISSED))
        assertEquals(0.25f, fill(PENDING))
        assertEquals(0.25f, fill(ON_TRACK))
        assertEquals(0f, fill(UNKNOWN))
    }

    @Test
    fun `un objectif deja rate ne montre plus sa serie, mais garde son record et son taux`() {
        val streak = GoalStreak(current = 3, best = 8, successRate = 0.5f)
        for (status in GoalStatus.entries) {
            val expected = if (status == MISSED) streak.copy(current = 0) else streak
            assertEquals(expected, day(status).shownStreak(GoalId.STEPS, streak), "$status")
        }
        // Un autre objectif raté, ou une journée en pause, ne lui coûte rien.
        assertEquals(streak, day(MET, MISSED).shownStreak(GoalId.STEPS, streak))
        assertEquals(streak, day(MISSED).copy(paused = true).shownStreak(GoalId.STEPS, streak))
    }

    @Test
    fun `une mesure n'est plus attendue une fois l'objectif joue`() {
        val waiting = GoalStatus.entries.filter { goal(GoalId.SLEEP_DURATION, it).awaitsMeasure }
        assertEquals(listOf(PENDING, ON_TRACK, UNKNOWN), waiting)
    }
}
