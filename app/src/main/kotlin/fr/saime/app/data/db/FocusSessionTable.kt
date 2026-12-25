package fr.saime.app.data.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import fr.saime.domain.model.FocusOutcome
import fr.saime.domain.model.FocusSession
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

/** Journal des focus, depuis la version 2 du schéma. */
@Entity(tableName = "focus_sessions")
data class FocusSessionEntity(
    @PrimaryKey val startedAt: Instant,
    val date: LocalDate,
    val plannedSeconds: Int,
    val doneSeconds: Int,
    val outcome: FocusOutcome,
)

fun FocusSession.toEntity() = FocusSessionEntity(startedAt, date, plannedSeconds, doneSeconds, outcome)

fun FocusSessionEntity.toModel() = FocusSession(date, startedAt, plannedSeconds, doneSeconds, outcome)

@Dao
interface FocusSessionDao {
    @Query("SELECT * FROM focus_sessions WHERE date BETWEEN :from AND :to ORDER BY startedAt")
    fun observeRange(from: LocalDate, to: LocalDate): Flow<List<FocusSessionEntity>>

    @Query("SELECT * FROM focus_sessions WHERE date BETWEEN :from AND :to ORDER BY startedAt")
    suspend fun getRange(from: LocalDate, to: LocalDate): List<FocusSessionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putAll(sessions: List<FocusSessionEntity>)
}
