package fr.saime.domain.engine.screentime

import fr.saime.domain.model.GoalId
import fr.saime.domain.model.Settings
import fr.saime.domain.model.TrackedApp
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * Les alertes d'une application suivie, dans l'ordre où elles arrivent. Le nom est enregistré : ne pas le réattribuer.
 */
enum class LimitAlert { TWO_THIRDS, LIMIT, REMINDER_1, REMINDER_2, REMINDER_3 }

/** Une application suivie, à l'écran en ce moment. */
data class LiveUsage(
    val app: TrackedApp,
    /** Temps passé dans la journée, session en cours comprise. */
    val used: Duration,
) {
    val limit: Duration get() = Duration.ofMinutes(app.limitMinutes.toLong())

    /** Négatif une fois la limite dépassée. */
    val remaining: Duration get() = limit - used

    /** La limite elle-même est encore permise, comme pour l'objectif du jour. */
    val exceeded: Boolean get() = used > limit
}

/** Règles de la veille en direct (conception §6.5). */
object LiveWatchEngine {
    private val REMINDER_EVERY: Duration = Duration.ofMinutes(5)

    /** Faux tant que l'accueil n'est pas terminé : l'utilisateur n'a encore rien choisi. */
    fun isOn(settings: Settings): Boolean = settings.onboardingDone && settings.notifications.liveWatch

    /** L'application à surveiller si [packageName] est à l'écran ; `null` si le temps d'écran ne compte pas ce jour-là. */
    fun watchedApp(packageName: String?, settings: Settings, date: LocalDate): TrackedApp? =
        settings.trackedApps.find { it.packageName == packageName }
            ?.takeIf { GoalId.SCREEN_TIME in settings.enabledGoals && settings.pause?.contains(date) != true }

    /**
     * L'alerte à envoyer maintenant, ou `null`. Les relances comptent les minutes passées dans l'application au-delà
     * de la limite : la fermer les suspend, la rouvrir ne les fait pas repartir de zéro.
     *
     * @param last la dernière alerte envoyée aujourd'hui pour cette application et cette limite. Plusieurs paliers
     * franchis d'un coup n'en font qu'une, la plus avancée.
     */
    fun alertDue(usage: LiveUsage, last: LimitAlert?): LimitAlert? =
        LimitAlert.entries.lastOrNull { usage.hasReached(it) }?.takeIf { last == null || it > last }

    private fun LiveUsage.hasReached(alert: LimitAlert): Boolean = when (alert) {
        LimitAlert.TWO_THIRDS -> used >= limit.multipliedBy(2).dividedBy(3)
        LimitAlert.LIMIT -> exceeded
        LimitAlert.REMINDER_1 -> used >= limit + REMINDER_EVERY
        LimitAlert.REMINDER_2 -> used >= limit + REMINDER_EVERY.multipliedBy(2)
        LimitAlert.REMINDER_3 -> used >= limit + REMINDER_EVERY.multipliedBy(3)
    }

    /**
     * Vrai si un déverrouillage à [now] est le premier depuis l'heure de lever, celui qui déclenche le brief du matin.
     *
     * @param last le dernier déverrouillage pour lequel cette fonction a répondu vrai.
     */
    fun isFirstUnlock(now: Instant, last: Instant?, wakeTime: LocalTime, zone: ZoneId): Boolean {
        val wake = now.atZone(zone).toLocalDate().atTime(wakeTime).atZone(zone).toInstant()
        // Dans le futur, il vient d'une horloge reculée depuis.
        return now >= wake && (last == null || last < wake || last > now)
    }
}
