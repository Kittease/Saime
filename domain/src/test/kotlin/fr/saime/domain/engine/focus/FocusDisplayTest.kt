package fr.saime.domain.engine.focus

import fr.saime.domain.model.FocusSegment
import fr.saime.domain.model.FocusSegmentKind
import fr.saime.domain.model.FocusSegmentKind.FOCUS
import fr.saime.domain.model.FocusSegmentKind.LONG_BREAK
import fr.saime.domain.model.FocusSegmentKind.SHORT_BREAK
import fr.saime.domain.model.FocusSettings
import fr.saime.domain.model.FocusStep
import fr.saime.domain.model.FocusTimer
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Ce que les écrans et les notifications tirent du minuteur. */
class FocusDisplayTest {
    private val now = Instant.parse("2026-12-25T09:00:00Z")

    private fun status(
        phase: FocusPhase = FocusPhase.RUNNING,
        kind: FocusSegmentKind? = FOCUS,
        planned: Duration = Duration.ofMinutes(25),
        remaining: Duration = planned,
    ) = FocusStatus(phase, kind?.let { FocusStep(it, 1) }, cycleLength = 4, planned, remaining, endsAt = null)

    private fun countdown(remaining: Duration) = status(remaining = remaining).countdown

    @Test
    fun `le compte à rebours compte la seconde entamée`() {
        assertEquals("25:00", countdown(Duration.ofMinutes(25)))
        assertEquals("25:00", countdown(Duration.ofMillis(1_499_001)))
        assertEquals("24:59", countdown(Duration.ofMillis(1_499_000)))
        assertEquals("00:01", countdown(Duration.ofMillis(1)))
        assertEquals("00:00", countdown(Duration.ZERO))
        assertEquals("90:00", countdown(Duration.ofMinutes(90)))
    }

    @Test
    fun `la part passée va de zéro à un`() {
        assertEquals(0f, status().elapsedPart)
        assertEquals(0.8f, status(remaining = Duration.ofMinutes(5)).elapsedPart, 0.0001f)
        assertEquals(1f, status(remaining = Duration.ZERO).elapsedPart)
        assertEquals(0f, status(planned = Duration.ZERO).elapsedPart)
    }

    @Test
    fun `l'écran ne reste allumé que pendant un focus qui tourne, si le réglage le veut`() {
        val settings = FocusSettings()
        assertTrue(status().keepsScreenOn(settings))
        assertFalse(status().keepsScreenOn(settings.copy(keepScreenOn = false)))
        assertFalse(status(FocusPhase.PAUSED).keepsScreenOn(settings))
        assertFalse(status(FocusPhase.WAITING).keepsScreenOn(settings))
        assertFalse(status(FocusPhase.IDLE, kind = null).keepsScreenOn(settings))
        assertFalse(status(kind = SHORT_BREAK).keepsScreenOn(settings))
        assertFalse(status(kind = LONG_BREAK).keepsScreenOn(settings))
    }

    @Test
    fun `un focus suspendu est toujours un focus, un focus qui attend n'a pas commencé`() {
        assertTrue(status().inFocus)
        assertTrue(status(FocusPhase.PAUSED).inFocus)
        assertFalse(status(FocusPhase.WAITING).inFocus)
        assertFalse(status(kind = SHORT_BREAK).inFocus)
    }

    @Test
    fun `quand le suivant attend, on sait ce qui vient de finir`() {
        fun ended(kind: FocusSegmentKind, number: Int) =
            status(FocusPhase.WAITING).copy(step = FocusStep(kind, number)).justEnded
        assertEquals(FocusStep(FOCUS, 2), ended(SHORT_BREAK, 2))
        assertEquals(FocusStep(FOCUS, 4), ended(LONG_BREAK, 4))
        assertEquals(FocusStep(SHORT_BREAK, 2), ended(FOCUS, 3))
        assertEquals(FocusStep(LONG_BREAK, 4), ended(FOCUS, 1))
        assertNull(status().justEnded)
    }

    private fun end(kind: FocusSegmentKind, minutesAgo: Long): EndedSegment {
        val at = now.minus(Duration.ofMinutes(minutesAgo))
        val segment = FocusSegment(FocusStep(kind, 1), 1_500, startedAt = at.minusSeconds(1_500), LocalDate.of(2026, 12, 25))
        return EndedSegment(segment, at)
    }

    private fun announced(vararg ends: EndedSegment) = FocusChange(FocusTimer.Idle, ends.toList()).endToAnnounce(now)

    @Test
    fun `seule la dernière fin s'annonce`() {
        val last = end(SHORT_BREAK, minutesAgo = 0)
        assertEquals(last, announced(end(FOCUS, minutesAgo = 5), last))
        assertNull(announced())
    }

    @Test
    fun `une fin en retard s'annonce encore, une fin ancienne non`() {
        assertEquals(end(FOCUS, minutesAgo = 30), announced(end(FOCUS, minutesAgo = 30)))
        assertNull(announced(end(FOCUS, minutesAgo = 31)))
    }

    @Test
    fun `le cycle prévu alterne focus et pauses, la dernière longue`() {
        val cycle = FocusSettings(focusMinutes = 50, shortBreakMinutes = 10, longBreakMinutes = 30, focusesPerCycle = 3).plannedCycle()
        assertEquals(listOf(FOCUS, SHORT_BREAK, FOCUS, SHORT_BREAK, FOCUS, LONG_BREAK), cycle.map { it.kind })
        assertEquals(listOf(50, 10, 50, 10, 50, 30), cycle.map { it.minutes })
    }

    @Test
    fun `le cycle prévu respecte les bornes`() {
        assertEquals(2 * 2, FocusSettings(focusesPerCycle = 0).plannedCycle().size)
    }
}
