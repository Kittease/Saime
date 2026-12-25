package fr.saime.domain.repo

import fr.saime.domain.model.Entry
import fr.saime.domain.model.EntrySource
import fr.saime.domain.model.GoalId
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

class InMemoryEntryRepository : EntryRepository {
    private data class Table(val rows: List<Entry> = emptyList(), val lastId: Long = 0)

    private val table = MutableStateFlow(Table())

    override fun observeRange(days: ClosedRange<LocalDate>): Flow<List<Entry>> =
        table.map { it.inRange(days) }.distinctUntilChanged()

    override suspend fun getRange(days: ClosedRange<LocalDate>): List<Entry> = table.value.inRange(days)

    override suspend fun get(id: Long): Entry? = table.value.rows.find { it.id == id }

    override suspend fun put(entry: Entry): Long {
        while (true) {
            val current = table.value
            val (next, id) = current.with(entry)
            if (table.compareAndSet(current, next)) return id
        }
    }

    override suspend fun putAll(entries: List<Entry>) =
        table.update { entries.fold(it) { table, entry -> table.with(entry).first } }

    override suspend fun delete(id: Long) = deleteWhere { it.id == id }

    override suspend fun deleteByKey(goal: GoalId, date: LocalDate, source: EntrySource, key: String) =
        deleteWhere { it.goal == goal && it.date == date && it.source == source && it.key == key }

    override suspend fun deleteLatest(goal: GoalId, date: LocalDate, source: EntrySource): Entry? {
        fun Table.latest() =
            rows.filter { it.goal == goal && it.date == date && it.source == source }.maxWithOrNull(ORDER)
        return table.getAndUpdate { it.copy(rows = it.rows - setOfNotNull(it.latest())) }.latest()
    }

    private fun deleteWhere(predicate: (Entry) -> Boolean) =
        table.update { it.copy(rows = it.rows.filterNot(predicate)) }

    private fun Table.inRange(days: ClosedRange<LocalDate>) = rows.filter { it.date in days }.sortedWith(ORDER)

    /** La ligne remplacée par clé garde son identifiant. */
    private fun Table.with(entry: Entry): Pair<Table, Long> {
        val sameKey = rows.find { entry.key != null && it.uniqueKey() == entry.uniqueKey() }
        val id = sameKey?.id ?: entry.id.takeIf { it != 0L } ?: (lastId + 1)
        val kept = rows.filterNot { it.id == id || (entry.id != 0L && it.id == entry.id) }
        return Table(kept + entry.copy(id = id), maxOf(lastId, id)) to id
    }

    private fun Entry.uniqueKey() = listOf(goal, date, source, key)

    private companion object {
        val ORDER = compareBy<Entry>({ it.at }, { it.id })
    }
}
