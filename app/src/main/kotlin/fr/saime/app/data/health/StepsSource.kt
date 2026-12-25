package fr.saime.app.data.health

import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.request.AggregateGroupByPeriodRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import fr.saime.domain.model.Entry
import fr.saime.domain.model.EntryKeys
import fr.saime.domain.model.EntryMeta
import fr.saime.domain.model.EntrySource
import fr.saime.domain.model.GoalId
import fr.saime.domain.repo.EntryRepository
import fr.saime.domain.source.AutoSource
import fr.saime.domain.source.SourceResult
import java.time.Instant
import java.time.LocalDate
import java.time.Period
import javax.inject.Inject

/**
 * Le total de pas de chaque jour, compté par la montre : une entrée par jour, absente tant que rien n'est arrivé.
 * Un jour sans mesure n'est jamais un zéro : Mi Fitness n'a peut-être pas encore synchronisé.
 */
class StepsSource @Inject constructor(
    private val health: HealthConnect,
    private val entries: EntryRepository,
) : AutoSource {
    override val id: String = ID

    override suspend fun isAvailable(): Boolean = health.canRead(HealthReadPermission.STEPS)

    override suspend fun refresh(days: List<LocalDate>): SourceResult {
        if (days.isEmpty()) return SourceResult.Success(written = 0)
        return health.read { client ->
            val measured = client.readDays(days)
            entries.replaceMeasures(setOf(GoalId.STEPS), days, measured)
            measured.size
        }
    }

    private suspend fun HealthConnectClient.readDays(days: List<LocalDate>): List<Entry> {
        // Jusqu'à minuit, même aujourd'hui : la dernière tranche de Mi Fitness peut finir après maintenant.
        val totals = aggregateGroupByPeriod(
            AggregateGroupByPeriodRequest(
                metrics = setOf(StepsRecord.COUNT_TOTAL),
                timeRangeFilter = wholeDays(days.min(), days.max()),
                timeRangeSlicer = Period.ofDays(1),
                dataOriginFilter = health.watchOrigins,
            ),
        )
        return totals.mapNotNull { bucket ->
            val date = bucket.startTime.toLocalDate().takeIf { it in days } ?: return@mapNotNull null
            val lastDataAt = lastDataAt(date) ?: return@mapNotNull null
            // Santé Connect n'additionne que les applications de sa liste « Sources de données et priorité ».
            val count = bucket.result[StepsRecord.COUNT_TOTAL] ?: throw StepsNotCountedException(date)
            Entry(
                goal = GoalId.STEPS,
                date = date,
                at = lastDataAt,
                value = count.toDouble(),
                source = EntrySource.HEALTH_CONNECT,
                key = EntryKeys.DAY,
                meta = mapOf(EntryMeta.LAST_DATA_AT to lastDataAt.toString()),
            )
        }
    }

    /**
     * Jusqu'à quand les pas du jour sont connus. Une tranche de 30 min reçue avant sa fin ne dit rien de ce qui
     * suit sa réception.
     */
    private suspend fun HealthConnectClient.lastDataAt(date: LocalDate): Instant? =
        readRecords(
            ReadRecordsRequest(
                recordType = StepsRecord::class,
                timeRangeFilter = wholeDays(date, date),
                dataOriginFilter = health.watchOrigins,
                ascendingOrder = false,
                pageSize = 1,
            ),
        ).records.firstOrNull()?.let { minOf(it.endTime, it.metadata.lastModifiedTime) }

    companion object {
        const val ID = "steps"
    }
}

/** À corriger dans Santé Connect : relire n'y changera rien. */
class StepsNotCountedException(date: LocalDate) : IllegalStateException(
    "des pas existent le $date, mais leur application n'est pas une source d'activité dans Santé Connect",
)
