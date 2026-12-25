package fr.saime.domain.repo

import fr.saime.domain.engine.focus.FocusChange
import fr.saime.domain.model.FocusSession
import fr.saime.domain.model.FocusTimer
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

/** Le minuteur en cours et le journal des focus. */
interface FocusRepository {
    /** Le minuteur tel qu'il est enregistré : à lire avec `FocusEngine.status`, sa fin peut être passée. */
    val timer: Flow<FocusTimer>

    suspend fun getTimer(): FocusTimer = timer.first()

    /**
     * Change le minuteur et ajoute au journal les focus que [transform] termine ; renvoie ce qu'elle a donné.
     *
     * Les appels simultanés passent l'un après l'autre : une fin de segment n'est donc donnée qu'à un seul d'entre eux.
     * Si l'application est tuée en route, le journal n'est jamais en retard sur le minuteur. [transform] peut être
     * rejouée : pas d'effet de bord.
     */
    suspend fun update(transform: (FocusTimer) -> FocusChange): FocusChange

    /** Les focus commencés ce jour-là, abandonnés compris, dans l'ordre. */
    fun observeDay(date: LocalDate): Flow<List<FocusSession>>

    /** Bornes comprises, dans l'ordre. */
    suspend fun getSessions(range: ClosedRange<LocalDate>): List<FocusSession>

    /** Un focus de même départ est remplacé. */
    suspend fun addSessions(sessions: List<FocusSession>)
}
