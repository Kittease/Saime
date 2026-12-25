package fr.saime.app.data.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import java.time.LocalDate

enum class PlayerEventType { FREEZE, XP_BONUS, BADGE, CHEST }

/** Un élément d'une des listes de `PlayerState` ; [position] est son rang dans la liste. */
@Entity(tableName = "player_events", primaryKeys = ["type", "position"])
data class PlayerEventEntity(
    val type: PlayerEventType,
    val position: Int,
    /** Copie lisible en SQL de la date portée par [payload]. */
    val date: LocalDate,
    /** L'objet du domaine, en JSON. */
    val payload: String,
)

/** Une célébration mise en file. Elle reste après avoir été vue, pour que sa clé ne revienne jamais. */
@Entity(tableName = "celebrations", indices = [Index("key", unique = true)])
data class CelebrationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val key: String,
    val date: LocalDate,
    /** La célébration du domaine, en JSON. */
    val payload: String,
    val seen: Boolean = false,
)

@Dao
interface PlayerDao {
    @Query("SELECT * FROM player_events ORDER BY type, position")
    suspend fun getEvents(): List<PlayerEventEntity>

    @Insert
    suspend fun insertEvents(events: List<PlayerEventEntity>)

    @Query("DELETE FROM player_events WHERE type = :type")
    suspend fun deleteEvents(type: PlayerEventType)

    @Query("SELECT * FROM celebrations WHERE seen = 0 ORDER BY id")
    suspend fun getPendingCelebrations(): List<CelebrationEntity>

    /** Renvoie -1 si la clé était déjà connue. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCelebrationIfNew(celebration: CelebrationEntity): Long

    @Query("UPDATE celebrations SET seen = 1 WHERE `key` = :key")
    suspend fun markCelebrationSeen(key: String)
}
