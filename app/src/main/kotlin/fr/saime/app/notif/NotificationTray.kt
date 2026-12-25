package fr.saime.app.notif

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.compose.ui.graphics.toArgb
import androidx.core.app.NotificationCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import fr.saime.app.R
import fr.saime.app.ui.mascot.MascotBitmapRenderer
import fr.saime.app.ui.nav.AppLinks
import fr.saime.app.ui.theme.LightSaimeColors
import fr.saime.domain.engine.notif.NotificationAction
import fr.saime.domain.engine.notif.PlannedNotification
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.MascotMood
import fr.saime.domain.model.NotificationKind
import fr.saime.domain.model.NotificationLogEntry
import fr.saime.domain.model.PlantStage
import fr.saime.domain.time.Clock
import java.time.DayOfWeek
import java.time.temporal.TemporalAdjusters
import javax.inject.Inject

/** La mascotte à dessiner à côté du texte. */
data class NotificationMascot(val stage: PlantStage, val mood: MascotMood)

/** Une notification du planificateur présente dans le volet. */
data class DisplayedNotification(val kind: NotificationKind, val logId: Long, internal val content: String)

/**
 * Le volet de notifications : une place par type, une nouvelle remplaçant l'ancienne. C'est le système qui sait ce
 * qui est affiché ; chaque notification porte donc de quoi être reconnue par un processus neuf.
 */
class NotificationTray @Inject constructor(
    @ApplicationContext private val context: Context,
    private val clock: Clock,
) {
    private val manager = context.getSystemService(NotificationManager::class.java)

    fun displayed(): List<DisplayedNotification> = manager.activeNotifications.mapNotNull { status ->
        val kind = NotificationKind.entries.find { it.name == status.tag } ?: return@mapNotNull null
        val extras = status.notification.extras
        DisplayedNotification(kind, extras.getLong(EXTRA_LOG_ID, NO_LOG_ID), extras.getString(EXTRA_CONTENT).orEmpty())
    }

    /** Affiche une notification qui vient d'être inscrite au journal sous [sent]. */
    fun show(notification: PlannedNotification, sent: NotificationLogEntry, mascot: NotificationMascot) =
        post(notification, sent, mascot, update = false)

    /** Met [displayed] à jour sur place, sans bruit, si son contenu a changé. */
    fun update(
        displayed: DisplayedNotification,
        notification: PlannedNotification,
        sent: NotificationLogEntry,
        mascot: NotificationMascot,
    ) {
        if (displayed.content != notification.content(mascot)) post(notification, sent, mascot, update = true)
    }

    fun withdraw(kind: NotificationKind) = manager.cancel(kind.name, ID)

    private fun post(
        notification: PlannedNotification,
        sent: NotificationLogEntry,
        mascot: NotificationMascot,
        update: Boolean,
    ) = manager.notify(notification.kind.name, ID, build(notification, sent, mascot, update))

    private fun build(
        notification: PlannedNotification,
        sent: NotificationLogEntry,
        mascot: NotificationMascot,
        update: Boolean,
    ): Notification = NotificationCompat.Builder(context, notification.channel.id)
        .setSmallIcon(R.drawable.ic_notification)
        .setColor(LightSaimeColors.sproutDeep.toArgb())
        .setLargeIcon(MascotBitmapRenderer.render(mascot.stage, mascot.mood, largeIconSize()))
        .setContentTitle(notification.title)
        .setContentText(notification.text)
        .setStyle(NotificationCompat.BigTextStyle().bigText(notification.text))
        .setCategory(NotificationCompat.CATEGORY_REMINDER)
        .setWhen(clock.toSystemTime(sent.sentAt).toEpochMilli())
        .setShowWhen(true)
        .setOnlyAlertOnce(update)
        .setAutoCancel(true)
        .setContentIntent(openIntent(sent))
        .apply { notification.actions.forEach { addAction(0, it.label, actionIntent(it, sent.id)) } }
        .addExtras(
            Bundle().apply {
                putLong(EXTRA_LOG_ID, sent.id)
                putString(EXTRA_CONTENT, notification.content(mascot))
            },
        )
        .build()

    private fun largeIconSize(): Int =
        context.resources.getDimensionPixelSize(android.R.dimen.notification_large_icon_width)

    private fun openIntent(sent: NotificationLogEntry): PendingIntent = PendingIntent.getActivity(
        context,
        // Un code par notification : deux intentions vers le même écran ne diffèrent que par leurs extras, que le
        // système ne compare pas.
        sent.id.toInt(),
        AppLinks.intent(context, link(sent)).putExtra(EXTRA_LOG_ID, sent.id),
        PENDING_FLAGS,
    )

    private fun actionIntent(action: NotificationAction, logId: Long): PendingIntent = PendingIntent.getBroadcast(
        context,
        logId.toInt(),
        Intent(context, NotificationActionReceiver::class.java).setAction(action.name).putExtra(EXTRA_LOG_ID, logId),
        PENDING_FLAGS,
    )

    /** L'écran dont parle la notification. */
    private fun link(sent: NotificationLogEntry): Uri = when (sent.kind) {
        NotificationKind.ANCHOR_READING -> AppLinks.goal(GoalId.READING)
        NotificationKind.ANCHOR_SPORT -> AppLinks.goal(GoalId.SPORT)
        NotificationKind.BEHIND_WATER -> AppLinks.goal(GoalId.WATER)
        NotificationKind.BEHIND_STEPS -> AppLinks.goal(GoalId.STEPS)
        NotificationKind.WIND_DOWN -> AppLinks.goal(GoalId.BEDTIME)
        NotificationKind.WEEKLY_RECAP -> AppLinks.recap(
            sent.sentAt.atZone(clock.zone()).toLocalDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)),
        )
        NotificationKind.MORNING_BRIEF,
        NotificationKind.STREAK_SAVER,
        NotificationKind.FRESH_START,
        NotificationKind.FAREWELL,
        -> AppLinks.today()
    }

    /** Tout ce qui se voit : deux notifications de même contenu n'ont pas besoin d'être affichées de nouveau. */
    private fun PlannedNotification.content(mascot: NotificationMascot): String =
        listOf(title, text, actions, mascot).joinToString("\n")

    private companion object {
        /** L'étiquette, le nom du type, suffit à les distinguer. */
        const val ID = 1
        const val EXTRA_CONTENT = "fr.saime.app.notif.CONTENT"
        const val PENDING_FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    }
}
