package fr.saime.app.data.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import fr.saime.domain.model.NotificationKind
import fr.saime.domain.model.NotificationLogEntry
import java.time.Instant
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "notification_log")
data class NotificationLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val kind: NotificationKind,
    val variant: String,
    val sentAt: Instant,
    val openedAt: Instant?,
    val actedAt: Instant?,
)

fun NotificationLogEntry.toEntity() = NotificationLogEntity(id, kind, variant, sentAt, openedAt, actedAt)

fun NotificationLogEntity.toModel() = NotificationLogEntry(id, kind, variant, sentAt, openedAt, actedAt)

@Dao
interface NotificationLogDao {
    @Query("SELECT * FROM notification_log WHERE sentAt >= :since ORDER BY sentAt, id")
    fun observeSince(since: Instant): Flow<List<NotificationLogEntity>>

    @Query("SELECT * FROM notification_log WHERE sentAt >= :since ORDER BY sentAt, id")
    suspend fun getSince(since: Instant): List<NotificationLogEntity>

    @Insert
    suspend fun insert(entry: NotificationLogEntity): Long

    @Query("UPDATE notification_log SET openedAt = :at WHERE id = :id AND openedAt IS NULL")
    suspend fun markOpened(id: Long, at: Instant)

    @Query("UPDATE notification_log SET actedAt = :at WHERE id = :id AND actedAt IS NULL")
    suspend fun markActed(id: Long, at: Instant)
}
