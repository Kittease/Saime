package fr.saime.domain.time

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

private const val MINUTES_PER_DAY = 24 * 60
private const val NOON_MINUTES = 12 * 60

/**
 * Heure de coucher en minutes depuis midi la veille (23 h 10 → 670, 0 h 30 → 750) : les couchers d'avant
 * et d'après minuit se comparent ainsi directement. Les secondes sont ignorées.
 */
fun bedtimeToMinutes(bedtime: LocalTime): Int =
    (bedtime.toSecondOfDay() / 60 - NOON_MINUTES).mod(MINUTES_PER_DAY)

/** Inverse de [bedtimeToMinutes]. */
fun minutesToBedtime(minutes: Int): LocalTime =
    LocalTime.ofSecondOfDay((minutes + NOON_MINUTES).mod(MINUTES_PER_DAY) * 60L)

/**
 * Jour auquel compte une session de sommeil : celui du réveil, ou `null` si ce n'est pas une nuit.
 *
 * Une nuit du jour J commence entre midi la veille et midi le jour J. Une session commencée l'après-midi et
 * finie avant minuit est donc une sieste. Si une nuit est coupée en plusieurs sessions rapprochées, il faut
 * les fusionner avant d'appeler cette fonction : le premier morceau peut finir avant minuit.
 */
fun nightDateOf(start: Instant, end: Instant, zone: ZoneId): LocalDate? {
    val wakeDate = end.atZone(zone).toLocalDate()
    val asleepAt = start.atZone(zone).toLocalDateTime()
    val noon = wakeDate.atTime(LocalTime.NOON)
    return wakeDate.takeIf { asleepAt >= noon.minusDays(1) && asleepAt < noon }
}
