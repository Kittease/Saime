package fr.saime.app.screentime

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.net.Uri
import androidx.compose.ui.graphics.toArgb
import androidx.core.app.NotificationCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import fr.saime.app.R
import fr.saime.app.notif.NotificationMascot
import fr.saime.app.notif.SaimeChannel
import fr.saime.app.notif.toSystemTime
import fr.saime.app.ui.mascot.MascotBitmapRenderer
import fr.saime.app.ui.nav.AppLinks
import fr.saime.app.ui.theme.LightSaimeColors
import fr.saime.domain.engine.screentime.LiveText
import fr.saime.domain.model.GoalId
import fr.saime.domain.time.Clock
import java.time.Instant
import javax.inject.Inject

/** Contenu de la notification permanente. */
data class WatchStatus(
    val content: LiveText,
    /** Une application suivie est à l'écran. */
    val live: Boolean = false,
    /** Fin du compte à rebours, que le système anime seul ; `null` s'il n'y en a pas. */
    val limitAt: Instant? = null,
)

/** Les deux notifications de la veille : la permanente et, par-dessus, l'alerte de temps d'écran. */
class WatchNotifications @Inject constructor(
    @ApplicationContext private val context: Context,
    private val clock: Clock,
) {
    private val manager = context.getSystemService(NotificationManager::class.java)

    /** Celle du démarrage du service, avant que la journée soit connue. */
    fun starting(): Notification = build(WatchStatus(LiveText(context.getString(R.string.watch_starting))))

    fun showStatus(status: WatchStatus) = manager.notify(STATUS_ID, build(status))

    /** Remplace l'alerte précédente, en se faisant entendre de nouveau. */
    fun showAlert(alert: LiveText, mascot: NotificationMascot) = manager.notify(
        ALERT_ID,
        builder(SaimeChannel.SCREEN_LIVE, alert, AppLinks.goal(GoalId.SCREEN_TIME))
            .setLargeIcon(MascotBitmapRenderer.render(mascot.stage, mascot.mood, largeIconSize()))
            .setStyle(NotificationCompat.BigTextStyle().bigText(alert.text))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .build(),
    )

    fun withdrawAlert() = manager.cancel(ALERT_ID)

    private fun build(status: WatchStatus): Notification {
        val link = if (status.live) AppLinks.goal(GoalId.SCREEN_TIME) else AppLinks.today()
        return builder(SaimeChannel.WATCH, status.content, link)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            // À part : HyperOS replierait sinon la permanente et les rappels en un seul groupe.
            .setGroup(STATUS_GROUP)
            .apply {
                status.limitAt?.let {
                    setShowWhen(true)
                    setUsesChronometer(true)
                    setChronometerCountDown(true)
                    setWhen(clock.toSystemTime(it).toEpochMilli())
                }
            }
            .build()
    }

    private fun builder(channel: SaimeChannel, content: LiveText, link: Uri) =
        NotificationCompat.Builder(context, channel.id)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(LightSaimeColors.sproutDeep.toArgb())
            .setContentTitle(content.title)
            .setContentText(content.text.ifEmpty { null })
            .setContentIntent(
                PendingIntent.getActivity(
                    context,
                    0,
                    AppLinks.intent(context, link),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                ),
            )

    private fun largeIconSize(): Int =
        context.resources.getDimensionPixelSize(android.R.dimen.notification_large_icon_width)

    companion object {
        /** Sans étiquette, contrairement à celles du planificateur : les identifiants ne peuvent pas se confondre. */
        const val STATUS_ID = 100
        const val ALERT_ID = 101
        private const val STATUS_GROUP = "watch"
    }
}
