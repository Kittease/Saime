package fr.saime.domain.engine.recap

import fr.saime.domain.model.DayOutcome
import fr.saime.domain.model.DaySummary
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalId.BEDTIME
import fr.saime.domain.model.GoalId.READING
import fr.saime.domain.model.GoalId.SCREEN_TIME
import fr.saime.domain.model.GoalId.SLEEP_DURATION
import fr.saime.domain.model.GoalId.SPORT
import fr.saime.domain.model.GoalId.STEPS
import fr.saime.domain.model.GoalId.WATER
import fr.saime.domain.model.GoalProgress
import fr.saime.domain.model.GoalStatus
import fr.saime.domain.model.GoalStatus.MET
import fr.saime.domain.model.GoalStatus.MISSED
import fr.saime.domain.model.GoalStatus.ON_TRACK
import fr.saime.domain.model.GoalStatus.PENDING
import fr.saime.domain.model.GoalStatus.UNKNOWN
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WeeklyRecapEngineTest {
    private val monday = LocalDate.of(2026, 12, 21)
    private val lastMonday = monday.minusWeeks(1)

    private val all = GoalId.entries.toSet()

    /** Cinq objectifs sur sept : tout juste validée. */
    private val five = all - WATER - READING

    private fun day(
        date: LocalDate,
        status: Map<GoalId, GoalStatus>,
        values: Map<GoalId, Double> = emptyMap(),
        closed: Boolean = true,
        paused: Boolean = false,
        xp: Int = 0,
    ) = DaySummary(
        date = date,
        goals = status.map { (goal, s) -> GoalProgress(goal, s, values[goal] ?: 0.0, 1.0, 0f, halfDone = false) },
        metCount = status.values.count { it == MET || it == ON_TRACK },
        activeCount = status.size,
        threshold = minOf(5, status.size),
        closed = closed,
        paused = paused,
        outcome = DayOutcome.IN_PROGRESS,
        xp = xp,
    )

    private fun closed(date: LocalDate, met: Set<GoalId>, tracked: Set<GoalId> = all) =
        day(date, tracked.associateWith { if (it in met) MET else MISSED })

    /** Une journée par ensemble d'objectifs atteints, à partir de [from]. */
    private fun days(from: LocalDate, vararg met: Set<GoalId>) =
        met.mapIndexed { index, goals -> closed(from.plusDays(index.toLong()), goals) }

    /** Sept journées ; chaque objectif est atteint les n premiers jours, 7 s'il n'est pas cité. */
    private fun week(from: LocalDate, vararg reached: Pair<GoalId, Int>): List<DaySummary> {
        val counts = reached.toMap()
        return List(7) { index ->
            closed(from.plusDays(index.toLong()), all.filter { index < (counts[it] ?: 7) }.toSet())
        }
    }

    private fun validatedWeek(from: LocalDate, validated: Int) =
        List(7) { closed(from.plusDays(it.toLong()), if (it < validated) five else emptySet()) }

    private fun recap(days: List<DaySummary>, date: LocalDate = monday) = WeeklyRecapEngine.recap(date, days)

    private fun WeeklyRecap.goal(goal: GoalId) = goals.single { it.goal == goal }

    @Test
    fun `5 jours validés contre 3 donnent une évolution de +2`() {
        val recap = recap(validatedWeek(lastMonday, 3) + validatedWeek(monday, 5))
        assertEquals(DayCount(reached = 5, counted = 7, elapsed = 7, change = 2), recap.validated)
        assertEquals(DayCount(reached = 0, counted = 7, elapsed = 7, change = 0), recap.perfect)
        assertEquals(WeekTrend.BETTER, recap.trend)
        assertTrue(recap.message in RecapLines.catalog.getValue(WeekTrend.BETTER))
    }

    @Test
    fun `le coucher du dimanche ne compte ni pour ni contre avant lundi matin`() {
        val sunday = monday.plusDays(6)
        val before = validatedWeek(lastMonday, 7)
        val saturday = validatedWeek(monday, 6).dropLast(1)
        fun week(met: Set<GoalId>, bedtime: GoalStatus, closed: Boolean) = recap(
            before + saturday + day(sunday, all.associateWith { if (it in met) MET else MISSED } + (BEDTIME to bedtime), closed = closed),
        )

        // Dimanche soir, puis lundi à minuit : tout est atteint sauf le coucher, pas encore connu.
        for ((status, closed) in listOf(PENDING to false, UNKNOWN to true)) {
            val open = week(all - BEDTIME, status, closed)
            assertEquals(DayCount(reached = 6, counted = 6, elapsed = 7, change = 0), open.goal(BEDTIME).days, "$status")
            assertEquals(7, open.validated.counted)
            assertEquals(6, open.perfect.counted)
            assertEquals(closed, open.awaitsBedtime, "$status")
        }
        // À un objectif du seuil, la journée entière attend.
        assertEquals(6, week(five - BEDTIME, UNKNOWN, closed = true).validated.counted)
        // Lundi matin, la nuit est reçue.
        val late = week(five - BEDTIME, MISSED, closed = true)
        assertFalse(late.awaitsBedtime)
        assertEquals(DayCount(reached = 6, counted = 7, elapsed = 7, change = -1), late.validated)
        assertEquals(DayCount(reached = 6, counted = 7, elapsed = 7, change = -1), late.goal(BEDTIME).days)
    }

    @Test
    fun `meilleure, égale ou moins bonne`() {
        fun trend(before: Int, now: Int) = recap(validatedWeek(lastMonday, before) + validatedWeek(monday, now)).trend
        assertEquals(WeekTrend.BETTER, trend(0, 1))
        assertEquals(WeekTrend.SAME, trend(4, 4))
        assertEquals(WeekTrend.WORSE, trend(5, 4))
    }

    @Test
    fun `à journées validées égales, les journées parfaites départagent`() {
        val plain = days(lastMonday, five, five, five)
        val withPerfect = days(monday, five, all, five)
        val recap = recap(plain + withPerfect)
        assertEquals(0, recap.validated.change)
        assertEquals(DayCount(1, 3, 3, 1), recap.perfect)
        assertEquals(WeekTrend.BETTER, recap.trend)
    }

    @Test
    fun `chaque objectif a ses jours réussis et son évolution`() {
        val recap = recap(week(lastMonday, STEPS to 2, READING to 6) + week(monday, STEPS to 5, READING to 4))
        assertEquals(GoalId.entries, recap.goals.map { it.goal })
        assertEquals(DayCount(5, 7, 7, 3), recap.goal(STEPS).days)
        assertEquals(DayCount(4, 7, 7, -2), recap.goal(READING).days)
        assertEquals(DayCount(7, 7, 7, 0), recap.goal(WATER).days)
    }

    @Test
    fun `le plus faible est l'objectif réussi le moins souvent`() {
        val recap = recap(week(lastMonday) + week(monday, WATER to 3, SPORT to 2, READING to 4))
        assertEquals(SPORT, recap.weakest)
        assertEquals(WeeklyPlans.forGoal(SPORT), recap.plans)
    }

    @Test
    fun `à égalité, le plus faible est le plus en baisse`() {
        val recap = recap(
            week(lastMonday, STEPS to 1, READING to 5, WATER to 4) + week(monday, STEPS to 2, READING to 2, WATER to 2),
        )
        assertEquals(READING, recap.weakest)
    }

    @Test
    fun `sans aucun raté, pas d'objectif faible ni de plan`() {
        val recap = recap(week(monday))
        assertNull(recap.weakest)
        assertEquals(emptyList(), recap.plans)
    }

    @Test
    fun `le meilleur progrès est la plus forte hausse, puis le plus souvent réussi`() {
        val recap = recap(
            week(lastMonday, STEPS to 1, READING to 3, WATER to 4) + week(monday, STEPS to 4, READING to 6, WATER to 5),
        )
        assertEquals(READING, recap.bestProgress)
    }

    @Test
    fun `sans hausse, pas de meilleur progrès`() {
        assertNull(recap(week(lastMonday, STEPS to 5) + week(monday, STEPS to 4)).bestProgress)
    }

    @Test
    fun `première semaine sans semaine précédente, pas de comparaison`() {
        val recap = recap(week(monday, READING to 2))
        assertEquals(DayCount(2, 7, 7, null), recap.goal(READING).days)
        assertNull(recap.validated.change)
        assertNull(recap.perfect.change)
        assertNull(recap.goal(READING).previousAverage)
        assertNull(recap.bestProgress)
        assertEquals(READING, recap.weakest)
        assertEquals(WeekTrend.NO_COMPARISON, recap.trend)
        assertTrue(recap.message.isNotBlank())
    }

    @Test
    fun `aucune journée, bilan vide`() {
        val recap = recap(emptyList())
        assertEquals(DayCount(0, 0, 0, null), recap.validated)
        assertNull(recap.validated.rate)
        assertEquals(emptyList(), recap.goals)
        assertEquals(0, recap.xp)
        assertNull(recap.weakest)
        assertEquals(WeekTrend.NO_COMPARISON, recap.trend)
        assertTrue(recap.message.isNotBlank())
    }

    @Test
    fun `installée un mercredi, seuls les jours existants comptent`() {
        val recap = recap(days(monday.plusDays(2), five, five, emptySet(), five, all))
        assertEquals(DayCount(4, 5, 5, null), recap.validated)
        assertEquals(DayCount(1, 5, 5, null), recap.perfect)
        assertEquals(DayCount(1, 5, 5, null), recap.goal(WATER).days)
        assertEquals(DayCount(4, 5, 5, null), recap.goal(STEPS).days)
    }

    @Test
    fun `face à une semaine commencée un mercredi, on compare du mercredi au dimanche`() {
        val before = days(lastMonday.plusDays(2), five, five, five, five, five)
        val now = days(monday, five, five, five, five, five, five, emptySet())
        val recap = recap(before + now)
        assertEquals(DayCount(reached = 6, counted = 7, elapsed = 7, change = -1), recap.validated)
        assertEquals(WeekTrend.WORSE, recap.trend)
    }

    @Test
    fun `sans aucun jour de la semaine en commun, pas de comparaison`() {
        val recap = recap(days(lastMonday.plusDays(5), five, five) + days(monday, five, five))
        assertEquals(DayCount(2, 2, 2, null), recap.validated)
        assertEquals(WeekTrend.NO_COMPARISON, recap.trend)
    }

    @Test
    fun `un objectif activé en cours de semaine se juge sur ses propres jours`() {
        val tracked = all - WATER
        val now = List(7) { index ->
            val date = monday.plusDays(index.toLong())
            // Lecture : 4 jours sur 7. Eau, suivie depuis samedi : 1 jour sur 2.
            if (index < 5) closed(date, tracked - (if (index < 4) emptySet() else setOf(READING)), tracked)
            else closed(date, if (index == 5) all - READING else all - READING - WATER)
        }
        val recap = recap(now)
        assertEquals(DayCount(1, 2, 2, null), recap.goal(WATER).days)
        assertEquals(DayCount(4, 7, 7, null), recap.goal(READING).days)
        assertEquals(WATER, recap.weakest)
    }

    @Test
    fun `un objectif désactivé en cours de semaine reste au bilan mais n'appelle pas de plan`() {
        val now = List(7) { index ->
            val date = monday.plusDays(index.toLong())
            if (index < 2) closed(date, all - WATER) else closed(date, all - WATER - READING, all - WATER)
        }
        val recap = recap(now)
        assertEquals(DayCount(0, 2, 2, null), recap.goal(WATER).days)
        assertEquals(READING, recap.weakest)
    }

    @Test
    fun `une journée en pause ne compte pas, sauf son XP`() {
        val paused = day(monday.plusDays(1), all.associateWith { MISSED }, paused = true, xp = 10)
        val recap = recap(validatedWeek(lastMonday, 7) + closed(monday, five) + paused)
        assertEquals(DayCount(1, 1, 1, 0), recap.validated)
        assertEquals(DayCount(1, 1, 1, 0), recap.goal(STEPS).days)
        assertEquals(10, recap.xp)
    }

    @Test
    fun `dimanche soir, ce qui est en attente ne compte ni pour ni contre`() {
        val sunday = day(
            monday.plusDays(6),
            mapOf(
                STEPS to PENDING,
                SCREEN_TIME to ON_TRACK,
                READING to MET,
                SPORT to PENDING,
                SLEEP_DURATION to MISSED,
                BEDTIME to MISSED,
                WATER to PENDING,
            ),
            values = mapOf(STEPS to 4_000.0, SLEEP_DURATION to 400.0),
            closed = false,
        )
        val recap = recap(validatedWeek(lastMonday, 7) + week(monday).dropLast(1) + sunday)
        assertEquals(DayCount(6, 6, 7, 0), recap.validated)
        assertEquals(DayCount(6, 6, 7, 0), recap.goal(STEPS).days)
        // Les 4 000 pas de dimanche ne sont pas définitifs : la moyenne reste celle des six autres jours.
        assertEquals(0.0, recap.goal(STEPS).average)
        assertEquals(DayCount(7, 7, 7, 0), recap.goal(SCREEN_TIME).days)
        assertEquals(DayCount(7, 7, 7, 7), recap.goal(READING).days)
        assertEquals(DayCount(6, 7, 7, -1), recap.goal(BEDTIME).days)
        // Nuit trop courte : déjà perdue, même si la journée n'est pas clôturée.
        assertEquals(DayCount(6, 7, 7, -1), recap.goal(SLEEP_DURATION).days)
    }

    @Test
    fun `dimanche soir, une journée déjà validée compte`() {
        val sunday = day(monday.plusDays(6), all.associateWith { if (it in five) MET else PENDING }, closed = false)
        val recap = recap(validatedWeek(lastMonday, 6) + week(monday).dropLast(1) + sunday)
        assertEquals(DayCount(7, 7, 7, 1), recap.validated)
        assertEquals(DayCount(6, 6, 7, 6), recap.perfect)
    }

    @Test
    fun `dimanche soir, tous les chiffres affichés comptent les mêmes jours`() {
        val sunday = day(monday.plusDays(6), all.associateWith { if (it in five) MET else PENDING }, closed = false)
        val recap = recap(week(monday, WATER to 1).dropLast(1) + sunday)
        assertEquals(setOf(7), (recap.goals.map { it.days } + recap.validated + recap.perfect).map { it.elapsed }.toSet())
        // L'eau peut encore être réussie dimanche : « 1 sur 7 », mais elle se compare sur les six jours joués.
        assertEquals(DayCount(1, 6, 7, null), recap.goal(WATER).days)
        assertEquals(WATER, recap.weakest)
    }

    @Test
    fun `la nuit pas encore reçue ne compte pas avant la clôture`() {
        val today = day(monday, mapOf(BEDTIME to UNKNOWN), closed = false)
        assertEquals(DayCount(0, 0, 1, null), recap(listOf(today)).goal(BEDTIME).days)
        assertNull(recap(listOf(today)).weakest)
    }

    @Test
    fun `la moyenne porte sur les jours mesurés`() {
        fun on(date: LocalDate, steps: Double, chapters: Double) = day(
            date,
            mapOf(STEPS to if (steps >= 10_000) MET else MISSED, READING to if (chapters >= 1) MET else MISSED),
            mapOf(STEPS to steps, READING to chapters),
        )
        val recap = recap(
            listOf(
                on(lastMonday, steps = 5_000.0, chapters = 1.0),
                on(monday, steps = 12_000.0, chapters = 3.0),
                on(monday.plusDays(1), steps = 8_000.0, chapters = 0.0),
                on(monday.plusDays(2), steps = 0.0, chapters = 0.0),
            ),
        )
        // 0 pas : la montre n'a rien envoyé. 0 chapitre : rien n'a été lu.
        assertEquals(10_000.0, recap.goal(STEPS).average)
        assertEquals(5_000.0, recap.goal(STEPS).previousAverage)
        assertEquals(1.0, recap.goal(READING).average)
        assertEquals(DayCount(1, 3, 3, 1), recap.goal(STEPS).days)
    }

    @Test
    fun `zéro minute d'écran est une vraie mesure si l'objectif est tenu`() {
        fun on(date: LocalDate, status: GoalStatus, minutes: Double) =
            day(date, mapOf(SCREEN_TIME to status), mapOf(SCREEN_TIME to minutes))
        val recap = recap(
            listOf(
                on(monday, MET, 0.0),
                on(monday.plusDays(1), MET, 10.0),
                on(monday.plusDays(2), MISSED, 0.0),
            ),
        )
        assertEquals(5.0, recap.goal(SCREEN_TIME).average)
    }

    @Test
    fun `sans aucune mesure, pas de moyenne`() {
        assertNull(recap(listOf(closed(monday, emptySet()))).goal(STEPS).average)
    }

    @Test
    fun `l'XP est celui de la semaine seule`() {
        fun on(date: LocalDate, xp: Int) = day(date, mapOf(WATER to MET), xp = xp)
        val days = listOf(
            on(monday.minusDays(1), 1),
            on(monday, 70),
            on(monday.plusDays(6), 120),
            on(monday.plusDays(7), 1_000),
        )
        assertEquals(190, recap(days).xp)
    }

    @Test
    fun `n'importe quel jour désigne sa semaine, du lundi au dimanche`() {
        val days = validatedWeek(lastMonday, 3) + validatedWeek(monday, 5) + validatedWeek(monday.plusWeeks(1), 7)
        val expected = recap(days)
        assertEquals(monday, expected.weekStart)
        for (offset in 0L..6L) {
            val date = monday.plusDays(offset)
            assertEquals(expected, recap(days.shuffled(), date))
            assertEquals(lastMonday..monday.plusDays(6), WeeklyRecapEngine.daysNeeded(date))
        }
    }
}
