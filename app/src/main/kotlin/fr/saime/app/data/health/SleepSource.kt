package fr.saime.app.data.health

import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.request.ReadRecordsRequest
import fr.saime.domain.engine.sleep.Night
import fr.saime.domain.engine.sleep.SleepEngine
import fr.saime.domain.engine.sleep.SleepSession
import fr.saime.domain.engine.sleep.TimeSpan
import fr.saime.domain.model.Entry
import fr.saime.domain.model.EntryKeys
import fr.saime.domain.model.EntryMeta
import fr.saime.domain.model.EntrySource
import fr.saime.domain.model.GoalId
import fr.saime.domain.repo.EntryRepository
import fr.saime.domain.source.AutoSource
import fr.saime.domain.source.SourceResult
import fr.saime.domain.time.Clock
import fr.saime.domain.time.bedtimeToMinutes
import java.time.LocalDate
import javax.inject.Inject

/**
 * La nuit de chaque jour, mesurée par la montre : une entrée pour la durée et une pour le coucher, absentes tant que
 * rien n'est arrivé.
 */
class SleepSource @Inject constructor(
    private val health: HealthConnect,
    private val entries: EntryRepository,
    private val clock: Clock,
) : AutoSource {
    override val id: String = ID

    override suspend fun isAvailable(): Boolean = health.canRead(HealthReadPermission.SLEEP)

    override suspend fun refresh(days: List<LocalDate>): SourceResult {
        if (days.isEmpty()) return SourceResult.Success(written = 0)
        return health.read { client ->
            val nights = SleepEngine.nights(client.sessions(days), clock.zone()).filterKeys { it in days }
            val measured = nights.flatMap { (date, night) -> night.toEntries(date) }
            entries.replaceMeasures(setOf(GoalId.SLEEP_DURATION, GoalId.BEDTIME), days, measured)
            measured.size
        }
    }

    private suspend fun HealthConnectClient.sessions(days: List<LocalDate>): List<SleepSession> =
        readRecords(
            ReadRecordsRequest(
                recordType = SleepSessionRecord::class,
                // Depuis la veille : la nuit du premier jour y commence.
                timeRangeFilter = wholeDays(days.min().minusDays(1), days.max()),
                dataOriginFilter = health.watchOrigins,
            ),
        ).records.map { record ->
            SleepSession(
                span = TimeSpan(record.startTime, record.endTime),
                awake = record.stages.filter { it.stage in AWAKE_STAGES }.map { TimeSpan(it.startTime, it.endTime) },
            )
        }

    private fun Night.toEntries(date: LocalDate): List<Entry> = listOf(
        Entry(
            goal = GoalId.SLEEP_DURATION,
            date = date,
            at = end,
            value = asleep.toMinutes().toDouble(),
            source = EntrySource.HEALTH_CONNECT,
            key = EntryKeys.NIGHT,
            meta = mapOf(EntryMeta.START to start.toString(), EntryMeta.END to end.toString()),
        ),
        Entry(
            goal = GoalId.BEDTIME,
            date = date,
            at = start,
            value = bedtimeToMinutes(start.atZone(clock.zone()).toLocalTime()).toDouble(),
            source = EntrySource.HEALTH_CONNECT,
            key = EntryKeys.NIGHT,
        ),
    )

    companion object {
        const val ID = "sleep"

        private val AWAKE_STAGES = setOf(
            SleepSessionRecord.STAGE_TYPE_AWAKE,
            SleepSessionRecord.STAGE_TYPE_AWAKE_IN_BED,
            SleepSessionRecord.STAGE_TYPE_OUT_OF_BED,
        )
    }
}
