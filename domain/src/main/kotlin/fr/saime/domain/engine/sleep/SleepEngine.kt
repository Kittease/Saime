package fr.saime.domain.engine.sleep

import fr.saime.domain.time.nightDateOf
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

data class TimeSpan(val start: Instant, val end: Instant) {
    val duration: Duration get() = Duration.between(start, end)
}

/** Une session de sommeil telle que la montre l'enregistre. [awake] : ses phases d'éveil, si elle les connaît. */
data class SleepSession(val span: TimeSpan, val awake: List<TimeSpan> = emptyList())

/** Une nuit entière, du coucher au réveil. [asleep] ne compte pas les éveils. */
data class Night(val start: Instant, val end: Instant, val asleep: Duration)

/** La nuit de chaque jour, à partir des sessions de sommeil (conception §2.2, « Sommeil et coucher »). */
object SleepEngine {
    /** Deux sessions séparées d'une heure au plus sont une même nuit, coupée par un réveil. */
    private val MAX_GAP: Duration = Duration.ofHours(1)

    /** Un sommeil commencé à partir de cette heure et plus court que [MORNING_NIGHT] est une sieste du matin. */
    private val MORNING: LocalTime = LocalTime.of(6, 0)
    private val MORNING_NIGHT: Duration = Duration.ofHours(3)

    /**
     * La nuit principale de chaque jour, celle où l'on a le plus dormi. Un jour sans nuit est absent du résultat.
     * L'ordre des sessions est libre, et deux sessions qui se recouvrent ne comptent qu'une fois.
     */
    fun nights(sessions: List<SleepSession>, zone: ZoneId): Map<LocalDate, Night> =
        sessions.groupedByNight()
            .filterNot { it.isMorningNap(zone) }
            .mapNotNull { night -> nightDateOf(night.start, night.end, zone)?.let { it to night } }
            .groupBy({ it.first }, { it.second })
            .mapValues { (_, nights) -> nights.maxBy { it.asleep } }

    private fun List<SleepSession>.groupedByNight(): List<Night> {
        val awake = flatMap { it.awake }
        return map { it.span }.joined(MAX_GAP).map { night ->
            val slept = map { it.span }.within(night).total()
            Night(night.start, night.end, slept - awake.within(night).total())
        }
    }

    private fun Night.isMorningNap(zone: ZoneId): Boolean =
        start.atZone(zone).toLocalTime() in MORNING..<LocalTime.NOON && asleep < MORNING_NIGHT

    /** Réunit les périodes qui se recouvrent, ou que [gap] au plus sépare. */
    private fun List<TimeSpan>.joined(gap: Duration = Duration.ZERO): List<TimeSpan> =
        sortedBy { it.start }.fold(emptyList()) { joined, next ->
            val last = joined.lastOrNull()
            if (last == null || next.start > last.end + gap) {
                joined + next
            } else {
                joined.dropLast(1) + TimeSpan(last.start, maxOf(last.end, next.end))
            }
        }

    private fun List<TimeSpan>.within(limits: TimeSpan): List<TimeSpan> =
        map { TimeSpan(maxOf(it.start, limits.start), minOf(it.end, limits.end)) }.filter { it.start < it.end }

    private fun List<TimeSpan>.total(): Duration =
        joined().fold(Duration.ZERO) { total, span -> total + span.duration }
}
