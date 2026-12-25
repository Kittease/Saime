package fr.saime.app.data.health

import android.os.Bundle
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.metadata.Device
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.time.TimeRangeFilter
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoMap
import dagger.multibindings.StringKey
import fr.saime.app.debug.DebugAction
import fr.saime.app.debug.DumpSection
import fr.saime.app.debug.optional
import fr.saime.app.debug.required
import fr.saime.domain.repo.SuggestionRepository
import fr.saime.domain.time.Clock
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.put

/**
 * `HEALTH_EXERCISE --ei type 56 --es at 2026-12-25T18:00 --ei minutes 32` : écrit une séance de test dans Health
 * Connect ; `--ez clear true` efface toutes celles que Saime y a écrites. À faire suivre de `REFRESH`. Le type est une
 * constante `ExerciseSessionRecord.EXERCISE_TYPE_…` : 56 course, 79 marche, 70 renforcement, 83 yoga, 0 autre.
 */
class HealthExerciseAction @Inject constructor(
    private val health: HealthConnect,
    private val clock: Clock,
) : DebugAction {
    override suspend fun run(extras: Bundle): String {
        if (extras.optional("clear")?.toBooleanStrict() == true) {
            health.client.deleteRecords(ExerciseSessionRecord::class, TimeRangeFilter.after(Instant.EPOCH))
            return "Séances de test effacées de Health Connect"
        }
        val type = requireNotNull(extras.required("type").toIntOrNull()) { "type illisible, attendu un nombre" }
        val start = clock.instant(extras.required("at"))
        val minutes = requireNotNull(extras.required("minutes").toLongOrNull()?.takeIf { it > 0 }) {
            "durée illisible, attendu un nombre de minutes"
        }
        val end = start + Duration.ofMinutes(minutes)
        val rules = clock.zone().rules
        val id = health.client.insertRecords(
            listOf(
                ExerciseSessionRecord(
                    startTime = start,
                    startZoneOffset = rules.getOffset(start),
                    endTime = end,
                    endZoneOffset = rules.getOffset(end),
                    // Comme Mi Fitness : la même séance écrite deux fois garde son identifiant.
                    metadata = Metadata.autoRecorded(
                        device = Device(type = Device.TYPE_WATCH),
                        clientRecordId = "test-$start-$end",
                    ),
                    exerciseType = type,
                ),
            ),
        ).recordIdsList.single()
        return "Séance de test écrite, de $start à $end : $id"
    }
}

/** Dans `DUMP` : les séances qui attendent une réponse, pour hier et aujourd'hui. */
class SuggestionsDumpSection @Inject constructor(
    private val suggestions: SuggestionRepository,
    private val clock: Clock,
) : DumpSection {
    override suspend fun read(): JsonElement {
        val pending = suggestions.observePending(clock.today().minusDays(1)).first()
        return buildJsonArray {
            pending.forEach {
                addJsonObject {
                    put("id", it.id)
                    put("date", it.date.toString())
                    put("startedAt", it.startedAt.toString())
                    put("minutes", it.durationMinutes)
                    put("type", it.type.name)
                    put("activity", it.activity)
                }
            }
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class ExerciseDebugModule {
    @Binds
    @IntoMap
    @StringKey("HEALTH_EXERCISE")
    abstract fun write(impl: HealthExerciseAction): DebugAction

    @Binds
    @IntoMap
    @StringKey("suggestions")
    abstract fun dump(impl: SuggestionsDumpSection): DumpSection
}
