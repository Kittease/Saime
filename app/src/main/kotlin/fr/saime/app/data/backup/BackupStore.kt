package fr.saime.app.data.backup

import androidx.room.withTransaction
import fr.saime.app.data.db.CelebrationEntity
import fr.saime.app.data.db.SaimeDatabase
import fr.saime.app.data.db.SuggestionEntity
import fr.saime.app.data.db.decodeOrNull
import fr.saime.app.data.db.toModel
import fr.saime.domain.backup.AppData
import fr.saime.domain.model.Celebration
import fr.saime.domain.repo.DayRepository
import fr.saime.domain.repo.EntryRepository
import fr.saime.domain.repo.FocusRepository
import fr.saime.domain.repo.NotificationLogRepository
import fr.saime.domain.repo.PlayerRepository
import fr.saime.domain.repo.SettingsRepository
import fr.saime.domain.repo.SuggestionRepository
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject

/** Lit et remplace d'un bloc tout ce que l'application enregistre, sauf le minuteur en cours, que l'import n'arrête pas. */
class BackupStore @Inject constructor(
    private val database: SaimeDatabase,
    private val settings: SettingsRepository,
    private val entries: EntryRepository,
    private val days: DayRepository,
    private val player: PlayerRepository,
    private val suggestions: SuggestionRepository,
    private val notifications: NotificationLogRepository,
    private val focus: FocusRepository,
) {
    private val dao = database.backupDao()

    suspend fun read(): AppData = database.withTransaction {
        AppData(
            settings = settings.get(),
            player = player.get(),
            entries = entries.getRange(ALL_DAYS),
            days = days.getRange(ALL_DAYS),
            seenCelebrations = dao.getSeenCelebrations().mapNotNull(CelebrationEntity::toModel),
            suggestions = dao.getSuggestions().map(SuggestionEntity::toModel),
            notifications = notifications.getSince(Instant.EPOCH).map { it.copy(id = 0) },
            focusSessions = focus.getSessions(ALL_DAYS),
        )
    }

    /**
     * Tout ou rien : un échec annule la transaction Room et rend les réglages d'avant.
     *
     * Les notifications reçoivent de nouveaux identifiants : une notification encore affichée ne peut donc pas être
     * prise pour une ligne importée.
     */
    suspend fun replace(data: AppData) {
        val previousSettings = settings.get()
        try {
            database.withTransaction {
                dao.deleteAll()
                entries.putAll(data.entries)
                days.save(data.days)
                data.suggestions.forEach { suggestions.addIfNew(it) }
                data.notifications.forEach { notifications.add(it) }
                focus.addSessions(data.focusSessions)
                player.enqueueCelebrations(data.seenCelebrations)
                data.seenCelebrations.forEach { player.markCelebrationSeen(it.key) }
                player.enqueueCelebrations(data.player.pendingCelebrations)
                settings.update { data.settings }
                // En dernier : l'état du joueur est en partie hors de Room, et son échec annule tout le reste.
                player.update { data.player }
            }
        } catch (e: Exception) {
            settings.update { previousSettings }
            throw e
        }
    }

    private companion object {
        val ALL_DAYS = LocalDate.EPOCH..LocalDate.of(9999, 12, 31)
    }
}

private fun CelebrationEntity.toModel(): Celebration? = decodeOrNull(Celebration.serializer(), payload)
