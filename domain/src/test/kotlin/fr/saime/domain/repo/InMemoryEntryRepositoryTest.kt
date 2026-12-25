package fr.saime.domain.repo

import app.cash.turbine.test
import fr.saime.domain.model.Entry
import fr.saime.domain.model.EntryKeys
import fr.saime.domain.model.EntrySource
import fr.saime.domain.model.GoalId
import java.time.Instant
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.test.runTest

class InMemoryEntryRepositoryTest {
    private val repository = InMemoryEntryRepository()
    private val day = LocalDate.of(2026, 12, 25)
    private val morning = Instant.parse("2026-12-25T08:00:00Z")

    private fun steps(value: Double, date: LocalDate = day, source: EntrySource = EntrySource.HEALTH_CONNECT) =
        Entry(goal = GoalId.STEPS, date = date, at = morning, value = value, source = source, key = EntryKeys.DAY)

    private fun glass(hour: Long, date: LocalDate = day) = Entry(
        goal = GoalId.WATER,
        date = date,
        at = morning.plusSeconds(hour * 3600),
        value = 250.0,
        source = EntrySource.MANUAL,
    )

    @Test
    fun `une seconde écriture de même clé remplace la première`() = runTest {
        repository.put(steps(4_000.0))
        val id = repository.put(steps(6_200.0))

        assertEquals(listOf(steps(6_200.0).copy(id = id)), repository.getDay(day))
    }

    @Test
    fun `putAll remplace aussi par clé`() = runTest {
        repository.put(steps(4_000.0))
        repository.putAll(listOf(steps(5_000.0), steps(6_200.0)))

        assertEquals(listOf(6_200.0), repository.getDay(day).map { it.value })
    }

    @Test
    fun `chaque composante de la clé distingue deux entrées`() = runTest {
        repository.putAll(
            listOf(
                steps(1.0),
                steps(2.0, date = day.minusDays(1)),
                steps(3.0, source = EntrySource.MANUAL),
                steps(4.0).copy(goal = GoalId.SCREEN_TIME),
                steps(5.0).copy(key = "autre"),
            ),
        )

        assertEquals(5, repository.getRange(day.minusDays(1)..day).size)
    }

    @Test
    fun `sans clé, les entrées s'accumulent`() = runTest {
        repeat(3) { repository.put(glass(hour = 1)) }

        assertEquals(3, repository.getDay(day).map { it.id }.toSet().size)
    }

    @Test
    fun `une entrée réécrite avec son identifiant est modifiée`() = runTest {
        val id = repository.put(glass(hour = 1))
        repository.put(repository.get(id)!!.copy(value = 330.0))

        assertEquals(listOf(330.0), repository.getDay(day).map { it.value })
    }

    @Test
    fun `les entrées sont triées par moment et filtrées par période`() = runTest {
        val late = repository.put(glass(hour = 5))
        val early = repository.put(glass(hour = 1))
        repository.put(glass(hour = 1, date = day.plusDays(1)))

        assertEquals(listOf(early, late), repository.getRange(day.minusDays(3)..day).map { it.id })
    }

    @Test
    fun `deleteLatest retire l'entrée la plus récente du jour, pas la dernière écrite`() = runTest {
        repository.put(glass(hour = 5))
        repository.put(glass(hour = 1))
        repository.put(glass(hour = 9, date = day.plusDays(1)))

        assertEquals(glass(hour = 5).at, repository.deleteLatest(GoalId.WATER, day)?.at)
        assertEquals(listOf(glass(hour = 1).at), repository.getDay(day).map { it.at })
    }

    @Test
    fun `deleteLatest sans entrée ne fait rien`() = runTest {
        repository.put(steps(4_000.0))

        assertNull(repository.deleteLatest(GoalId.WATER, day))
        assertEquals(1, repository.getDay(day).size)
    }

    @Test
    fun `deleteByKey ne retire que la source visée`() = runTest {
        repository.put(steps(4_000.0))
        repository.put(steps(5_000.0, source = EntrySource.MANUAL))

        repository.deleteByKey(GoalId.STEPS, day, EntrySource.MANUAL, EntryKeys.DAY)

        assertEquals(listOf(EntrySource.HEALTH_CONNECT), repository.getDay(day).map { it.source })
    }

    @Test
    fun `le flux d'un jour émet à chaque changement de ce jour seulement`() = runTest {
        repository.observeDay(day).test {
            assertEquals(emptyList(), awaitItem())
            val id = repository.put(glass(hour = 1))
            assertEquals(listOf(id), awaitItem().map { it.id })
            repository.put(glass(hour = 1, date = day.plusDays(1)))
            expectNoEvents()
            repository.delete(id)
            assertEquals(emptyList(), awaitItem())
        }
    }
}
