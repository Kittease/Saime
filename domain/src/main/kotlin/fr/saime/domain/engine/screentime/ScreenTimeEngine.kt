package fr.saime.domain.engine.screentime

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Une application restée à l'écran sans interruption. */
data class AppSession(val packageName: String, val start: Instant, val end: Instant)

/** Temps d'écran par application, à partir des événements d'usage du téléphone (conception §2.2). */
object ScreenTimeEngine {

    /**
     * Minutes au premier plan de chaque application de [packages], pour chaque jour de [days] : 0 si elle n'a pas été
     * ouverte.
     *
     * Un jour passé dont les événements ont pu être effacés est absent du résultat : Android ne les garde que quelques
     * jours, et 0 minute serait alors une invention. [events] doit donc commencer nettement avant le premier jour, ce
     * qui prouve qu'il est entier et permet de retrouver une session commencée la veille.
     */
    fun dailyMinutes(
        events: List<UsageEvent>,
        packages: Set<String>,
        days: List<LocalDate>,
        now: Instant,
        zone: ZoneId,
    ): Map<LocalDate, Map<String, Double>> {
        val oldest = events.minOfOrNull { it.at }
        val sessions = sessions(events, now).filter { it.packageName in packages }
        return days
            .filter { day -> day.end(zone) > now || (oldest != null && oldest <= day.start(zone)) }
            .associateWith { day ->
                packages.associateWith { name ->
                    sessions.filter { it.packageName == name }
                        .sumOf { it.within(day.start(zone), day.end(zone)).toMillis() } / MILLIS_PER_MINUTE
                }
            }
    }

    /** Les sessions, dans l'ordre où elles finissent. Celles qui sont en cours s'arrêtent à [now]. */
    fun sessions(events: List<UsageEvent>, now: Instant): List<AppSession> = buildList {
        var state = ForegroundState()
        val startedAt = mutableMapOf<String, Instant>()
        for (event in events.sortedBy { it.at }) {
            state = state.after(event)
            val visible = state.packages
            for (name in startedAt.keys - visible) add(AppSession(name, startedAt.remove(name)!!, event.at))
            for (name in visible - startedAt.keys) startedAt[name] = event.at
        }
        startedAt.forEach { (name, start) -> add(AppSession(name, start, maxOf(start, now))) }
    }

    private fun AppSession.within(from: Instant, to: Instant): Duration =
        Duration.between(maxOf(start, from), minOf(end, to)).coerceAtLeast(Duration.ZERO)

    private fun LocalDate.start(zone: ZoneId): Instant = atStartOfDay(zone).toInstant()

    private fun LocalDate.end(zone: ZoneId): Instant = plusDays(1).start(zone)

    private const val MILLIS_PER_MINUTE = 60_000.0
}
