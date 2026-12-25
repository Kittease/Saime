package fr.saime.app.data.usage

import fr.saime.domain.engine.screentime.ForegroundState
import fr.saime.domain.time.Clock
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Quelle application est à l'écran, là, maintenant. Fait pour être appelé toutes les secondes : le premier appel relit
 * une journée d'événements, les suivants seulement les derniers. Garder la même instance entre deux appels.
 */
class ForegroundAppProbe(
    private val access: UsageAccess,
    private val log: UsageEventLog,
    private val deviceClock: Clock,
) {
    private val mutex = Mutex()

    /** L'état à [settledUntil], qui ne changera plus. */
    private var settled = ForegroundState()
    private var settledUntil: Instant? = null

    /** Le nom du paquet ; `null` si l'écran est éteint ou verrouillé, ou si l'accès manque. */
    suspend fun foregroundPackage(): String? = mutex.withLock {
        if (!access.isGranted()) {
            settledUntil = null
            return null
        }
        val now = deviceClock.now()
        val oldest = now - LOOKBACK
        val from = settledUntil?.takeIf { it in oldest..now } ?: oldest.also { settled = ForegroundState() }
        // La borne de fin est exclue : sans cette milliseconde, un événement de l'instant même manquerait.
        val events = log.read(from, now.plusMillis(1), packages = null)?.sortedBy { it.at } ?: return null

        val horizon = maxOf(from, now - LATE_EVENTS)
        val (past, recent) = events.partition { it.at < horizon }
        settled = past.fold(settled, ForegroundState::after)
        settledUntil = horizon
        recent.fold(settled, ForegroundState::after).current
    }

    private companion object {
        /** Une application ouverte depuis plus longtemps sans aucun événement ne serait pas vue. */
        val LOOKBACK: Duration = Duration.ofDays(1)

        /** Un événement peut arriver dans le journal un peu après l'heure qu'il porte : la fin est toujours relue. */
        val LATE_EVENTS: Duration = Duration.ofSeconds(10)
    }
}
