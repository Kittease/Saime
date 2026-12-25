package fr.saime.domain.engine.day

import fr.saime.domain.model.Entry
import fr.saime.domain.model.EntryMeta
import fr.saime.domain.model.EntrySource
import fr.saime.domain.model.GoalId
import fr.saime.domain.time.FixedClock
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StepsDayTest {

    private val clock = FixedClock("2026-12-25T15:00")
    private val today = clock.today()

    private fun entry(
        steps: Int,
        lastDataAt: String,
        source: EntrySource = EntrySource.HEALTH_CONNECT,
        goal: GoalId = GoalId.STEPS,
    ): Entry {
        val at = FixedClock(lastDataAt)
        val meta = mapOf(EntryMeta.LAST_DATA_AT to at.now().toString())
        return Entry(goal = goal, date = at.today(), at = at.now(), value = steps.toDouble(), source = source, meta = meta)
    }

    private fun day(vararg entries: Entry, target: Int = 10_000) =
        StepsDay.of(today, entries.toList(), target, clock.now(), clock.zone())

    @Test
    fun `le reste à faire est traduit en minutes de marche`() {
        val day = day(entry(6_200, "2026-12-25T14:30"))

        assertEquals(6_200, day.steps)
        assertEquals(3_800, day.remaining)
        assertEquals(35, day.walkMinutes)
        assertEquals(LocalDateTime.parse("2026-12-25T14:30"), day.lastDataAt)
        assertFalse(day.reached)
        assertFalse(day.stale)
    }

    @Test
    fun `la marche s'arrondit aux 5 minutes supérieures`() {
        assertEquals(5, day(entry(9_999, "2026-12-25T14:30")).walkMinutes)
        assertEquals(5, day(entry(9_450, "2026-12-25T14:30")).walkMinutes)
        assertEquals(10, day(entry(9_449, "2026-12-25T14:30")).walkMinutes)
    }

    @Test
    fun `cible atteinte ou dépassée, il ne reste rien à marcher`() {
        for (steps in listOf(10_000, 12_345)) {
            val day = day(entry(steps, "2026-12-25T14:30"))
            assertTrue(day.reached)
            assertEquals(0, day.remaining)
            assertEquals(0, day.walkMinutes)
        }
    }

    @Test
    fun `une donnée est ancienne au-delà de deux heures, pas à deux heures juste`() {
        assertFalse(day(entry(6_200, "2026-12-25T13:00")).stale)
        assertTrue(day(entry(6_200, "2026-12-25T12:59")).stale)
    }

    @Test
    fun `sans donnée, le total est inconnu et non nul`() {
        val day = day()

        assertNull(day.steps)
        assertNull(day.lastDataAt)
        assertTrue(day.stale)
        assertFalse(day.reached)
    }

    @Test
    fun `après minuit, la dernière donnée est celle d'hier soir, sans ses pas`() {
        clock.set("2026-12-26T00:40")
        val entries = listOf(entry(8_000, "2026-12-25T23:30"))
        val day = StepsDay.of(clock.today(), entries, 10_000, clock.now(), clock.zone())

        assertNull(day.steps)
        assertEquals(LocalDateTime.parse("2026-12-25T23:30"), day.lastDataAt)
        assertFalse(day.stale)
    }

    @Test
    fun `la mesure affichée est celle qui compte pour la journée`() {
        val day = day(
            entry(1_000, "2026-12-25T14:50"),
            entry(6_200, "2026-12-25T11:00", EntrySource.DEBUG),
            entry(480, "2026-12-25T14:55", goal = GoalId.SLEEP_DURATION),
        )

        assertEquals(6_200, day.steps)
        assertTrue(day.stale)
    }
}
