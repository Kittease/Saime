package fr.saime.app.data.db

import android.app.Application
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cash.turbine.test
import fr.saime.domain.model.Entry
import fr.saime.domain.model.EntryKeys
import fr.saime.domain.model.EntryMeta
import fr.saime.domain.model.EntrySource
import fr.saime.domain.model.GoalId
import java.time.Instant
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class RoomEntryRepositoryTest {
    @get:Rule
    val room = DatabaseRule()

    private val repository by lazy { RoomEntryRepository(room.database.entryDao()) }
    private val day = LocalDate.of(2026, 12, 25)
    private val morning = Instant.parse("2026-12-25T08:00:00.123456789Z")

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
    fun `une entrée de chaque objectif se relit à l'identique, par jour et par période`() = runTest {
        val written = GoalId.entries.mapIndexed { index, goal ->
            val entry = Entry(
                goal = goal,
                date = day.minusDays(index % 2L),
                at = morning.plusSeconds(index.toLong()),
                value = 12.34 + index,
                source = EntrySource.entries[index % EntrySource.entries.size],
                key = "clé $index".takeIf { index % 3 != 0 },
                meta = mapOf(EntryMeta.BOOK to "L'été \"grec\" \uD83D\uDCD6", EntryMeta.LABEL to ""),
            )
            entry.copy(id = repository.put(entry))
        }

        assertEquals(written, repository.getRange(day.minusDays(1)..day))
        assertEquals(written.filter { it.date == day }, repository.getDay(day))
        assertEquals(written, written.map { repository.get(it.id) })
        assertEquals(written, repository.getRange(LocalDate.MIN..LocalDate.MAX))
    }

    @Test
    fun `une seconde écriture de même clé remplace la première et garde son identifiant`() = runTest {
        val first = repository.put(steps(4_000.0))
        val second = repository.put(steps(6_200.0).copy(meta = mapOf(EntryMeta.LAST_DATA_AT to "10:00")))

        assertEquals(first, second)
        assertEquals(
            listOf(steps(6_200.0).copy(id = first, meta = mapOf(EntryMeta.LAST_DATA_AT to "10:00"))),
            repository.getDay(day),
        )
    }

    @Test
    fun `putAll remplace aussi par clé, même au sein de la liste`() = runTest {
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
    fun `une entrée réécrite avec la clé d'une autre remplace les deux`() = runTest {
        val manual = repository.put(steps(1.0, source = EntrySource.MANUAL))
        val auto = repository.put(steps(2.0))

        repository.put(steps(3.0).copy(id = manual))

        assertEquals(listOf(steps(3.0).copy(id = auto)), repository.getDay(day))
    }

    @Test
    fun `deleteLatest retire le verre le plus récent du jour, pas le dernier écrit`() = runTest {
        repository.put(glass(hour = 5))
        repository.put(glass(hour = 1))
        repository.put(glass(hour = 9, date = day.plusDays(1)))
        repository.put(steps(4_000.0, source = EntrySource.MANUAL).copy(at = glass(hour = 10).at))

        assertEquals(glass(hour = 5).at, repository.deleteLatest(GoalId.WATER, day)?.at)
        assertEquals(
            listOf(glass(hour = 1).at),
            repository.getDay(day).filter { it.goal == GoalId.WATER }.map { it.at },
        )
        assertEquals(3, repository.getRange(day..day.plusDays(1)).size)
    }

    @Test
    fun `à la même seconde, deleteLatest retire le dernier verre écrit`() = runTest {
        val first = repository.put(glass(hour = 1))
        val second = repository.put(glass(hour = 1))

        assertEquals(second, repository.deleteLatest(GoalId.WATER, day)?.id)
        assertEquals(first, repository.deleteLatest(GoalId.WATER, day)?.id)
        assertNull(repository.deleteLatest(GoalId.WATER, day))
    }

    @Test
    fun `deleteByKey ne retire que la source visée`() = runTest {
        repository.put(steps(4_000.0))
        repository.put(steps(5_000.0, source = EntrySource.MANUAL))

        repository.deleteByKey(GoalId.STEPS, day, EntrySource.MANUAL, EntryKeys.DAY)

        assertEquals(listOf(EntrySource.HEALTH_CONNECT), repository.getDay(day).map { it.source })
    }

    @Test
    fun `le flux d'un jour émet à chaque changement de ce jour, une fois par putAll`() = runTest {
        repository.observeDay(day).test {
            assertEquals(emptyList(), awaitItem())
            val id = repository.put(glass(hour = 1))
            assertEquals(listOf(id), awaitItem().map { it.id })
            repository.putAll(listOf(glass(hour = 2), glass(hour = 3), glass(hour = 1, date = day.plusDays(1))))
            assertEquals(3, awaitItem().size)
            repository.put(glass(hour = 2, date = day.plusDays(1)))
            repository.delete(id)
            assertEquals(2, awaitItem().size)
            expectNoEvents()
        }
    }
}
