package fr.saime.domain.engine.day

import fr.saime.domain.model.Entry
import fr.saime.domain.model.EntrySource
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.Settings
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.jupiter.api.Test

class WaterDayTest {
    @Test
    fun `la taille du verre ne se précise que si elle n'est pas celle par défaut`() {
        assertEquals(null, Settings().customGlassMl)
        assertEquals(330, Settings(glassSizeMl = 330).customGlassMl)
    }


    private val date = LocalDate.of(2026, 12, 25)
    private val zone = ZoneId.of("Europe/Paris")

    private fun drink(id: Long, at: LocalDateTime, ml: Int = 250, goal: GoalId = GoalId.WATER) =
        Entry(id, goal, date, at.atZone(zone).toInstant(), ml.toDouble(), EntrySource.MANUAL)

    private fun drinks(count: Int, ml: Int = 250) =
        List(count) { drink(it + 1L, date.atTime(9, 0).plusHours(it.toLong()), ml) }

    private fun day(entries: List<Entry>, glassSizeMl: Int = 250, targetMl: Double = 2_000.0) =
        WaterDay.of(date, entries, targetMl, glassSizeMl, zone)

    @Test
    fun `sans rien boire, huit verres vides et rien a annuler`() {
        val day = day(emptyList())
        assertEquals(List(8) { 0f }, day.glasses)
        assertEquals(8, day.remaining)
        assertFalse(day.canUndo)
        assertFalse(day.reached)
    }

    @Test
    fun `trois verres en remplissent trois sur huit`() {
        val day = day(drinks(3))
        assertEquals(750.0, day.totalMl)
        assertEquals(List(3) { 1f } + List(5) { 0f }, day.glasses)
        assertEquals(3, day.fullGlasses)
        assertEquals(5, day.remaining)
        assertTrue(day.canUndo)
    }

    @Test
    fun `le huitieme verre atteint la cible, le neuvieme s'ajoute a la rangee`() {
        assertFalse(day(drinks(7)).reached)
        val eight = day(drinks(8))
        assertTrue(eight.reached)
        assertEquals(8, eight.glasses.size)
        val nine = day(drinks(9))
        assertEquals(List(9) { 1f }, nine.glasses)
        assertEquals(2_250.0, nine.totalMl)
        assertTrue(nine.reached)
    }

    @Test
    fun `une autre taille de verre change leur nombre, pas ce qui est deja bu`() {
        val day = day(drinks(3), glassSizeMl = 500)
        assertEquals(500, day.glassSizeMl)
        assertEquals(750.0, day.totalMl)
        assertEquals(listOf(1f, 0.5f, 0f, 0f), day.glasses)
        assertEquals(1, day.fullGlasses)
        assertEquals(3, day.remaining)
    }

    @Test
    fun `une cible qui ne tombe pas juste demande un verre de plus`() {
        assertEquals(7, day(emptyList(), glassSizeMl = 300).glasses.size)
        assertEquals(1, day(drinks(6, ml = 300), glassSizeMl = 300).remaining)
        assertTrue(day(drinks(7, ml = 300), glassSizeMl = 300).reached)
    }

    @Test
    fun `les verres vont du plus recent au plus ancien, sans les autres objectifs`() {
        val chapter = drink(9, date.atTime(20, 0), goal = GoalId.READING)
        val day = day(drinks(3) + chapter)
        assertEquals(listOf(3L, 2L, 1L), day.drinks.map { it.id })
        assertEquals(date.atTime(11, 0), day.drinks.first().at)
        assertEquals(750.0, day.totalMl)
    }

    @Test
    fun `un verre ajoute le lendemain est signale`() {
        val late = drink(2, date.plusDays(1).atTime(8, 30))
        assertEquals(listOf(true, false), day(drinks(1) + late).drinks.map { it.addedLater })
    }
}
