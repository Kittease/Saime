package fr.saime.domain.engine.sleep

import fr.saime.domain.engine.day.measured
import fr.saime.domain.engine.day.preferred
import fr.saime.domain.model.Entry
import fr.saime.domain.model.EntryMeta
import fr.saime.domain.model.EntrySource
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalProgress
import fr.saime.domain.time.minutesToBedtime
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

enum class NightOrigin { WATCH, MANUAL }

/** La nuit d'une journée telle qu'elle compte : la saisie si elle existe, sinon la mesure de la montre. */
data class NightDay(
    val bedtime: LocalTime?,
    val wake: LocalTime?,
    /** Temps endormi : il peut être plus court que l'écart entre [bedtime] et [wake] si la montre a vu des éveils. */
    val sleepMinutes: Int?,
    /** `null` tant qu'aucune donnée n'est arrivée. */
    val origin: NightOrigin?,
    /** La montre a envoyé une nuit : c'est elle qui revient si la saisie est effacée. */
    val fromWatch: Boolean,
) {
    companion object {
        /** @param entries entrées de la journée, tous objectifs confondus. */
        fun of(entries: List<Entry>, zone: ZoneId): NightDay {
            val night = entries.filter { it.goal == GoalId.SLEEP_DURATION || it.goal == GoalId.BEDTIME }
            val sleep = night.filter { it.goal == GoalId.SLEEP_DURATION }.preferred()
            val bed = night.filter { it.goal == GoalId.BEDTIME }.preferred()
            val bedtime = bed?.let { minutesToBedtime(it.value.roundToInt()) }
            val minutes = sleep?.value?.roundToInt()
            val shown = listOfNotNull(sleep, bed)
            return NightDay(
                bedtime = bedtime,
                wake = sleep?.meta?.get(EntryMeta.END)?.let { end ->
                    Instant.parse(end).atZone(zone).toLocalTime().truncatedTo(ChronoUnit.MINUTES)
                } ?: minutes?.let { bedtime?.plusMinutes(it.toLong()) },
                sleepMinutes = minutes,
                origin = when {
                    shown.isEmpty() -> null
                    shown.any { it.source == EntrySource.MANUAL } -> NightOrigin.MANUAL
                    else -> NightOrigin.WATCH
                },
                fromWatch = night.any { it.source != EntrySource.MANUAL },
            )
        }
    }
}

/**
 * Le jour du réveil de la nuit que cet objectif compte pour la journée du [day] : la durée est celle de la nuit qui la
 * précède, le coucher celui de la nuit qui la suit (conception §2.2). Une nuit est enregistrée, saisie et corrigée à ce jour.
 */
fun GoalId.wakeDateFor(day: LocalDate): LocalDate = if (this == GoalId.BEDTIME) day.plusDays(1) else day

/** Écart à la cible en minutes, positif au-delà ; `null` sans mesure. Pour un coucher, positif veut dire en retard. */
val GoalProgress.minutesFromTarget: Int?
    get() = if (measured) (value - target).roundToInt() else null
