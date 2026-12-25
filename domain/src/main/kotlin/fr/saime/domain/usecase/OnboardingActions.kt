package fr.saime.domain.usecase

import fr.saime.domain.engine.xp.XpEngine
import fr.saime.domain.model.OnboardingStep
import fr.saime.domain.model.XpBonus
import fr.saime.domain.model.XpBonusReason
import fr.saime.domain.repo.PlayerRepository
import fr.saime.domain.repo.SettingsRepository
import fr.saime.domain.time.Clock

/** L'accueil au premier lancement (conception §7). Les objectifs et le rythme se règlent par [GoalSettingsActions]. */
class OnboardingActions(
    private val clock: Clock,
    private val settings: SettingsRepository,
    private val player: PlayerRepository,
    private val gesture: UserGesture,
) {
    /** L'étape est enregistrée : l'accueil y reprend si l'application est fermée. */
    suspend fun goTo(step: OnboardingStep) {
        settings.update { it.copy(onboardingStep = step) }
    }

    /** Promet une série de [days] jours et passe à la suite ; `null` pour ne rien promettre. */
    suspend fun commit(days: Int?) {
        require(days == null || days in COMMITMENTS) { "engagement de $days jours, au choix : $COMMITMENTS" }
        settings.update {
            it.copy(streakCommitmentDays = days, onboardingStep = checkNotNull(OnboardingStep.COMMITMENT.next))
        }
    }

    /** La graine est plantée : le suivi commence aujourd'hui. Un second appel ne crédite rien de plus. */
    suspend fun finish(): ActionResult {
        val today = clock.today()
        return gesture.perform {
            player.update { state ->
                if (state.xpBonuses.any { it.reason == XpBonusReason.SEED_PLANTED }) return@update state
                val seed = XpBonus(today, XpEngine.SEED_PLANTED_XP, XpBonusReason.SEED_PLANTED)
                state.copy(xpBonuses = state.xpBonuses + seed)
            }
            // En dernier : c'est ce qui ferme l'accueil. Interrompu avant, il se termine au prochain appui.
            settings.update { it.copy(onboardingDone = true, startDate = it.startDate ?: today) }
            true
        }
    }

    companion object {
        /** Durées de série proposées, en jours. */
        val COMMITMENTS = listOf(7, 14, 30)
    }
}
