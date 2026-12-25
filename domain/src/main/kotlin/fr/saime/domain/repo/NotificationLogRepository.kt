package fr.saime.domain.repo

import fr.saime.domain.model.NotificationLogEntry
import java.time.Instant
import kotlinx.coroutines.flow.Flow

/** Journal des notifications, trié par date d'envoi. */
interface NotificationLogRepository {
    fun observeSince(since: Instant): Flow<List<NotificationLogEntry>>
    suspend fun getSince(since: Instant): List<NotificationLogEntry>

    /** Ajoute la ligne et renvoie son identifiant. */
    suspend fun add(entry: NotificationLogEntry): Long

    /** Note l'ouverture ; la première date est conservée. */
    suspend fun markOpened(id: Long, at: Instant)

    /** Note l'action de l'utilisateur ; la première date est conservée. */
    suspend fun markActed(id: Long, at: Instant)
}
