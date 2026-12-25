@file:UseSerializers(InstantSerializer::class)

package fr.saime.domain.backup

import fr.saime.domain.model.Celebration
import fr.saime.domain.model.DaySummary
import fr.saime.domain.model.Entry
import fr.saime.domain.model.FocusSession
import fr.saime.domain.model.InstantSerializer
import fr.saime.domain.model.NotificationLogEntry
import fr.saime.domain.model.PlayerState
import fr.saime.domain.model.Settings
import fr.saime.domain.model.Suggestion
import java.time.Instant
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers

/** Un fichier d'export : les données, et de quoi savoir d'où elles viennent. Il se lit et s'écrit par [BackupFormat]. */
@Serializable
data class Backup(
    val exportedAt: Instant,
    /** Version de l'application qui a écrit le fichier, pour information. */
    val appVersion: String,
    val data: AppData,
    val format: String = BackupFormat.NAME,
    val version: Int = BackupFormat.VERSION,
)

/**
 * Tout ce que l'application enregistre. Aucun champ n'a de valeur par défaut : un fichier auquel il manque une partie
 * est refusé, au lieu d'effacer cette partie à l'import.
 */
@Serializable
data class AppData(
    val settings: Settings,
    /** Célébrations en attente comprises. */
    val player: PlayerState,
    val entries: List<Entry>,
    /** Dans l'ordre chronologique, journée en cours comprise. */
    val days: List<DaySummary>,
    /** Déjà montrées : sans elles, l'application les fêterait une seconde fois après l'import. */
    val seenCelebrations: List<Celebration>,
    /** Séances de la montre, écartées comprises : elles ne doivent pas être proposées à nouveau. */
    val suggestions: List<Suggestion>,
    /** Journal des notifications, dont se sert le choix des textes. Les identifiants ne sont pas gardés. */
    val notifications: List<NotificationLogEntry>,
    /** Journal des focus, abandonnés compris. Le minuteur en cours, lui, n'est pas exporté. Depuis la version 2. */
    val focusSessions: List<FocusSession>,
)
