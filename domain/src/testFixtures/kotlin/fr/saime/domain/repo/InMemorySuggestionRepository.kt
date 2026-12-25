package fr.saime.domain.repo

import fr.saime.domain.model.Suggestion
import fr.saime.domain.model.SuggestionStatus
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.map

class InMemorySuggestionRepository : SuggestionRepository {
    private val suggestions = MutableStateFlow(emptyMap<String, Suggestion>())

    override fun observePending(since: LocalDate): Flow<List<Suggestion>> = suggestions.map { all ->
        all.values.filter { it.isPending() && it.date >= since }.sortedBy { it.startedAt }
    }.distinctUntilChanged()

    override suspend fun get(id: String): Suggestion? = suggestions.value[id]

    override suspend fun addIfNew(suggestion: Suggestion): Boolean =
        suggestion.id !in suggestions.getAndUpdate { mapOf(suggestion.id to suggestion) + it }

    override suspend fun resolve(id: String, status: SuggestionStatus): Boolean {
        val before = suggestions.getAndUpdate { all ->
            val pending = all[id]?.takeIf { it.isPending() }
            if (pending == null) all else all + (id to pending.copy(status = status))
        }
        return before[id]?.isPending() == true
    }

    private fun Suggestion.isPending() = status == SuggestionStatus.PENDING
}
