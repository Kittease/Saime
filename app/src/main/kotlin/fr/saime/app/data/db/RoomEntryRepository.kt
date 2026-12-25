package fr.saime.app.data.db

import fr.saime.domain.model.Entry
import fr.saime.domain.model.EntrySource
import fr.saime.domain.model.GoalId
import fr.saime.domain.repo.EntryRepository
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

class RoomEntryRepository @Inject constructor(private val dao: EntryDao) : EntryRepository {
    override fun observeRange(days: ClosedRange<LocalDate>): Flow<List<Entry>> =
        dao.observeRange(days.start, days.endInclusive)
            .distinctUntilChanged()
            .map { rows -> rows.map(EntryEntity::toModel) }

    override suspend fun getRange(days: ClosedRange<LocalDate>): List<Entry> =
        dao.getRange(days.start, days.endInclusive).map(EntryEntity::toModel)

    override suspend fun get(id: Long): Entry? = dao.get(id)?.toModel()

    override suspend fun put(entry: Entry): Long = dao.put(entry.toEntity())

    override suspend fun putAll(entries: List<Entry>) = dao.putAll(entries.map(Entry::toEntity))

    override suspend fun delete(id: Long) = dao.delete(id)

    override suspend fun deleteByKey(goal: GoalId, date: LocalDate, source: EntrySource, key: String) =
        dao.deleteByKey(goal, date, source, key)

    override suspend fun deleteLatest(goal: GoalId, date: LocalDate, source: EntrySource): Entry? =
        dao.deleteLatest(goal, date, source)?.toModel()
}
