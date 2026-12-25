package fr.saime.domain.engine.notif

import fr.saime.domain.model.DaySummary
import fr.saime.domain.model.Entry
import fr.saime.domain.model.NotificationKind
import fr.saime.domain.model.NotificationLogEntry
import fr.saime.domain.model.PlayerState
import fr.saime.domain.model.Settings
import java.time.Instant
import java.time.ZoneId

/** Tout ce que le planificateur a besoin de savoir. */
data class PlannerInput(
    val now: Instant,
    val zone: ZoneId,
    val settings: Settings,
    /** La journée de [now], tout juste rafraîchie. */
    val today: DaySummary,
    val streak: StreakStatus,
    /** Lu pour la dernière ouverture de l'application et les coffres à ouvrir. */
    val player: PlayerState,
    /** Tout le journal : le retrait et le choix des textes remontent à plusieurs semaines. */
    val log: List<NotificationLogEntry>,
    /** Entrées de lecture et de sport des 7 derniers jours, pour les heures d'ancrage ; les autres sont ignorées. */
    val recentEntries: List<Entry> = emptyList(),
    /** Premier déverrouillage du jour après l'heure de lever ; `null` s'il n'a pas eu lieu ou n'est pas connu. */
    val firstUnlockAt: Instant? = null,
)

/** Ce que le planificateur retient de la série. */
data class StreakStatus(
    /** Série en cours, aujourd'hui compris si la journée est déjà validée. */
    val current: Int,
    /** Série en cours et journée pas encore validée. */
    val atRisk: Boolean,
    val freezesInStock: Int,
)

data class NotificationPlan(
    /** À envoyer maintenant ; l'appelant l'ajoute au journal, sans quoi elle sera proposée de nouveau. */
    val notification: PlannedNotification?,
    /** Prochain moment où consulter le planificateur ; `null` si rien n'est prévu (pause sans fin). */
    val nextCheckAt: Instant?,
)

data class PlannedNotification(
    val kind: NotificationKind,
    /** Identifiant de la variante, à noter dans [NotificationLogEntry.variant]. */
    val variant: String,
    val title: String,
    val text: String,
    val actions: List<NotificationAction>,
    val channel: NotificationChannelId,
)

/** Boutons d'une notification, trois au plus. */
enum class NotificationAction(val label: String) {
    ADD_GLASS("+1 verre"),
    ADD_CHAPTER("Chapitre lu"),
    LOG_WORKOUT("Séance faite"),
}

/** Canaux des notifications du planificateur ; ceux de la veille en direct n'en font pas partie. */
enum class NotificationChannelId(val id: String) {
    REMINDERS("reminders"),
    STREAK("streak"),
    RECAP("recap"),
}

/** Un créneau prévu dans la journée. */
data class PlannedSlot(val kind: NotificationKind, val at: Instant)
