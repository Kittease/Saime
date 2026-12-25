package fr.saime.domain.repo

import fr.saime.domain.model.NotificationLogEntry
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet

class InMemoryNotificationLogRepository : NotificationLogRepository {
    /** Les lignes ne sont jamais supprimées : l'identifiant est le rang d'ajout. */
    private val log = MutableStateFlow(emptyList<NotificationLogEntry>())

    override fun observeSince(since: Instant): Flow<List<NotificationLogEntry>> =
        log.map { it.since(since) }.distinctUntilChanged()

    override suspend fun getSince(since: Instant): List<NotificationLogEntry> = log.value.since(since)

    override suspend fun add(entry: NotificationLogEntry): Long =
        log.updateAndGet { it + entry.copy(id = it.size + 1L) }.last().id

    override suspend fun markOpened(id: Long, at: Instant) = edit(id) { it.copy(openedAt = it.openedAt ?: at) }

    override suspend fun markActed(id: Long, at: Instant) = edit(id) { it.copy(actedAt = it.actedAt ?: at) }

    private fun edit(id: Long, change: (NotificationLogEntry) -> NotificationLogEntry) =
        log.update { rows -> rows.map { if (it.id == id) change(it) else it } }

    private fun List<NotificationLogEntry>.since(since: Instant) =
        filter { it.sentAt >= since }.sortedBy { it.sentAt }
}
