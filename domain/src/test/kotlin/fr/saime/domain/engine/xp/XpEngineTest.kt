package fr.saime.domain.engine.xp

import fr.saime.domain.engine.day.DayEvaluator
import fr.saime.domain.model.DaySummary
import fr.saime.domain.model.Entry
import fr.saime.domain.model.EntrySource
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalStatus.MET
import fr.saime.domain.model.GoalStatus.MISSED
import fr.saime.domain.model.GoalStatus.ON_TRACK
import fr.saime.domain.model.GoalStatus.PENDING
import fr.saime.domain.model.GoalStatus.UNKNOWN
import fr.saime.domain.model.PlantStage
import fr.saime.domain.model.Settings
import fr.saime.domain.model.SportStepType
import fr.saime.domain.model.XpBonus
import fr.saime.domain.model.XpBonusReason
import fr.saime.domain.time.bedtimeToMinutes
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals

class XpEngineTest {
    private val screenOnTrack = goal(GoalId.SCREEN_TIME, ON_TRACK)

    private fun xp(day: DaySummary, comeback: Boolean = false) = XpEngine.dayXp(day, comeback)

    @Test
    fun `une journée rapporte 10 XP par objectif, 20 de plus validée et encore 30 de plus parfaite`() {
        val expected = mapOf(0 to 0, 1 to 10, 4 to 40, 5 to 70, 6 to 80, 7 to 120)
        assertEquals(expected, expected.mapValues { (met, _) -> xp(closedDay(met)) })
    }

    @Test
    fun `un objectif raté mais à moitié fait rapporte 5 XP`() {
        val base = closedDay(met = 4)
        val half = base.copy(goals = base.goals.dropLast(1) + goal(GoalId.WATER, MISSED, halfDone = true))
        assertEquals(xp(base) + 5, xp(half))
    }

    @Test
    fun `un objectif atteint ne cumule pas son XP avec l'XP partiel`() {
        val day = day(listOf(goal(GoalId.STEPS, MET, halfDone = true), goal(GoalId.WATER, MISSED)))
        assertEquals(10, xp(day))
    }

    @Test
    fun `un coucher raté n'est jamais à moitié fait, un coucher à l'heure rapporte 10 XP`() {
        fun bedtimeXp(at: LocalTime): Int {
            val date = LocalDate.of(2026, 12, 24)
            val entry = Entry(
                goal = GoalId.BEDTIME,
                date = date,
                at = Instant.parse("2026-12-24T07:00:00Z"),
                value = bedtimeToMinutes(at).toDouble(),
                source = EntrySource.MANUAL,
            )
            val evaluation = DayEvaluator.evaluate(Settings(), listOf(entry), SportStepType.CARDIO, closed = true)
            return xp(day(evaluation.goals))
        }
        assertEquals(0, bedtimeXp(LocalTime.of(23, 16)))
        assertEquals(10, bedtimeXp(LocalTime.of(23, 15)))
    }

    @Test
    fun `un objectif à moitié fait mais encore en attente ne rapporte rien`() {
        val goals = listOf(goal(GoalId.STEPS, PENDING, halfDone = true), goal(GoalId.SLEEP_DURATION, UNKNOWN))
        assertEquals(0, xp(day(goals, closed = false)))
    }

    @Test
    fun `un retour gagnant double le total, XP partiel et bonus compris`() {
        assertEquals(80, xp(closedDay(4), comeback = true))
        assertEquals(140, xp(closedDay(5), comeback = true))
        assertEquals(240, xp(closedDay(7), comeback = true))
        assertEquals(10, xp(day(listOf(goal(GoalId.STEPS, MISSED, halfDone = true))), comeback = true))
    }

    @Test
    fun `le temps d'écran en bonne voie n'est compté qu'à la clôture`() {
        val open = openDay(screenOnTrack, otherMet = 3)
        assertEquals(30, xp(open))
        assertEquals(40, xp(open.copy(closed = true)))
    }

    @Test
    fun `une journée validée grâce au temps d'écran ne donne son bonus qu'à la clôture`() {
        val open = openDay(screenOnTrack, otherMet = 4)
        assertEquals(40, xp(open))
        assertEquals(70, xp(open.copy(closed = true)))
    }

    @Test
    fun `le bonus de journée validée est immédiat quand les autres objectifs suffisent`() {
        assertEquals(70, xp(openDay(screenOnTrack, otherMet = 5)))
    }

    @Test
    fun `le bonus de journée parfaite attend la clôture`() {
        val open = openDay(screenOnTrack, otherMet = 6)
        assertEquals(80, xp(open))
        assertEquals(120, xp(open.copy(closed = true)))
    }

    @Test
    fun `sans temps d'écran actif, la journée parfaite est comptée tout de suite`() {
        val goals = (GoalId.entries - GoalId.SCREEN_TIME).map { goal(it, MET) }
        assertEquals(6 * 10 + 20 + 30, xp(day(goals, closed = false)))
    }

    @Test
    fun `dépasser la limite d'écran en soirée ne fait pas baisser l'XP`() {
        for (otherMet in 0..6) {
            val missed = openDay(goal(GoalId.SCREEN_TIME, MISSED, halfDone = true), otherMet)
            assertEquals(xp(openDay(screenOnTrack, otherMet)), xp(missed), "$otherMet autres objectifs atteints")
        }
    }

    @Test
    fun `l'XP partiel du temps d'écran attend lui aussi la clôture`() {
        val open = openDay(goal(GoalId.SCREEN_TIME, MISSED, halfDone = true), otherMet = 2)
        assertEquals(20, xp(open))
        assertEquals(25, xp(open.copy(closed = true)))
    }

    @Test
    fun `une nuit trop courte est ratée dès le matin, son XP partiel attend la clôture`() {
        val morning = day(listOf(goal(GoalId.SLEEP_DURATION, MISSED, halfDone = true)), closed = false)
        assertEquals(0, xp(morning))
        assertEquals(0, xp(morning, comeback = true))
        assertEquals(5, xp(morning.copy(closed = true)))
    }

    @Test
    fun `le seuil de la journée décide du bonus`() {
        assertEquals(30 + 20, xp(closedDay(3).copy(threshold = 3)))
        assertEquals(60, xp(closedDay(6).copy(threshold = 7)))
    }

    @Test
    fun `une journée sans objectif actif ne rapporte rien`() {
        assertEquals(0, xp(day(emptyList(), threshold = 0)))
    }

    @Test
    fun `la pause ne retire pas d'XP`() {
        assertEquals(70, xp(closedDay(5, paused = true)))
    }

    @Test
    fun `l'XP total additionne les journées et les bonus ponctuels`() {
        val date = LocalDate.of(2026, 12, 20)
        val bonuses = listOf(
            XpBonus(date, XpEngine.SEED_PLANTED_XP, XpBonusReason.SEED_PLANTED),
            XpBonus(date, 31, XpBonusReason.CHEST),
        )
        val days = listOf(closedDay(4).copy(xp = 40), closedDay(7).copy(xp = 120))
        assertEquals(211, XpEngine.totalXp(days, bonuses))
        assertEquals(0, XpEngine.totalXp(emptyList(), emptyList()))
    }

    @Test
    fun `les premiers niveaux demandent 100, 283, 520 puis 800 XP`() {
        assertEquals(listOf(100, 283, 520, 800), (1..4).map(XpEngine::xpToLeave))
    }

    @Test
    fun `le niveau et l'XP restant sont exacts autour des premières bornes`() {
        // XP total → niveau, « plus que X »
        val expected = mapOf(
            0 to (1 to 100),
            1 to (1 to 99),
            99 to (1 to 1),
            100 to (2 to 283),
            382 to (2 to 1),
            383 to (3 to 520),
            902 to (3 to 1),
            903 to (4 to 800),
        )
        val actual = expected.mapValues { (total, _) ->
            XpEngine.levelProgress(total).let { it.level to it.xpRemaining }
        }
        assertEquals(expected, actual)
    }

    @Test
    fun `l'XP restant est exact à chaque borne jusqu'au niveau 40`() {
        var threshold = 0
        for (level in 1..40) {
            val start = XpEngine.levelProgress(threshold)
            assertEquals(level, start.level)
            assertEquals(0, start.xpInLevel)
            assertEquals(0f, start.ratio)
            assertEquals(XpEngine.xpToLeave(level), start.xpRemaining)

            threshold += XpEngine.xpToLeave(level)
            val end = XpEngine.levelProgress(threshold - 1)
            assertEquals(level, end.level)
            assertEquals(1, end.xpRemaining)
        }
    }

    @Test
    fun `un XP total négatif reste au niveau 1`() {
        assertEquals(XpEngine.levelProgress(0), XpEngine.levelProgress(-50))
    }

    @Test
    fun `chaque stade commence et finit au bon niveau`() {
        val ranges = mapOf(
            PlantStage.SEED to 1..1,
            PlantStage.SPROUT to 2..3,
            PlantStage.SHOOT to 4..6,
            PlantStage.SEEDLING to 7..10,
            PlantStage.SHRUB to 11..15,
            PlantStage.YOUNG_TREE to 16..24,
            PlantStage.BLOOMING_TREE to 25..60,
        )
        assertEquals(PlantStage.entries.toSet(), ranges.keys)
        ranges.forEach { (stage, levels) ->
            levels.forEach { assertEquals(stage, XpEngine.stageOf(it), "niveau $it") }
        }
    }

    @Test
    fun `la progression porte le stade de son niveau`() {
        assertEquals(PlantStage.SEED, XpEngine.levelProgress(99).stage)
        assertEquals(PlantStage.SPROUT, XpEngine.levelProgress(100).stage)
    }
}
