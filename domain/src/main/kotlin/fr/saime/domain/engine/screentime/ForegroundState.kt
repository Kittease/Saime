package fr.saime.domain.engine.screentime

import java.time.Duration
import java.time.Instant

/** Ce que le téléphone a noté : une activité est apparue, a disparu, ou plus rien n'est visible. */
data class UsageEvent(
    val at: Instant,
    val type: UsageEventType,
    /** Vides pour [UsageEventType.SCREEN_LEFT], qui concerne tout le téléphone. */
    val packageName: String = "",
    /** Classe de l'activité : Android ne donne pas aux applications de quoi en distinguer deux exemplaires. */
    val activity: String = "",
)

enum class UsageEventType {
    RESUMED,
    PAUSED,
    STOPPED,

    /** Écran éteint, téléphone verrouillé ou arrêté. */
    SCREEN_LEFT,
}

/** Les activités à l'écran à un instant donné, déduites des événements reçus dans l'ordre par [after]. */
class ForegroundState private constructor(
    /** La plus récente en dernier. Plusieurs à la fois en écran partagé, ou le temps d'une transition. */
    private val resumed: List<Activity>,
    private val pausedAt: Map<Activity, Instant>,
) {
    constructor() : this(emptyList(), emptyMap())

    private data class Activity(val packageName: String, val name: String)

    val packages: Set<String> get() = resumed.mapTo(mutableSetOf()) { it.packageName }

    /** L'application au premier plan : la dernière apparue. `null` si l'écran est éteint ou verrouillé. */
    val current: String? get() = resumed.lastOrNull()?.packageName

    fun after(event: UsageEvent): ForegroundState {
        val activity = Activity(event.packageName, event.activity)
        return when (event.type) {
            UsageEventType.RESUMED -> ForegroundState(resumed - activity + activity, pausedAt)
            UsageEventType.PAUSED -> ForegroundState(resumed - activity, pausedAt + (activity to event.at))
            UsageEventType.STOPPED -> {
                // Un arrêt suit normalement sa pause. Si la même classe est réapparue entre les deux, il concerne
                // l'exemplaire précédent. Sans pause récente, l'application a été tuée à l'écran.
                val followsPause = pausedAt[activity]?.let { event.at <= it + STOP_DELAY } ?: false
                ForegroundState(if (followsPause) resumed else resumed - activity, pausedAt - activity)
            }
            // Au retour, Android annonce de nouveau l'activité visible, parfois avant l'allumage de l'écran :
            // il n'y a donc rien à attendre pour la compter.
            UsageEventType.SCREEN_LEFT -> ForegroundState(emptyList(), pausedAt)
        }
    }

    private companion object {
        /** Une à trois secondes d'ordinaire, 17 au plus sur une journée du téléphone. */
        val STOP_DELAY: Duration = Duration.ofSeconds(20)
    }
}
