package fr.saime.app.data.db

import fr.saime.domain.model.NotificationLogEntry
import fr.saime.domain.repo.NotificationLogRepository
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

class RoomNotificationLogRepository @Inject constructor(
    private val dao: NotificationLogDao,
) : NotificationLogRepository {
    override fun observeSince(since: Instant): Flow<List<NotificationLogEntry>> =
        dao.observeSince(since)
            .distinctUntilChanged()
            .map { rows -> rows.map(NotificationLogEntity::toModel) }

    override suspend fun getSince(since: Instant): List<NotificationLogEntry> =
        dao.getSince(since).map(NotificationLogEntity::toModel)

    /** L'identifiant est toujours attribué par la base : le journal ne fait que s'allonger. */
    override suspend fun add(entry: NotificationLogEntry): Long = dao.insert(entry.toEntity().copy(id = 0))

    override suspend fun markOpened(id: Long, at: Instant) = dao.markOpened(id, at)

    override suspend fun markActed(id: Long, at: Instant) = dao.markActed(id, at)
}
