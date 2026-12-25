package fr.saime.domain.usecase

import fr.saime.domain.repo.PlayerRepository
import fr.saime.domain.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/**
 * Ce que tous les gestes de l'utilisateur ont en commun, qu'ils viennent d'un écran, d'un widget ou d'un bouton de
 * notification : ils comptent comme une interaction, respectent les jours en lecture seule et finissent par
 * [RefreshDay].
 *
 * Un geste commencé va au bout même si son appelant est annulé (écran quitté juste après l'appui).
 */
class UserGesture(
    private val clock: Clock,
    private val playerRepository: PlayerRepository,
    private val refreshDay: RefreshDay,
) {
    /**
     * Note une interaction, sans rien recalculer (conception §6.4). À appeler à l'ouverture de l'application ou d'une
     * notification ; les actions le font déjà.
     */
    suspend fun noteInteraction() {
        val now = clock.now()
        playerRepository.update { it.copy(lastOpenedAt = now) }
    }

    /** @param change enregistre le geste et renvoie vrai si quelque chose a changé. */
    internal suspend fun perform(change: suspend () -> Boolean): ActionResult = withContext(NonCancellable) {
        noteInteraction()
        if (change()) ActionResult.Applied(refreshDay()) else ActionResult.Unchanged(refreshDay())
    }

    /** Comme [perform], pour une saisie qui compte pour [date] : seuls hier et aujourd'hui sont modifiables. */
    internal suspend fun performOn(date: LocalDate, change: suspend () -> Boolean): ActionResult {
        val today = clock.today()
        return when {
            date > today -> ActionResult.Refused(Refusal.DAY_IN_FUTURE)
            date < today.minusDays(1) -> ActionResult.Refused(Refusal.DAY_LOCKED)
            else -> perform(change)
        }
    }
}
