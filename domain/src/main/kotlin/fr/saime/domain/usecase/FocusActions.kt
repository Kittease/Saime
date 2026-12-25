package fr.saime.domain.usecase

import fr.saime.domain.engine.focus.FocusAction
import fr.saime.domain.engine.focus.FocusChange
import fr.saime.domain.engine.focus.FocusEngine
import fr.saime.domain.engine.focus.bounded
import fr.saime.domain.model.FocusSettings
import fr.saime.domain.repo.FocusRepository
import fr.saime.domain.repo.SettingsRepository
import fr.saime.domain.time.Clock
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/**
 * Le minuteur Pomodoro, pour un écran, une alarme ou un bouton de notification.
 *
 * Contrairement aux autres actions, rien ne rafraîchit la journée : le minuteur n'y compte pas (conception §10).
 */
class FocusActions(
    private val clock: Clock,
    private val settings: SettingsRepository,
    private val focus: FocusRepository,
    private val gesture: UserGesture,
) {
    /** Un geste de l'utilisateur ; il compte comme une interaction, et va au bout même si l'appelant est annulé. */
    suspend fun perform(action: FocusAction): FocusChange = withContext(NonCancellable) {
        gesture.noteInteraction()
        val rules = settings.get().focus
        focus.update { FocusEngine.apply(action, it, rules, clock.now(), clock.zone()) }
    }

    /**
     * Enregistre les fins de segment déjà passées. À appeler à chaque heure de fin et au retour dans l'application.
     * Chaque fin n'est rendue qu'une fois, dans [FocusChange.ended] : celui qui la reçoit est celui qui l'annonce.
     */
    suspend fun sync(): FocusChange = withContext(NonCancellable) {
        val rules = settings.get().focus
        focus.update { FocusEngine.settle(it, rules, clock.now(), clock.zone()) }
    }

    /**
     * Change les réglages du minuteur, ramenés entre leurs bornes. Le segment en cours garde sa durée, et ce qui est
     * déjà fini se règle avec les réglages d'avant : le résultat est celui de [sync].
     */
    suspend fun edit(transform: (FocusSettings) -> FocusSettings): FocusChange = withContext(NonCancellable) {
        gesture.noteInteraction()
        val change = sync()
        settings.update { it.copy(focus = transform(it.focus).bounded()) }
        change
    }
}
