package fr.saime.app.data.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import fr.saime.domain.model.SportStepType
import fr.saime.domain.model.Suggestion
import fr.saime.domain.model.SuggestionStatus
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "suggestions")
data class SuggestionEntity(
    @PrimaryKey val id: String,
    val date: LocalDate,
    val startedAt: Instant,
    val durationMinutes: Int,
    val type: SportStepType,
    val activity: String?,
    val status: SuggestionStatus,
)

fun Suggestion.toEntity() = SuggestionEntity(id, date, startedAt, durationMinutes, type, activity, status)

fun SuggestionEntity.toModel() = Suggestion(id, date, startedAt, durationMinutes, type, activity, status)

@Dao
interface SuggestionDao {
    @Query("SELECT * FROM suggestions WHERE status = 'PENDING' AND date >= :since ORDER BY startedAt, id")
    fun observePending(since: LocalDate): Flow<List<SuggestionEntity>>

    @Query("SELECT * FROM suggestions WHERE id = :id")
    suspend fun get(id: String): SuggestionEntity?

    /** Renvoie -1 si l'identifiant était déjà connu. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfNew(suggestion: SuggestionEntity): Long

    /** Renvoie le nombre de lignes modifiées. */
    @Query("UPDATE suggestions SET status = :status WHERE id = :id AND status = 'PENDING'")
    suspend fun resolve(id: String, status: SuggestionStatus): Int
}
