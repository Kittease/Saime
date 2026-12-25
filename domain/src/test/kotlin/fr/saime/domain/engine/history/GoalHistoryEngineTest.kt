package fr.saime.domain.engine.history

import fr.saime.domain.model.DayOutcome
import fr.saime.domain.model.DaySummary
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalProgress
import fr.saime.domain.model.GoalStatus
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GoalHistoryEngineTest {
    private val today = LocalDate.of(2026, 12, 25)

    private fun progress(goal: GoalId, status: GoalStatus, value: Double, target: Double) =
        GoalProgress(goal, status, value, target, ratio = 0f, halfDone = false)

    private fun day(
        daysAgo: Long,
        vararg goals: GoalProgress,
        paused: Boolean = false,
    ) = DaySummary(
        date = today.minusDays(daysAgo),
        goals = goals.toList(),
        metCount = 0,
        activeCount = goals.size,
        threshold = 1,
        closed = daysAgo > 0,
        paused = paused,
        outcome = DayOutcome.IN_PROGRESS,
        xp = 0,
    )

    private fun steps(value: Int, status: GoalStatus = GoalStatus.MET, target: Int = 10_000) =
        progress(GoalId.STEPS, status, value.toDouble(), target.toDouble())

    private fun water(ml: Int, status: GoalStatus) = progress(GoalId.WATER, status, ml.toDouble(), 2_000.0)

    private fun history(goal: GoalId, vararg days: DaySummary, firstDay: LocalDate = today.minusDays(100)) =
        GoalHistoryEngine.history(goal, days.toList(), firstDay, today)

    @Test
    fun `la fenêtre couvre 30 jours, aujourd'hui compris, sans trou`() {
        val days = history(GoalId.STEPS, day(0, steps(1)), day(45, steps(1))).days

        assertEquals(30, days.size)
        assertEquals(LocalDate.of(2026, 11, 26), days.first().date)
        assertEquals(today, days.last().date)
        assertTrue(days.zipWithNext().all { (a, b) -> b.date == a.date.plusDays(1) })
    }

    @Test
    fun `les jours d'avant l'installation sont sans donnée, même s'ils sont enregistrés`() {
        val saved = (3L downTo 0L).map { day(it, steps(1)) }.toTypedArray()
        val days = history(GoalId.STEPS, *saved, firstDay = today.minusDays(1)).days

        assertEquals(List(28) { GoalDayResult.NO_DATA } + List(2) { GoalDayResult.REACHED }, days.map { it.result })
        assertNull(days[27].progress)
        assertNull(days[27].value)
    }

    @Test
    fun `un jour sans l'objectif est sans donnée`() {
        val history = history(GoalId.WATER, day(1, steps(1)), day(0, steps(1), water(0, GoalStatus.PENDING)))

        assertEquals(GoalDayResult.NO_DATA, history.yesterday?.result)
        assertEquals(GoalDayResult.OPEN, history.today.result)
    }

    @Test
    fun `chaque état donne son résultat`() {
        fun result(status: GoalStatus, daysAgo: Long = 0, paused: Boolean = false) =
            history(GoalId.STEPS, day(daysAgo, steps(5, status), paused = paused)).day(today.minusDays(daysAgo))?.result

        assertEquals(GoalDayResult.REACHED, result(GoalStatus.MET))
        assertEquals(GoalDayResult.REACHED, result(GoalStatus.ON_TRACK))
        assertEquals(GoalDayResult.MISSED, result(GoalStatus.MISSED))
        assertEquals(GoalDayResult.OPEN, result(GoalStatus.PENDING))
        assertEquals(GoalDayResult.OPEN, result(GoalStatus.UNKNOWN))
        // Hier, seul le coucher peut encore être inconnu : sa nuit n'est pas reçue.
        assertEquals(GoalDayResult.OPEN, result(GoalStatus.UNKNOWN, daysAgo = 1))
        assertEquals(GoalDayResult.PAUSED, result(GoalStatus.MISSED, daysAgo = 1, paused = true))
    }

    @Test
    fun `une donnée automatique jamais reçue n'a pas de valeur, une saisie nulle vaut zéro`() {
        assertNull(history(GoalId.STEPS, day(1, steps(0, GoalStatus.MISSED))).yesterday?.value)
        assertEquals(0.0, history(GoalId.WATER, day(1, water(0, GoalStatus.MISSED))).yesterday?.value)
    }

    @Test
    fun `un coucher à l'heure remplit l'anneau, un coucher tardif le laisse vide`() {
        fun ring(status: GoalStatus, ratio: Float) = GoalDay(
            today,
            GoalDayResult.REACHED,
            progress(GoalId.BEDTIME, status, 670.0, 660.0).copy(ratio = ratio),
        ).ringFill

        assertEquals(1f, ring(GoalStatus.MET, ratio = 0f))
        assertEquals(1f, ring(GoalStatus.MET, ratio = 0.7f))
        assertEquals(0f, ring(GoalStatus.MISSED, ratio = 1f))
        assertEquals(0.4f, GoalDay(today, GoalDayResult.OPEN, steps(4_000).copy(ratio = 0.4f)).ringFill)
        assertEquals(0f, GoalDay(today, GoalDayResult.NO_DATA, progress = null).ringFill)
    }

    @Test
    fun `hier n'est modifiable que pour une saisie manuelle, et seulement s'il était suivi`() {
        val yesterday = day(1, steps(1), water(250, GoalStatus.MISSED))

        assertTrue(history(GoalId.WATER, yesterday).yesterdayEditable)
        assertFalse(history(GoalId.STEPS, yesterday).yesterdayEditable)
        assertFalse(history(GoalId.WATER, yesterday, firstDay = today).yesterdayEditable, "jour de l'installation")
        assertFalse(history(GoalId.WATER, day(1, steps(1))).yesterdayEditable, "objectif activé aujourd'hui")
    }

    @Test
    fun `les 7 derniers jours finissent aujourd'hui`() {
        val week = history(GoalId.STEPS, day(0, steps(1))).lastDays(7)

        assertEquals(LocalDate.of(2026, 12, 19), week.days.first().date)
        assertEquals(today, week.today.date)
        assertEquals(7, week.days.size)
    }

    @Test
    fun `la cible est celle d'aujourd'hui, ou la dernière connue un jour de repos`() {
        assertEquals(
            8_000.0,
            history(GoalId.STEPS, day(1, steps(1)), day(0, steps(1, target = 8_000))).target,
        )
        val session = progress(GoalId.SPORT, GoalStatus.MET, value = 1.0, target = 1.0)
        val rest = progress(GoalId.SPORT, GoalStatus.MET, value = 0.0, target = 0.0)
        assertEquals(1.0, history(GoalId.SPORT, day(1, session), day(0, rest)).target)
        assertNull(history(GoalId.SPORT, day(0, rest)).target)
    }

    @Test
    fun `l'échelle contient les valeurs et la cible`() {
        val scale = history(GoalId.STEPS, day(1, steps(4_000)), day(0, steps(6_000))).scale

        assertEquals(0f, scale.position(0.0))
        assertTrue(scale.position(4_000.0) < scale.position(6_000.0))
        assertTrue(scale.position(10_000.0) in 0.85f..0.95f)
    }

    @Test
    fun `un historique vide garde une échelle utilisable`() {
        assertEquals(0f, history(GoalId.STEPS).scale.position(0.0))
    }

    @Test
    fun `l'axe du coucher part d'une heure ronde et distingue les couchers d'après minuit`() {
        fun bedtime(minutes: Int, status: GoalStatus) = progress(GoalId.BEDTIME, status, minutes.toDouble(), target = 660.0)
        val history = history(
            GoalId.BEDTIME,
            day(2, bedtime(0, GoalStatus.MISSED)), // montre muette
            day(1, bedtime(650, GoalStatus.MET)), // 22 h 50
            day(0, bedtime(750, GoalStatus.MISSED)), // 0 h 30
        )

        assertEquals(540.0, history.scale.floor) // 21 h
        val (early, target, late) = listOf(650.0, 660.0, 750.0).map(history.scale::position)
        assertTrue(early in 0.4f..target && target < late && late < 1f, "$early $target $late")
    }

    @Test
    fun `l'axe du coucher porte des heures rondes, jamais plus de six`() {
        assertEquals(listOf(540, 600, 660, 720), ChartScale(540.0, 771.0).hourMarks()) // 21 h à 0 h
        assertEquals(listOf(540, 660, 780, 900, 1020), ChartScale(540.0, 1050.0).hourMarks()) // une sur deux
        assertEquals(listOf(600), ChartScale(600.0, 601.0).hourMarks())
        assertTrue((61..1440).all { ChartScale(0.0, it.toDouble()).hourMarks().size in 1..6 })
    }

    @Test
    fun `seul le coucher a des heures sur son axe`() {
        assertEquals(emptyList(), history(GoalId.STEPS, day(0, steps(6_000))).hourMarks)
        val bedtime = day(0, progress(GoalId.BEDTIME, GoalStatus.MISSED, 750.0, target = 660.0))
        assertEquals(listOf(600, 660, 720), history(GoalId.BEDTIME, bedtime).hourMarks) // 22 h, 23 h, 0 h
    }
}
