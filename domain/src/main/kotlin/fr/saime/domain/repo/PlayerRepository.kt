package fr.saime.domain.repo

import fr.saime.domain.model.Celebration
import fr.saime.domain.model.PlayerState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

interface PlayerRepository {
    /** Émet la valeur courante, puis chaque changement. */
    val state: Flow<PlayerState>

    suspend fun get(): PlayerState = state.first()

    /**
     * Mise à jour atomique ; renvoie le nouvel état. [transform] peut être rejouée : pas d'effet de bord.
     *
     * Les changements de [PlayerState.pendingCelebrations] sont ignorés : la file ne se modifie que par
     * [enqueueCelebrations] et [markCelebrationSeen], qui garantissent qu'une célébration ne revient pas.
     */
    suspend fun update(transform: (PlayerState) -> PlayerState): PlayerState

    /** Met en file les célébrations dont la clé n'a jamais été vue ni mise en file, et renvoie celles-là. */
    suspend fun enqueueCelebrations(celebrations: List<Celebration>): List<Celebration>

    /** Retire la célébration de la file ; sa clé reste connue. */
    suspend fun markCelebrationSeen(key: String)
}
