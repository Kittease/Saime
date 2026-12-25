package fr.saime.domain.engine.day

import fr.saime.domain.model.Entry
import fr.saime.domain.model.EntryMeta
import fr.saime.domain.model.GoalId
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.ceil
import kotlin.math.roundToInt

/** Les pas d'aujourd'hui, ce qu'il reste à marcher et l'âge de la mesure (conception §2.2). */
data class StepsDay(
    /** `null` tant que rien n'est arrivé aujourd'hui : ce n'est pas un zéro. */
    val steps: Int?,
    val target: Int,
    /** Jusqu'à quand les pas sont connus. Peut dater d'hier ; `null` si rien n'est arrivé depuis hier. */
    val lastDataAt: LocalDateTime?,
    /** La montre n'a rien transmis depuis plus de [FRESH_FOR]. */
    val stale: Boolean,
) {
    val remaining: Int get() = (target - (steps ?: 0)).coerceAtLeast(0)
    val reached: Boolean get() = steps != null && remaining == 0

    /** Marche qu'il reste à faire, arrondie aux 5 minutes supérieures : une estimation, pas une mesure. */
    val walkMinutes: Int
        get() = ceil(remaining / STEPS_PER_MINUTE / ROUNDING_MINUTES).toInt() * ROUNDING_MINUTES

    companion object {
        /** Mi Fitness n'envoie souvent rien tant qu'on ne l'ouvre pas : au-delà, le total est sans doute en retard. */
        val FRESH_FOR: Duration = Duration.ofHours(2)

        /** Cadence d'une marche normale. */
        private const val STEPS_PER_MINUTE = 110.0
        private const val ROUNDING_MINUTES = 5

        /** @param entries entrées d'hier et de [today], tous objectifs confondus. */
        fun of(today: LocalDate, entries: List<Entry>, target: Int, now: Instant, zone: ZoneId): StepsDay {
            val byDate = entries.filter { it.goal == GoalId.STEPS }.groupBy { it.date }
            val current = byDate[today].orEmpty().preferred()
            // Juste après minuit, la mesure d'hier soir dit encore si la montre transmet.
            val last = current ?: byDate[today.minusDays(1)].orEmpty().preferred()
            val lastDataAt = last?.meta?.get(EntryMeta.LAST_DATA_AT)?.let(Instant::parse)
            return StepsDay(
                steps = current?.value?.roundToInt(),
                target = target,
                lastDataAt = lastDataAt?.atZone(zone)?.toLocalDateTime(),
                stale = lastDataAt == null || Duration.between(lastDataAt, now) > FRESH_FOR,
            )
        }
    }
}
