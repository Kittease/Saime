@file:UseSerializers(InstantSerializer::class, LocalDateSerializer::class)

package fr.saime.domain.model

import java.time.Instant
import java.time.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers

enum class GoalId { STEPS, SCREEN_TIME, READING, SPORT, SLEEP_DURATION, BEDTIME, WATER }

enum class EntrySource { MANUAL, HEALTH_CONNECT, USAGE_STATS, DEBUG }

/** Une mesure. Tout ce que l'app sait d'une journée est une liste d'entrées. */
@Serializable
data class Entry(
    /** 0 tant que l'entrée n'est pas enregistrée. */
    val id: Long = 0,
    val goal: GoalId,
    /**
     * Jour pour lequel l'entrée compte. Exception : le coucher est rangé avec sa nuit, au jour du réveil, et compte pour la
     * veille (`entriesFor`).
     */
    val date: LocalDate,
    /** Moment de l'événement. */
    val at: Instant,
    /** Unité selon l'objectif : voir le tableau de `docs/architecture.md` §2. */
    val value: Double,
    val source: EntrySource,
    /** Clé de dédoublonnage ; `(goal, date, source, key)` est unique si non nulle. */
    val key: String? = null,
    val meta: Map<String, String> = emptyMap(),
)

/** Valeurs fixes de [Entry.key]. */
object EntryKeys {
    const val DAY = "day"
    const val NIGHT = "night"
}

/** Clés de [Entry.meta]. */
object EntryMeta {
    const val LAST_DATA_AT = "lastDataAt"
    const val LABEL = "label"
    const val BOOK = "book"
    const val TYPE = "type"
    const val START = "start"
    const val END = "end"
}
