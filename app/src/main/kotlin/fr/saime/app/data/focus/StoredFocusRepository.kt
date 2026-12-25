package fr.saime.app.data.focus

import androidx.datastore.core.DataStore
import fr.saime.app.data.db.FocusSessionDao
import fr.saime.app.data.db.FocusSessionEntity
import fr.saime.app.data.db.toEntity
import fr.saime.app.data.db.toModel
import fr.saime.domain.engine.focus.FocusChange
import fr.saime.domain.model.FocusSession
import fr.saime.domain.model.FocusTimer
import fr.saime.domain.repo.FocusRepository
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Le minuteur dans un fichier DataStore, le journal dans Room. */
class StoredFocusRepository @Inject constructor(
    private val store: DataStore<FocusTimer?>,
    private val dao: FocusSessionDao,
) : FocusRepository {
    override val timer: Flow<FocusTimer> = store.data.map { it ?: FocusTimer.Idle }.distinctUntilChanged()

    /**
     * Le journal s'écrit d'abord, pendant que le DataStore fait attendre les autres appels. Si le processus meurt avant
     * que le minuteur soit enregistré, l'appel suivant termine les mêmes focus, qui se remplacent par eux-mêmes.
     */
    override suspend fun update(transform: (FocusTimer) -> FocusChange): FocusChange {
        lateinit var change: FocusChange
        store.updateData { stored ->
            change = transform(stored ?: FocusTimer.Idle)
            addSessions(change.sessions)
            change.timer
        }
        return change
    }

    override fun observeDay(date: LocalDate): Flow<List<FocusSession>> =
        dao.observeRange(date, date)
            .distinctUntilChanged()
            .map { rows -> rows.map(FocusSessionEntity::toModel) }

    override suspend fun getSessions(range: ClosedRange<LocalDate>): List<FocusSession> =
        dao.getRange(range.start, range.endInclusive).map(FocusSessionEntity::toModel)

    override suspend fun addSessions(sessions: List<FocusSession>) {
        if (sessions.isNotEmpty()) dao.putAll(sessions.map(FocusSession::toEntity))
    }
}
