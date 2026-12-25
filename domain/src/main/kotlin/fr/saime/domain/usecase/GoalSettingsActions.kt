package fr.saime.domain.usecase

import fr.saime.domain.engine.settings.GoalsEdit
import fr.saime.domain.repo.SettingsRepository
import fr.saime.domain.time.Clock

/**
 * Changer les objectifs, le rythme ou la pause. En deux temps, car ces réglages se changent par rafales d'appuis :
 * [edit] enregistre chacun, [apply] recalcule la journée une fois la rafale finie. Une cible seulement traversée ne
 * fait ainsi rien fêter.
 */
class GoalSettingsActions(
    private val clock: Clock,
    private val settings: SettingsRepository,
    private val refreshDay: RefreshDay,
    private val gesture: UserGesture,
) {
    /** @return faux si rien n'a changé, parce que la valeur est déjà la bonne ou qu'elle est refusée. */
    suspend fun edit(edit: GoalsEdit): Boolean {
        val today = clock.today()
        // Minuit vient de passer : hier se clôture d'abord, avec les réglages qu'il avait.
        if (refreshDay.latest.value?.today?.date != today) refreshDay()
        var changed = false
        settings.update { before -> edit.applyTo(before, today).also { changed = it != before } }
        return changed
    }

    /** La journée en cours, les widgets et les notifications suivent les nouveaux réglages. */
    suspend fun apply(): ActionResult = gesture.perform { true }
}
