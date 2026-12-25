package fr.saime.domain.engine.screentime

import fr.saime.domain.model.DayOutcome
import fr.saime.domain.model.DaySummary
import fr.saime.domain.model.Entry
import fr.saime.domain.model.EntrySource
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalProgress
import fr.saime.domain.model.GoalStatus
import fr.saime.domain.model.TrackedApp
import java.time.Instant
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AppScreenTimeTest {
    private val date = LocalDate.of(2026, 12, 25)
    private val insta = TrackedApp("insta", "Instagram", limitMinutes = 15)
    private val youtube = TrackedApp("youtube", "YouTube", limitMinutes = 30)

    private fun entry(app: TrackedApp, minutes: Double, source: EntrySource = EntrySource.USAGE_STATS) =
        Entry(0, GoalId.SCREEN_TIME, date, Instant.EPOCH, minutes, source, key = app.packageName)

    private fun insta(minutes: Double) = AppScreenTime.of(listOf(insta), listOf(entry(insta, minutes))).single()

    @Test
    fun `la plus proche de sa limite vient en premier`() {
        val apps = AppScreenTime.of(listOf(insta, youtube), listOf(entry(insta, 5.0), entry(youtube, 20.0)))

        assertEquals(listOf(youtube, insta), apps.map { it.app })
        assertEquals(listOf(20.0, 5.0), apps.map { it.minutes })
    }

    @Test
    fun `les minutes entamées ne sont pas affichées mais comptent pour la limite`() {
        assertEquals(14, insta(14.9).wholeMinutes)
        assertFalse(insta(15.0).exceeded)
        assertEquals(1f, insta(15.0).ratio)
        assertEquals(15, insta(15.1).wholeMinutes)
        assertTrue(insta(15.1).exceeded)
        assertEquals(1f, insta(45.0).ratio)
    }

    @Test
    fun `sans mesure, le temps est inconnu et non nul`() {
        val app = AppScreenTime.of(listOf(insta), listOf(entry(youtube, 50.0))).single()

        assertNull(app.minutes)
        assertNull(app.wholeMinutes)
        assertFalse(app.exceeded)
        assertEquals(0f, app.ratio)
        assertEquals(0, insta(0.0).wholeMinutes)
    }

    @Test
    fun `une valeur forcée l'emporte, une limite nulle interdit toute minute`() {
        val forced = listOf(entry(insta, 20.0, EntrySource.DEBUG), entry(insta, 3.0))
        assertEquals(20.0, AppScreenTime.of(listOf(insta), forced).single().minutes)

        val banned = AppScreenTime.of(listOf(insta.copy(limitMinutes = 0)), listOf(entry(insta, 1.0))).single()
        assertTrue(banned.exceeded)
        assertEquals(1f, banned.ratio)
    }

    private fun day(screenTime: GoalStatus, met: Int, open: Int, missed: Int, paused: Boolean = false): DaySummary {
        val others = List(met) { GoalStatus.MET } +
            List(open) { GoalStatus.PENDING } +
            List(missed) { GoalStatus.MISSED }
        val statuses = listOf(GoalId.SCREEN_TIME to screenTime) + (GoalId.entries - GoalId.SCREEN_TIME).zip(others)
        val goals = statuses.map { (goal, status) ->
            GoalProgress(goal, status, 0.0, 1.0, ratio = 0f, halfDone = false)
        }
        val metCount = goals.count { it.status == GoalStatus.MET || it.status == GoalStatus.ON_TRACK }
        return DaySummary(date, goals, metCount, goals.size, 5, closed = false, paused, DayOutcome.IN_PROGRESS, xp = 0)
    }

    @Test
    fun `limite dépassée, la journée est validée, gagnable ou hors d'atteinte`() {
        fun lost(met: Int, open: Int, missed: Int) = LostScreenTime.of(day(GoalStatus.MISSED, met, open, missed))

        assertEquals(LostScreenTime.DAY_VALIDATED, lost(met = 5, open = 1, missed = 0))
        assertEquals(LostScreenTime.DAY_WINNABLE, lost(met = 2, open = 3, missed = 1))
        assertEquals(LostScreenTime.DAY_OUT_OF_REACH, lost(met = 2, open = 2, missed = 2))
    }

    @Test
    fun `rien à annoncer sous la limite ou pendant une pause`() {
        assertNull(LostScreenTime.of(day(GoalStatus.ON_TRACK, met = 2, open = 3, missed = 1)))
        assertNull(LostScreenTime.of(day(GoalStatus.MISSED, met = 2, open = 3, missed = 1, paused = true)))
    }

    @Test
    fun `la limite avance de cinq en cinq, entre ses bornes`() {
        assertEquals(20, AppLimit.above(15))
        assertEquals(20, AppLimit.above(17))
        assertEquals(10, AppLimit.below(15))
        assertEquals(15, AppLimit.below(17))
        assertEquals(5, AppLimit.below(5))
        assertEquals(240, AppLimit.above(240))
    }
}
