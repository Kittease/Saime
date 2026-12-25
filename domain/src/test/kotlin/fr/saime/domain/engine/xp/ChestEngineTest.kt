package fr.saime.domain.engine.xp

import fr.saime.domain.model.Chest
import fr.saime.domain.model.ChestReward
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ChestEngineTest {
    private val firstDate = LocalDate.of(2026, 12, 25)
    private val dates = List(1_000) { firstDate.plusDays(it.toLong()) }

    private fun reward(date: LocalDate, full: Boolean = false) = ChestEngine.reward(date, freezeStockFull = full)

    @Test
    fun `une journée parfaite clôturée donne un coffre disponible le lendemain`() {
        val day = closedDay(met = 7)
        val chest = ChestEngine.chestFor(day)
        assertEquals(Chest(earnedOn = day.date), chest)
        assertEquals(day.date.plusDays(1), chest?.availableOn)
    }

    @Test
    fun `pas de coffre pour une journée en cours, imparfaite ou sans objectif`() {
        assertNull(ChestEngine.chestFor(closedDay(met = 7).copy(closed = false)))
        assertNull(ChestEngine.chestFor(closedDay(met = 6)))
        assertNull(ChestEngine.chestFor(day(emptyList(), threshold = 0)))
    }

    @Test
    fun `le coffre d'une date donnée est toujours le même`() {
        dates.forEach { assertEquals(reward(it), reward(it)) }
    }

    @Test
    fun `le tirage ne change pas d'une version de l'application à l'autre`() {
        val expected = listOf(12, 28, 35, 10, 43, 11, 28, 26, 11, 46, 42).map(ChestReward::Xp) + ChestReward.Freeze
        assertEquals(expected, dates.take(12).map { reward(it) })
    }

    @Test
    fun `la répartition sur 1 000 dates est proche de 70, 20 et 10 pour cent`() {
        val rewards = dates.map { reward(it) }
        val amounts = rewards.filterIsInstance<ChestReward.Xp>().map { it.amount }
        assertTrue(amounts.all { it in 10..50 })
        val small = amounts.count { it <= 30 }
        val large = amounts.count { it >= 31 }
        val freezes = rewards.count { it == ChestReward.Freeze }
        assertTrue(small in 660..740, "petits : $small")
        assertTrue(large in 165..235, "grands : $large")
        assertTrue(freezes in 75..125, "gels : $freezes")
    }

    @Test
    fun `tous les montants possibles sortent`() {
        val amounts = dates.map { reward(it) }.filterIsInstance<ChestReward.Xp>().map { it.amount }.toSet()
        assertEquals((10..50).toSet(), amounts)
    }

    @Test
    fun `stock de gels plein, le gel devient 50 XP et le reste ne change pas`() {
        dates.forEach { date ->
            val normal = reward(date)
            val expected = if (normal == ChestReward.Freeze) ChestReward.Xp(50) else normal
            assertEquals(expected, reward(date, full = true))
        }
    }
}
