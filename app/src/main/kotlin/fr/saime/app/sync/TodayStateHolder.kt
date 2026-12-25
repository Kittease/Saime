package fr.saime.app.sync

import fr.saime.domain.usecase.RefreshDay
import fr.saime.domain.usecase.RefreshResult
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * L'état du jour (journée, série, XP, niveau, badges, mascotte, célébrations en attente), source unique des écrans,
 * des widgets et des notifications.
 *
 * Il suit chaque rafraîchissement, quel que soit celui qui l'a demandé, et il est déjà à jour quand un `DayListener`
 * est prévenu.
 */
@Singleton
class TodayStateHolder @Inject constructor(refreshDay: RefreshDay) {
    /**
     * `null` tant que ce processus n'a pas rafraîchi la journée. L'application le fait en passant au premier plan ;
     * un widget ou une alarme, qui peut réveiller un processus neuf, appelle d'abord [RefreshDay].
     */
    val state: StateFlow<RefreshResult?> = refreshDay.latest

    private val _upToDate = MutableStateFlow(false)

    /**
     * Vrai une fois que [state] tient compte de l'ouverture en cours de l'application. Avant, il peut dater de la
     * nuit : de quoi annoncer une série perdue alors que la montre va la sauver.
     */
    val upToDate: StateFlow<Boolean> = _upToDate.asStateFlow()

    internal fun setUpToDate(value: Boolean) {
        _upToDate.value = value
    }
}
