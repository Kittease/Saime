package fr.saime.domain.repo

import fr.saime.domain.model.DaySummary
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

/** Les journées calculées. Les listes sont chronologiques ; les périodes incluent leurs bornes. */
interface DayRepository {
    /** `null` tant que la journée n'a pas été calculée. */
    fun observeDay(date: LocalDate): Flow<DaySummary?>
    fun observeRange(days: ClosedRange<LocalDate>): Flow<List<DaySummary>>

    suspend fun getDay(date: LocalDate): DaySummary?
    suspend fun getRange(days: ClosedRange<LocalDate>): List<DaySummary>

    /** Date de la dernière journée clôturée : les suivantes, jusqu'à hier, restent à clôturer. */
    suspend fun lastClosedDate(): LocalDate?

    /** Écrit ces journées, en remplaçant celles qui existent aux mêmes dates, en une seule transaction. */
    suspend fun save(days: List<DaySummary>)
}
