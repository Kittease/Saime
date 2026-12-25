package fr.saime.domain.engine.day

import fr.saime.domain.model.Entry
import fr.saime.domain.model.EntrySource
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.Settings
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.ceil

/** L'eau bue dans une journée, comptée en verres de la taille réglée (conception §2.2). */
data class WaterDay(
    /** Taille du prochain verre ajouté. */
    val glassSizeMl: Int,
    val totalMl: Double,
    /**
     * Remplissage de chaque verre, de 0 à 1 : assez de verres pour atteindre la cible, et davantage si on a bu plus.
     * C'est le volume qui les remplit : 75 cL font un verre et demi de 50 cL.
     */
    val glasses: List<Float>,
    /** Verres encore à boire pour atteindre la cible. */
    val remaining: Int,
    /** Du plus récent au plus ancien : le premier est celui qu'on annule. */
    val drinks: List<Drink>,
    val canUndo: Boolean,
) {
    val reached: Boolean get() = remaining == 0
    val fullGlasses: Int get() = glasses.count { it >= 1f }

    companion object {
        /**
         * @param entries entrées de la journée [date], tous objectifs confondus, dans l'ordre du dépôt.
         * @param targetMl cible de cette journée, qui peut différer de celle des réglages si elle est clôturée.
         */
        fun of(date: LocalDate, entries: List<Entry>, targetMl: Double, glassSizeMl: Int, zone: ZoneId): WaterDay {
            val water = entries.filter { it.goal == GoalId.WATER }
            val total = water.sumOf { it.value }
            val size = glassSizeMl.coerceAtLeast(1)
            val shown = maxOf(glassesFor(targetMl, size), glassesFor(total, size), 1)
            return WaterDay(
                glassSizeMl = size,
                totalMl = total,
                glasses = List(shown) { index -> (total / size - index).coerceIn(0.0, 1.0).toFloat() },
                remaining = glassesFor(targetMl - total, size),
                drinks = water.asReversed().map { entry ->
                    val at = entry.at.atZone(zone).toLocalDateTime()
                    Drink(entry.id, at, entry.value, addedLater = at.toLocalDate() > date)
                },
                canUndo = water.any { it.source == EntrySource.MANUAL },
            )
        }

        private fun glassesFor(ml: Double, glassSizeMl: Int): Int = ceil(ml / glassSizeMl).toInt().coerceAtLeast(0)
    }
}

/** La taille du verre quand elle n'est pas celle par défaut : « +1 verre » ne suffit plus à la dire. */
val Settings.customGlassMl: Int? get() = glassSizeMl.takeIf { it != DEFAULT_GLASS_ML }

private val DEFAULT_GLASS_ML = Settings().glassSizeMl

data class Drink(
    val id: Long,
    /** Moment de la saisie. */
    val at: LocalDateTime,
    val ml: Double,
    /** Ajouté le lendemain : [at] n'est pas l'heure où le verre a été bu. */
    val addedLater: Boolean,
)
