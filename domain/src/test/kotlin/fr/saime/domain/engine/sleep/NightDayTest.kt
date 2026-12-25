package fr.saime.domain.engine.sleep

import fr.saime.domain.model.Entry
import fr.saime.domain.model.EntryKeys
import fr.saime.domain.model.EntryMeta
import fr.saime.domain.model.EntrySource
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalProgress
import fr.saime.domain.model.GoalStatus
import fr.saime.domain.time.FixedClock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class NightDayTest {
    private val date = LocalDate.of(2026, 12, 25)
    private val at = Instant.parse("2026-12-25T08:00:00Z")

    private fun entry(goal: GoalId, value: Int, source: EntrySource, end: String? = null) = Entry(
        goal = goal,
        date = date,
        at = at,
        value = value.toDouble(),
        source = source,
        key = EntryKeys.NIGHT,
        meta = end?.let { mapOf(EntryMeta.END to it) }.orEmpty(),
    )

    private fun night(vararg entries: Entry) = NightDay.of(entries.toList(), FixedClock.PARIS)

    /** 22 h 50 → 6 h 40, dont 35 min d'éveil. */
    private val watch = arrayOf(
        entry(GoalId.SLEEP_DURATION, 435, EntrySource.HEALTH_CONNECT, end = "2026-12-25T05:40:20Z"),
        entry(GoalId.BEDTIME, 650, EntrySource.HEALTH_CONNECT),
    )

    @Test
    fun `sans entrée de nuit, rien n'est connu`() {
        val expected = NightDay(null, null, null, null, fromWatch = false)
        assertEquals(expected, night())
        assertEquals(expected, night(entry(GoalId.STEPS, 8_000, EntrySource.HEALTH_CONNECT)))
    }

    @Test
    fun `la nuit de la montre garde son réveil malgré les éveils`() = assertEquals(
        NightDay(LocalTime.of(22, 50), LocalTime.of(6, 40), 435, NightOrigin.WATCH, fromWatch = true),
        night(*watch),
    )

    @Test
    fun `la saisie l'emporte, et la montre reste disponible`() {
        val manual = arrayOf(
            entry(GoalId.SLEEP_DURATION, 440, EntrySource.MANUAL, end = "2026-12-25T06:00:00Z"),
            entry(GoalId.BEDTIME, 700, EntrySource.MANUAL),
        )
        val corrected = NightDay(LocalTime.of(23, 40), LocalTime.of(7, 0), 440, NightOrigin.MANUAL, fromWatch = true)
        assertEquals(corrected, night(*watch, *manual))
        assertEquals(corrected.copy(fromWatch = false), night(*manual))
    }

    @Test
    fun `sans heure de fin, le réveil se déduit de la durée`() {
        val forced = night(
            entry(GoalId.SLEEP_DURATION, 470, EntrySource.DEBUG),
            entry(GoalId.BEDTIME, 650, EntrySource.DEBUG),
        )
        assertEquals(LocalTime.of(6, 40), forced.wake)
        assertEquals(NightOrigin.WATCH, forced.origin)
        assertNull(night(entry(GoalId.SLEEP_DURATION, 470, EntrySource.DEBUG)).wake)
    }

    @Test
    fun `une nuit donne sa durée au jour du réveil et son coucher à la veille`() {
        val friday = LocalDate.of(2026, 12, 25)
        assertEquals(friday, GoalId.SLEEP_DURATION.wakeDateFor(friday))
        assertEquals(friday, GoalId.BEDTIME.wakeDateFor(friday.minusDays(1)))
    }

    @Test
    fun `l'écart à la cible est positif au-delà, absent sans mesure`() {
        fun gap(status: GoalStatus, value: Double) =
            GoalProgress(GoalId.BEDTIME, status, value, 660.0, 0f, halfDone = false).minutesFromTarget

        assertEquals(-10, gap(GoalStatus.MET, 650.0))
        assertEquals(90, gap(GoalStatus.MISSED, 750.0))
        assertNull(gap(GoalStatus.UNKNOWN, 0.0))
    }
}
