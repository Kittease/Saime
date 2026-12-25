package fr.saime.app.ui.settings.goals

import fr.saime.domain.engine.settings.GoalsEdit
import fr.saime.domain.usecase.GoalSettingsActions
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Enregistre chaque changement dès l'appui, et recalcule la journée une seule fois quand les appuis s'arrêtent.
 * Il vit aussi longtemps que l'application : quitter l'écran juste après un appui ne perd pas le recalcul.
 *
 * À appeler depuis le fil principal.
 */
@Singleton
class GoalsEditor @Inject constructor(private val actions: GoalSettingsActions) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var refresh: Job? = null

    fun edit(edit: GoalsEdit) {
        scope.launch {
            if (!actions.edit(edit)) return@launch
            refresh?.cancel()
            refresh = scope.launch {
                delay(QUIET_MILLIS)
                actions.apply()
            }
        }
    }

    companion object {
        /** Assez pour enchaîner les appuis, trop peu pour voir l'ancienne valeur en revenant sur Aujourd'hui. */
        const val QUIET_MILLIS = 400L
    }
}
