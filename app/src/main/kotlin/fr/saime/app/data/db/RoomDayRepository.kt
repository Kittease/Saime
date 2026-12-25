package fr.saime.app.data.db

import fr.saime.domain.model.DaySummary
import fr.saime.domain.repo.DayRepository
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

class RoomDayRepository @Inject constructor(private val dao: DayDao) : DayRepository {
    override fun observeDay(date: LocalDate): Flow<DaySummary?> = observeRange(date..date).map { it.firstOrNull() }

    override fun observeRange(days: ClosedRange<LocalDate>): Flow<List<DaySummary>> =
        dao.observeRange(days.start, days.endInclusive)
            .map { rows -> rows.map(DayWithGoals::toModel) }
            .distinctUntilChanged()

    override suspend fun getDay(date: LocalDate): DaySummary? = getRange(date..date).firstOrNull()

    override suspend fun getRange(days: ClosedRange<LocalDate>): List<DaySummary> =
        dao.getRange(days.start, days.endInclusive).map(DayWithGoals::toModel)

    override suspend fun lastClosedDate(): LocalDate? = dao.lastClosedDate()

    override suspend fun save(days: List<DaySummary>) = dao.save(days)
}
