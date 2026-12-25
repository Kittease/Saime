package fr.saime.domain.usecase

import fr.saime.domain.engine.screentime.AppLimit
import fr.saime.domain.model.TrackedApp
import fr.saime.domain.repo.SettingsRepository

/** Choix des applications suivies. La journée en cours est recalculée aussitôt avec les nouvelles limites. */
class TrackedAppActions(
    private val settings: SettingsRepository,
    private val gesture: UserGesture,
) {
    /** Suit [app], ou change sa limite si elle est déjà suivie. La limite est ramenée dans [AppLimit.RANGE]. */
    suspend fun track(app: TrackedApp): ActionResult {
        val valid = app.copy(limitMinutes = app.limitMinutes.coerceIn(AppLimit.RANGE))
        return change { apps ->
            if (apps.any { it.packageName == app.packageName }) {
                apps.map { if (it.packageName == app.packageName) valid else it }
            } else {
                apps + valid
            }
        }
    }

    /** Sans aucune application suivie, le temps d'écran ne compte plus dans la journée. */
    suspend fun untrack(packageName: String): ActionResult =
        change { apps -> apps.filterNot { it.packageName == packageName } }

    private suspend fun change(transform: (List<TrackedApp>) -> List<TrackedApp>): ActionResult = gesture.perform {
        val before = settings.get().trackedApps
        settings.update { it.copy(trackedApps = transform(it.trackedApps)) }.trackedApps != before
    }
}
