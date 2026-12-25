package fr.saime.app.data.health

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.request.ReadRecordsRequest
import dagger.hilt.android.qualifiers.ApplicationContext
import fr.saime.domain.engine.sport.SuggestionEngine
import fr.saime.domain.engine.sport.WatchSession
import fr.saime.domain.repo.SuggestionRepository
import fr.saime.domain.source.AutoSource
import fr.saime.domain.source.SourceResult
import fr.saime.domain.time.Clock
import java.time.LocalDate
import javax.inject.Inject

/**
 * Les séances enregistrées par la montre, proposées et jamais validées d'office : cette source n'écrit aucune entrée,
 * seulement des suggestions. Une séance déjà proposée ne l'est pas deux fois, même acceptée ou écartée : Mi Fitness
 * lui garde le même identifiant quand il la renvoie.
 */
class ExerciseSource @Inject constructor(
    @ApplicationContext private val context: Context,
    private val health: HealthConnect,
    private val suggestions: SuggestionRepository,
    private val clock: Clock,
) : AutoSource {
    override val id: String = ID

    override suspend fun isAvailable(): Boolean = health.canRead(HealthReadPermission.EXERCISE)

    /** [SourceResult.Success.written] compte les séances à proposer trouvées, déjà connues comprises. */
    override suspend fun refresh(days: List<LocalDate>): SourceResult {
        val openDays = SuggestionEngine.openDays(days, clock.today())
        if (openDays.isEmpty()) return SourceResult.Success(written = 0)
        return health.read { client ->
            val found = SuggestionEngine.suggest(client.sessions(openDays), openDays)
            found.forEach { suggestions.addIfNew(it) }
            found.size
        }
    }

    private suspend fun HealthConnectClient.sessions(days: List<LocalDate>): List<WatchSession> =
        readRecords(
            ReadRecordsRequest(
                recordType = ExerciseSessionRecord::class,
                timeRangeFilter = wholeDays(days.min(), days.max()),
                dataOriginFilter = health.watchOrigins,
            ),
        ).records.mapNotNull { record ->
            val kind = exerciseKind(record.exerciseType) ?: return@mapNotNull null
            WatchSession(
                id = record.metadata.id,
                start = record.startTime,
                end = record.endTime,
                zone = record.startZoneOffset ?: clock.zone(),
                type = kind.type,
                activity = kind.label?.let(context::getString),
            )
        }

    companion object {
        const val ID = "exercise"
    }
}
