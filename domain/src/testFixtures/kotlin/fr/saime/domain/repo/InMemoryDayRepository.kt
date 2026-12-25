package fr.saime.domain.repo

import fr.saime.domain.model.DaySummary
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

class InMemoryDayRepository(initial: List<DaySummary> = emptyList()) : DayRepository {
    private val days = MutableStateFlow(initial.associateBy { it.date })

    override fun observeDay(date: LocalDate): Flow<DaySummary?> = days.map { it[date] }.distinctUntilChanged()

    override fun observeRange(days: ClosedRange<LocalDate>): Flow<List<DaySummary>> =
        this.days.map { it.inRange(days) }.distinctUntilChanged()

    override suspend fun getDay(date: LocalDate): DaySummary? = days.value[date]

    override suspend fun getRange(days: ClosedRange<LocalDate>): List<DaySummary> = this.days.value.inRange(days)

    override suspend fun lastClosedDate(): LocalDate? =
        days.value.values.filter { it.closed }.maxOfOrNull { it.date }

    override suspend fun save(days: List<DaySummary>) = this.days.update { it + days.associateBy(DaySummary::date) }

    private fun Map<LocalDate, DaySummary>.inRange(range: ClosedRange<LocalDate>) =
        values.filter { it.date in range }.sortedBy { it.date }
}
