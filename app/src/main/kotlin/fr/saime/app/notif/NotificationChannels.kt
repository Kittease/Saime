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
}

class NotificationChannels @Inject constructor(@ApplicationContext private val context: Context) {

    /** À appeler au lancement du processus. Sans effet sur les réglages que l'utilisateur a changés. */
    fun create() {
        val channels = SaimeChannel.entries.map { channel ->
            NotificationChannel(channel.id, context.getString(channel.label), channel.importance).apply {
                description = context.getString(channel.description)
                setShowBadge(channel != SaimeChannel.WATCH)
            }
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannels(channels)
    }
}
