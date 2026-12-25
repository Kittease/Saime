package fr.saime.domain.time

import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals

class ClockTest {
    private val christmas = LocalDate.of(2026, 12, 25)

    @Test
    fun `le jour change à minuit, heure locale`() {
        val clock = FixedClock("2026-12-25T23:59")
        assertEquals(christmas, clock.today())

        clock.advance(Duration.ofMinutes(1))
        assertEquals(christmas.plusDays(1), clock.today())
    }

    @Test
    fun `le jour dépend du fuseau`() {
        val clock = FixedClock("2026-12-25T21:00")

        clock.moveTo(ZoneId.of("Asia/Tokyo"))

        assertEquals(christmas.plusDays(1), clock.today())
    }

    @Test
    fun `l'horloge de test se règle`() {
        val clock = FixedClock("2026-12-25T21:00")

        clock.set("2026-12-26T08:00")

        assertEquals(FixedClock("2026-12-26T08:00").now(), clock.now())
    }
}
