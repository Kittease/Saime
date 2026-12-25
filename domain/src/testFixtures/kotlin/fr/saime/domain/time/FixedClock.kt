package fr.saime.domain.time

import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/** Horloge de test : n'avance que quand on le lui demande. */
class FixedClock(
    private var instant: Instant,
    private var zone: ZoneId = PARIS,
) : Clock {
    constructor(localDateTime: LocalDateTime, zone: ZoneId = PARIS) :
        this(localDateTime.atZone(zone).toInstant(), zone)

    /** [localDateTime] au format ISO : `FixedClock("2026-12-25T21:00")`. */
    constructor(localDateTime: String, zone: ZoneId = PARIS) : this(LocalDateTime.parse(localDateTime), zone)

    override fun now(): Instant = instant
    override fun zone(): ZoneId = zone

    fun set(instant: Instant) {
        this.instant = instant
    }

    fun set(localDateTime: LocalDateTime) = set(localDateTime.atZone(zone).toInstant())

    fun set(localDateTime: String) = set(LocalDateTime.parse(localDateTime))

    fun advance(duration: Duration) = set(instant + duration)

    /** Change de fuseau sans changer l'instant. */
    fun moveTo(zone: ZoneId) {
        this.zone = zone
    }

    companion object {
        val PARIS: ZoneId = ZoneId.of("Europe/Paris")
    }
}
