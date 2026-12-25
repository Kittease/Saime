package fr.saime.domain.usecase

import fr.saime.domain.engine.notif.QuietHours
import fr.saime.domain.engine.notif.QuietStartCheck
import fr.saime.domain.model.NotificationIntensity
import fr.saime.domain.model.NotificationKind
import fr.saime.domain.model.Settings
import fr.saime.domain.repo.SettingsRepository
import java.time.LocalTime

/** Les types de rappel qui se coupent un par un ; l'adieu n'en est pas, il annonce que les rappels s'arrêtent. */
val CONFIGURABLE_KINDS: List<NotificationKind> = NotificationKind.entries - NotificationKind.FAREWELL

/** Doser les rappels. Chaque changement rafraîchit la journée : la prochaine alarme suit les nouveaux réglages. */
class NotificationSettingsActions(
    private val settings: SettingsRepository,
    private val gesture: UserGesture,
) {
    suspend fun setIntensity(intensity: NotificationIntensity): ActionResult = change {
        it.copy(notifications = it.notifications.copy(intensity = intensity))
    }

    suspend fun setKindEnabled(kind: NotificationKind, enabled: Boolean): ActionResult {
        require(kind in CONFIGURABLE_KINDS) { "$kind ne se désactive pas" }
        return change {
            val disabled = it.notifications.disabledKinds
            it.copy(notifications = it.notifications.copy(disabledKinds = if (enabled) disabled - kind else disabled + kind))
        }
    }

    /** Sans effet si l'heure est refusée par [QuietHours.check]. */
    suspend fun setQuietStart(start: LocalTime): ActionResult = change {
        if (QuietHours.check(start, it.wakeTime) == QuietStartCheck.VALID) {
            it.copy(notifications = it.notifications.copy(quietStart = start))
        } else {
            it
        }
    }

    private suspend fun change(transform: (Settings) -> Settings): ActionResult = gesture.perform {
        var changed = false
        settings.update { before -> transform(before).also { changed = it != before } }
        changed
    }
}
