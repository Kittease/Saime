package fr.saime.app.data.db

import androidx.room.TypeConverter
import fr.saime.domain.model.SaimeJson
import java.time.Instant
import java.time.LocalDate

private const val NANOS_PER_SECOND = 1_000_000_000L

/**
 * Colonnes des types que SQLite ne connaît pas. Les énumérations sont stockées par leur nom (Room le fait seul).
 *
 * Dates et instants sont des entiers : leur ordre en SQL est l'ordre chronologique, sans exception.
 */
class Converters {
    @TypeConverter
    fun fromLocalDate(date: LocalDate): Long = date.toEpochDay()

    @TypeConverter
    fun toLocalDate(epochDay: Long): LocalDate = LocalDate.ofEpochDay(epochDay)

    /** En nanosecondes, pour relire exactement l'instant écrit ; hors de 1677-2262, la borne la plus proche. */
    @TypeConverter
    fun fromInstant(instant: Instant): Long = try {
        Math.addExact(Math.multiplyExact(instant.epochSecond, NANOS_PER_SECOND), instant.nano.toLong())
    } catch (_: ArithmeticException) {
        if (instant < Instant.EPOCH) Long.MIN_VALUE else Long.MAX_VALUE
    }

    @TypeConverter
    fun toInstant(epochNanos: Long): Instant = Instant.ofEpochSecond(0, epochNanos)

    @TypeConverter
    fun fromMap(map: Map<String, String>): String = SaimeJson.encodeToString(map)

    @TypeConverter
    fun toMap(json: String): Map<String, String> = SaimeJson.decodeFromString(json)
}
