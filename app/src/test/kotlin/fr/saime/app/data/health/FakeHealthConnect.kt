package fr.saime.app.data.health

import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.aggregate.AggregationResult
import androidx.health.connect.client.aggregate.AggregationResultGroupedByPeriod
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.metadata.DataOrigin
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.request.AggregateGroupByPeriodRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.response.ReadRecordsResponse
import androidx.health.connect.client.time.TimeRangeFilter
import fr.saime.domain.time.FixedClock
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset

/**
 * Doublure de Health Connect : garde des pas, des nuits et des séances en mémoire, et répond comme le vrai client aux
 * requêtes de [StepsSource], [SleepSource] et [ExerciseSource], filtre d'origine et bornes de temps compris.
 */
class FakeHealthConnect : HealthPlatform {
    val steps = mutableListOf<StepsRecord>()
    val sleep = mutableListOf<SleepSessionRecord>()
    val exercises = mutableListOf<ExerciseSessionRecord>()
    var availability = HealthAvailability.AVAILABLE
    var granted = HealthReadPermission.entries.toSet()

    /** Levée par chaque lecture. */
    var failure: Exception? = null

    /** Applications que Santé Connect accepte d'additionner. */
    var aggregated = setOf(HealthModule.MI_FITNESS, PHONE)
    var reads = 0

    val connect = HealthConnect(this, setOf(HealthModule.MI_FITNESS))

    private val client = mockk<HealthConnectClient> {
        every { permissionController } returns mockk<PermissionController> {
            coEvery { getGrantedPermissions() } answers { granted.map { it.androidName }.toSet() }
        }
        coEvery { aggregateGroupByPeriod(any()) } answers { totalsByDay(firstArg()) }
        // Une seule réponse pour tous les types : mockk ne distingue pas les requêtes par leur type d'enregistrement.
        coEvery { readRecords(any<ReadRecordsRequest<Record>>()) } answers { recordsOf(firstArg()) }
    }

    override fun availability() = availability
    override fun client(): HealthConnectClient =
        client.also { check(availability == HealthAvailability.AVAILABLE) { "client demandé sans Health Connect" } }

    /** [start] et [end] à l'heure de Paris, au format `2026-12-25T09:00`. */
    fun addSteps(count: Long, start: String, end: String, receivedAt: String = end, app: String = HealthModule.MI_FITNESS) {
        val from = instant(start)
        val to = instant(end)
        steps += StepsRecord(
            startTime = from,
            startZoneOffset = offset(from),
            endTime = to,
            endZoneOffset = offset(to),
            count = count,
            metadata = metadata(app, instant(receivedAt)),
        )
    }

    /** [awake] : début et fin de chaque phase d'éveil ; le reste de la nuit est alors en sommeil léger. */
    fun addSleep(
        start: String,
        end: String,
        vararg awake: Pair<String, String>,
        awakeStage: Int = SleepSessionRecord.STAGE_TYPE_AWAKE,
        app: String = HealthModule.MI_FITNESS,
    ) {
        val from = instant(start)
        val to = instant(end)
        val awakenings = awake.map { (first, last) -> SleepSessionRecord.Stage(instant(first), instant(last), awakeStage) }
        val bounds = listOf(from) + awakenings.flatMap { listOf(it.startTime, it.endTime) } + to
        val asleep = bounds.chunked(2).map { (first, last) ->
            SleepSessionRecord.Stage(first, last, SleepSessionRecord.STAGE_TYPE_LIGHT)
        }
        sleep += SleepSessionRecord(
            startTime = from,
            startZoneOffset = offset(from),
            endTime = to,
            endZoneOffset = offset(to),
            metadata = metadata(app, to),
            stages = if (awake.isEmpty()) emptyList() else (awakenings + asleep).sortedBy { it.startTime },
        )
    }

    /** [type] : une constante `ExerciseSessionRecord.EXERCISE_TYPE_…`. */
    fun addExercise(id: String, type: Int, start: String, end: String, app: String = HealthModule.MI_FITNESS) {
        val from = instant(start)
        val to = instant(end)
        exercises += ExerciseSessionRecord(
            startTime = from,
            startZoneOffset = offset(from),
            endTime = to,
            endZoneOffset = offset(to),
            metadata = metadata(app, to, id),
            exerciseType = type,
        )
    }

    private fun totalsByDay(request: AggregateGroupByPeriodRequest): List<AggregationResultGroupedByPeriod> {
        onRead()
        val range = request.field<TimeRangeFilter>("timeRangeFilter")
        val origins = request.field<Set<DataOrigin>>("dataOriginFilter")
        val end = checkNotNull(range.localEndTime)
        return generateSequence(checkNotNull(range.localStartTime)) { it.plusDays(1) }
            .takeWhile { it < end }
            .map { day ->
                val counted = steps.filter {
                    it.isFrom(origins) && it.metadata.dataOrigin.packageName in aggregated &&
                        it.localStart() >= day && it.localStart() < day.plusDays(1)
                }
                val total = counted.takeIf { it.isNotEmpty() }
                    ?.let { mapOf(StepsRecord.COUNT_TOTAL.metricKey to it.sumOf(StepsRecord::count)) }.orEmpty()
                AggregationResultGroupedByPeriod(
                    AggregationResult(total, emptyMap(), counted.map { it.metadata.dataOrigin }.toSet()),
                    day,
                    day.plusDays(1),
                )
            }.toList()
    }

    private fun recordsOf(request: ReadRecordsRequest<Record>): ReadRecordsResponse<Record> {
        onRead()
        val start = checkNotNull(request.timeRangeFilter.localStartTime)
        val end = checkNotNull(request.timeRangeFilter.localEndTime)
        val saved: List<Pair<LocalDateTime, Record>> = when (request.recordType) {
            StepsRecord::class -> steps.map { it.localStart() to it }
            SleepSessionRecord::class ->
                sleep.map { LocalDateTime.ofInstant(it.startTime, it.startZoneOffset) to it }
            ExerciseSessionRecord::class ->
                exercises.map { LocalDateTime.ofInstant(it.startTime, it.startZoneOffset) to it }
            else -> error("type non géré : ${request.recordType}")
        }
        val found = saved
            .filter { (at, record) -> record.isFrom(request.dataOriginFilter) && at >= start && at < end }
            .sortedBy { (at, _) -> at }
            .map { (_, record) -> record }
        val ordered = if (request.ascendingOrder) found else found.reversed()
        return ReadRecordsResponse(ordered.take(request.pageSize), null)
    }

    private fun onRead() {
        reads++
        failure?.let { throw it }
    }

    private fun Record.isFrom(origins: Set<DataOrigin>) = origins.isEmpty() || metadata.dataOrigin in origins

    private fun StepsRecord.localStart(): LocalDateTime = LocalDateTime.ofInstant(startTime, startZoneOffset)

    companion object {
        /** L'origine sous laquelle Android range les pas du téléphone. */
        const val PHONE = "android"

        fun instant(local: String): Instant = LocalDateTime.parse(local).atZone(FixedClock.PARIS).toInstant()

        private fun offset(at: Instant): ZoneOffset = FixedClock.PARIS.rules.getOffset(at)

        /** Le constructeur de [Metadata] et les champs des requêtes sont internes à la bibliothèque. */
        private fun metadata(app: String, modifiedAt: Instant, id: String = ""): Metadata = Metadata::class.java.constructors
            .single { it.parameterCount == 7 }
            .newInstance(Metadata.RECORDING_METHOD_AUTOMATICALLY_RECORDED, id, DataOrigin(app), modifiedAt, null, 0L, null)
            as Metadata

        @Suppress("UNCHECKED_CAST")
        private fun <T> Any.field(name: String): T =
            javaClass.getDeclaredField(name).apply { isAccessible = true }.get(this) as T
    }
}
