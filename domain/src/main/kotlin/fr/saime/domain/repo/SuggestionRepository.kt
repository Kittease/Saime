package fr.saime.domain.repo

import fr.saime.domain.model.Suggestion
import fr.saime.domain.model.SuggestionStatus
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

interface SuggestionRepository {
    /** Suggestions en attente pour [since] et les jours suivants, de la plus ancienne à la plus récente. */
    fun observePending(since: LocalDate): Flow<List<Suggestion>>

    suspend fun get(id: String): Suggestion?

    /** Ajoute la suggestion si son identifiant est inconnu, quel que soit son état ; renvoie vrai si ajoutée. */
    suspend fun addIfNew(suggestion: Suggestion): Boolean

    /** Accepte ou écarte. Renvoie faux, sans rien changer, si elle est inconnue ou n'est plus en attente. */
    suspend fun resolve(id: String, status: SuggestionStatus): Boolean
}
