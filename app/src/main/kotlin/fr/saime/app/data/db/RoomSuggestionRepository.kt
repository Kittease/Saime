package fr.saime.app.data.db

import fr.saime.domain.model.Suggestion
import fr.saime.domain.model.SuggestionStatus
import fr.saime.domain.repo.SuggestionRepository
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

class RoomSuggestionRepository @Inject constructor(private val dao: SuggestionDao) : SuggestionRepository {
    override fun observePending(since: LocalDate): Flow<List<Suggestion>> =
        dao.observePending(since)
            .distinctUntilChanged()
            .map { rows -> rows.map(SuggestionEntity::toModel) }

    override suspend fun get(id: String): Suggestion? = dao.get(id)?.toModel()

    override suspend fun addIfNew(suggestion: Suggestion): Boolean = dao.insertIfNew(suggestion.toEntity()) != -1L

    override suspend fun resolve(id: String, status: SuggestionStatus): Boolean = dao.resolve(id, status) > 0
}
