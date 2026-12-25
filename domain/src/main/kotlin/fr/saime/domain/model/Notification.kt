@file:UseSerializers(InstantSerializer::class)

package fr.saime.domain.model

import java.time.Instant
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers

enum class NotificationIntensity(
    /** Notifications par jour, hors supplément des jours où la série est en danger. */
    val dailyBudget: Int,
) {
    GENTLE(2),
    STANDARD(4),
    INTENSE(6),
}

enum class NotificationKind {
    MORNING_BRIEF,
    ANCHOR_READING,
    ANCHOR_SPORT,
    BEHIND_WATER,
    BEHIND_STEPS,
    STREAK_SAVER,
    WIND_DOWN,
    WEEKLY_RECAP,
    FRESH_START,

    /** Message d'adieu après 7 jours sans interaction (conception §6.4). */
    FAREWELL,
}

/** Une notification envoyée et ce que l'utilisateur en a fait. */
@Serializable
data class NotificationLogEntry(
    /** 0 tant que la ligne n'est pas enregistrée. */
    val id: Long = 0,
    val kind: NotificationKind,
    /** Identifiant stable de la variante de texte utilisée. */
    val variant: String,
    val sentAt: Instant,
    val openedAt: Instant? = null,
    /** Première action de l'utilisateur dans les 2 heures. */
    val actedAt: Instant? = null,
)
