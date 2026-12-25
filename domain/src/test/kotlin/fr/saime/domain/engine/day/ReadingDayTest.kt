package fr.saime.domain.engine.day

import fr.saime.domain.model.Entry
import fr.saime.domain.model.EntrySource
import fr.saime.domain.model.GoalId
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals

class ReadingDayTest {

    private val today = LocalDate.of(2026, 12, 25)
    private val yesterday = today.minusDays(1)

    private fun entry(date: LocalDate, goal: GoalId = GoalId.READING, source: EntrySource = EntrySource.MANUAL) =
        Entry(goal = goal, date = date, at = date.atTime(21, 0).toInstant(ZoneOffset.UTC), value = 1.0, source = source)

    @Test
    fun `sans lecture, tout est à zéro et rien ne se retire`() {
        assertEquals(ReadingDay(chapters = 0, total = 0, canRemove = false), ReadingDay.of(today, emptyList()))
    }

    @Test
    fun `la journée ne compte que ses chapitres, le total les compte tous`() {
        val entries = listOf(entry(today.minusDays(40)), entry(yesterday), entry(today), entry(today))

        assertEquals(ReadingDay(chapters = 2, total = 4, canRemove = true), ReadingDay.of(today, entries))
        assertEquals(ReadingDay(chapters = 1, total = 4, canRemove = true), ReadingDay.of(yesterday, entries))
    }

    @Test
    fun `les autres objectifs ne comptent pas`() {
        val entries = listOf(entry(today, GoalId.WATER), entry(yesterday))

        assertEquals(ReadingDay(chapters = 0, total = 1, canRemove = false), ReadingDay.of(today, entries))
    }

    @Test
    fun `seule une saisie manuelle se retire`() {
        val entries = listOf(entry(today, source = EntrySource.DEBUG))

        assertEquals(ReadingDay(chapters = 1, total = 1, canRemove = false), ReadingDay.of(today, entries))
    }
}
