package fr.saime.app.data.health

import android.content.Context
import android.os.Bundle
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.time.TimeRangeFilter
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoMap
import dagger.multibindings.IntoSet
import dagger.multibindings.StringKey
import fr.saime.app.debug.DebugAction
import fr.saime.app.debug.DumpSection
import fr.saime.app.debug.optional
import fr.saime.app.debug.required
import fr.saime.app.sync.TodayStateHolder
import fr.saime.domain.source.SourceResult
import fr.saime.domain.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.format.DateTimeParseException
import javax.inject.Inject
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/**
 * Une application ne peut écrire dans Health Connect qu'en son nom. Pour simuler la montre, le build de debug accepte
 * donc les mesures de Saime comme si elles venaient de Mi Fitness ; seules ses actions de debug en écrivent.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class HealthDebugModule {
    @Binds
    @IntoMap
    @StringKey("HEALTH_STEPS")
    abstract fun steps(impl: HealthStepsAction): DebugAction

    @Binds
    @IntoMap
    @StringKey("HEALTH_SLEEP")
    abstract fun sleep(impl: HealthSleepAction): DebugAction

    @Binds
    @IntoMap
    @StringKey("healthConnect")
    abstract fun dump(impl: HealthDumpSection): DumpSection

    companion object {
        @Provides
        @IntoSet
        @WatchOrigin
        fun testRecords(@ApplicationContext context: Context): String = context.packageName
    }
}

/**
 * `HEALTH_STEPS --es at 2026-12-25T09:00 --ei minutes 30 --ei count 1200` : écrit des pas de test dans Health
 * Connect ; `--ez clear true` efface tous ceux que Saime y a écrits. À faire suivre de `REFRESH`.
 */
class HealthStepsAction @Inject constructor(
    private val health: HealthConnect,
    private val clock: Clock,
) : DebugAction {
    override suspend fun run(extras: Bundle): String {
        if (extras.optional("clear")?.toBooleanStrict() == true) {
            // Health Connect n'efface que les mesures de l'application qui le demande.
            health.client.deleteRecords(StepsRecord::class, TimeRangeFilter.after(Instant.EPOCH))
            return "Pas de test effacés de Health Connect"
        }
        val start = clock.instant(extras.required("at"))
        val minutes = extras.optional("minutes")?.toLongOrNull() ?: 30
        val count = requireNotNull(extras.required("count").toLongOrNull()) { "nombre de pas illisible" }
        val end = start + Duration.ofMinutes(minutes)
        val rules = clock.zone().rules
        health.client.insertRecords(
            listOf(
                StepsRecord(
                    startTime = start,
                    startZoneOffset = rules.getOffset(start),
                    endTime = end,
                    endZoneOffset = rules.getOffset(end),
                    count = count,
                    metadata = Metadata.manualEntry(),
                ),
            ),
        )
        return "$count pas de test écrits, de $start à $end"
    }
}

/**
 * `HEALTH_SLEEP --es start 2026-12-24T23:10 --es end 2026-12-25T07:00` : écrit une session de sommeil de test dans
 * Health Connect, avec une phase d'éveil en ajoutant `--es awake 2026-12-25T03:00 --ei awakeMinutes 20` ;
 * `--ez clear true` efface toutes celles que Saime y a écrites. À faire suivre de `REFRESH`.
 */
class HealthSleepAction @Inject constructor(
    private val health: HealthConnect,
    private val clock: Clock,
) : DebugAction {
    override suspend fun run(extras: Bundle): String {
        if (extras.optional("clear")?.toBooleanStrict() == true) {
            health.client.deleteRecords(SleepSessionRecord::class, TimeRangeFilter.after(Instant.EPOCH))
            return "Nuits de test effacées de Health Connect"
        }
        val start = clock.instant(extras.required("start"))
        val end = clock.instant(extras.required("end"))
        val stages = extras.optional("awake")?.let(clock::instant)?.let { awake ->
            val asleepAgain = awake + Duration.ofMinutes(extras.optional("awakeMinutes")?.toLongOrNull() ?: 20)
            listOf(
                SleepSessionRecord.Stage(start, awake, SleepSessionRecord.STAGE_TYPE_LIGHT),
                SleepSessionRecord.Stage(awake, asleepAgain, SleepSessionRecord.STAGE_TYPE_AWAKE),
                SleepSessionRecord.Stage(asleepAgain, end, SleepSessionRecord.STAGE_TYPE_LIGHT),
            )
        }.orEmpty()
        val rules = clock.zone().rules
        health.client.insertRecords(
            listOf(
                SleepSessionRecord(
                    startTime = start,
                    startZoneOffset = rules.getOffset(start),
                    endTime = end,
                    endZoneOffset = rules.getOffset(end),
                    metadata = Metadata.manualEntry(),
                    stages = stages,
                ),
            ),
        )
        return "Session de sommeil de test écrite, de $start à $end"
    }
}

internal fun Clock.instant(text: String): Instant = try {
    LocalDateTime.parse(text).atZone(zone()).toInstant()
} catch (e: DateTimeParseException) {
    throw IllegalArgumentException("date illisible « $text », attendu 2026-12-25T09:00", e)
}

/** Dans `DUMP` : l'accès à Health Connect, et ce que ses sources ont répondu au dernier rafraîchissement. */
class HealthDumpSection @Inject constructor(
    private val health: HealthConnect,
    private val holder: TodayStateHolder,
) : DumpSection {
    override suspend fun read(): JsonElement {
        val access = health.access()
        return buildJsonObject {
            put("availability", access.availability.name)
            putJsonArray("missing") { access.missing.forEach { add(it.name) } }
            for (id in listOf(StepsSource.ID, SleepSource.ID, ExerciseSource.ID)) {
                put(id, holder.state.value?.sources?.get(id)?.describe())
            }
        }
    }

    private fun SourceResult.describe(): String = when (this) {
        is SourceResult.Success -> "SUCCESS $written"
        SourceResult.Unavailable -> "UNAVAILABLE"
        is SourceResult.Failure -> "FAILURE $message"
    }
}
