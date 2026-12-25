package fr.saime.domain.model

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PausePeriodTest {
    private val monday = LocalDate.of(2026, 12, 21)

    @Test
    fun `une pause bornée inclut ses deux bornes`() {
        val pause = PausePeriod(from = monday, until = monday.plusDays(2))

        assertFalse(monday.minusDays(1) in pause)
        assertTrue(monday in pause)
        assertTrue(monday.plusDays(2) in pause)
        assertFalse(monday.plusDays(3) in pause)
    }

    @Test
    fun `une pause sans fin ne touche pas les jours d'avant`() {
        val pause = PausePeriod(from = monday)

        assertFalse(monday.minusDays(1) in pause)
        assertTrue(monday.plusYears(1) in pause)
    }
}
