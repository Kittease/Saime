package fr.saime.app.data.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import fr.saime.domain.model.Entry
import fr.saime.domain.model.EntrySource
import fr.saime.domain.model.GoalId
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

/** SQLite tient deux clés nulles pour différentes : l'index unique laisse s'accumuler les entrées sans clé. */
@Entity(
    tableName = "entries",
    indices = [Index("goal", "date", "source", "key", unique = true), Index("date")],
)
data class EntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val goal: GoalId,
    val date: LocalDate,
    val at: Instant,
    val value: Double,
    val source: EntrySource,
    val key: String?,
    val meta: Map<String, String>,
)

fun Entry.toEntity() = EntryEntity(id, goal, date, at, value, source, key, meta)

fun EntryEntity.toModel() = Entry(id, goal, date, at, value, source, key, meta)

@Dao
interface EntryDao {
    @Query("SELECT * FROM entries WHERE date BETWEEN :from AND :to ORDER BY at, id")
    fun observeRange(from: LocalDate, to: LocalDate): Flow<List<EntryEntity>>

    @Query("SELECT * FROM entries WHERE date BETWEEN :from AND :to ORDER BY at, id")
    suspend fun getRange(from: LocalDate, to: LocalDate): List<EntryEntity>

    @Query("SELECT * FROM entries WHERE id = :id")
    suspend fun get(id: Long): EntryEntity?

    @Query("SELECT id FROM entries WHERE goal = :goal AND date = :date AND source = :source AND `key` = :key")
    suspend fun findId(goal: GoalId, date: LocalDate, source: EntrySource, key: String): Long?

    @Query(
        "SELECT * FROM entries WHERE goal = :goal AND date = :date AND source = :source " +
            "ORDER BY at DESC, id DESC LIMIT 1",
    )
    suspend fun findLatest(goal: GoalId, date: LocalDate, source: EntrySource): EntryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: EntryEntity): Long

    @Query("DELETE FROM entries WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM entries WHERE goal = :goal AND date = :date AND source = :source AND `key` = :key")
    suspend fun deleteByKey(goal: GoalId, date: LocalDate, source: EntrySource, key: String)

    /** La ligne remplacée par clé garde son identifiant. */
    @Transaction
    suspend fun put(entry: EntryEntity): Long {
        val sameKeyId = entry.key?.let { findId(entry.goal, entry.date, entry.source, it) }
        if (sameKeyId == null || sameKeyId == entry.id) return insert(entry)
        delete(entry.id)
        return insert(entry.copy(id = sameKeyId))
    }

    @Transaction
    suspend fun putAll(entries: List<EntryEntity>) = entries.forEach { put(it) }

    @Transaction
    suspend fun deleteLatest(goal: GoalId, date: LocalDate, source: EntrySource): EntryEntity? =
        findLatest(goal, date, source)?.also { delete(it.id) }
}
