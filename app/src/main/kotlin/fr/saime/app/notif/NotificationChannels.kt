package fr.saime.app.notif

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.annotation.StringRes
import dagger.hilt.android.qualifiers.ApplicationContext
import fr.saime.app.R
import javax.inject.Inject

/** Les canaux de l'application (architecture §7), dans l'ordre où les réglages du téléphone les listent. */
enum class SaimeChannel(
    val id: String,
    @StringRes internal val label: Int,
    @StringRes internal val description: Int,
    internal val importance: Int,
    /** Créé à la première notification qui s'en sert, pour ne pas encombrer les réglages du téléphone. */
    internal val onDemand: Boolean = false,
) {
    // Les trois premiers sont ceux du planificateur : mêmes identifiants que `NotificationChannelId`.
    REMINDERS(
        "reminders",
        R.string.notif_channel_reminders,
        R.string.notif_channel_reminders_description,
        NotificationManager.IMPORTANCE_DEFAULT,
    ),
    STREAK(
        "streak",
        R.string.notif_channel_streak,
        R.string.notif_channel_streak_description,
        NotificationManager.IMPORTANCE_HIGH,
    ),
    RECAP(
        "recap",
        R.string.notif_channel_recap,
        R.string.notif_channel_recap_description,
        NotificationManager.IMPORTANCE_DEFAULT,
    ),
    SCREEN_LIVE(
        "screen_live",
        R.string.notif_channel_screen_live,
        R.string.notif_channel_screen_live_description,
        NotificationManager.IMPORTANCE_HIGH,
    ),

    /** Notification permanente : ni son, ni pastille. */
    WATCH(
        "watch",
        R.string.notif_channel_watch,
        R.string.notif_channel_watch_description,
        NotificationManager.IMPORTANCE_LOW,
    ),

    /** Le minuteur : fin de segment avec son et vibration, et compte à rebours, toujours silencieux. */
    FOCUS(
        "focus",
        R.string.notif_channel_focus,
        R.string.notif_channel_focus_description,
        NotificationManager.IMPORTANCE_HIGH,
    ),

    // Android fixe le son et la vibration d'un canal à sa création : il en faut un par réglage du minuteur.
    FOCUS_SOUND(
        "focus_sound",
        R.string.notif_channel_focus_sound,
        R.string.notif_channel_focus_description,
        NotificationManager.IMPORTANCE_HIGH,
        onDemand = true,
    ),
    FOCUS_VIBRATION(
        "focus_vibration",
        R.string.notif_channel_focus_vibration,
        R.string.notif_channel_focus_description,
        NotificationManager.IMPORTANCE_HIGH,
        onDemand = true,
    ),
}

/** Deux longues vibrations : elles se sentent dans une poche, et ne ressemblent pas à celles des rappels. */
private val FOCUS_END_PATTERN = longArrayOf(0, 400, 200, 400)

class NotificationChannels @Inject constructor(@ApplicationContext private val context: Context) {

    private val manager = context.getSystemService(NotificationManager::class.java)

    /** À appeler au lancement du processus. Sans effet sur les réglages que l'utilisateur a changés. */
    fun create() = manager.createNotificationChannels(SaimeChannel.entries.filterNot { it.onDemand }.map(::build))

    /** À appeler avant d'utiliser un canal créé à la demande. */
    fun ensure(channel: SaimeChannel) = manager.createNotificationChannel(build(channel))

    private fun build(channel: SaimeChannel) =
        NotificationChannel(channel.id, context.getString(channel.label), channel.importance).apply {
            description = context.getString(channel.description)
            setShowBadge(channel != SaimeChannel.WATCH)
            when (channel) {
                SaimeChannel.FOCUS -> vibrationPattern = FOCUS_END_PATTERN
                SaimeChannel.FOCUS_SOUND -> enableVibration(false)
                SaimeChannel.FOCUS_VIBRATION -> {
                    setSound(null, null)
                    vibrationPattern = FOCUS_END_PATTERN
                }
                else -> Unit
            }
        }
}
