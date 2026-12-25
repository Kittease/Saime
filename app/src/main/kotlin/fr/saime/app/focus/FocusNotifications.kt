package fr.saime.app.focus

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.compose.ui.graphics.toArgb
import androidx.core.app.NotificationCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import fr.saime.app.R
import fr.saime.app.notif.NotificationChannels
import fr.saime.app.notif.SaimeChannel
import fr.saime.app.notif.toSystemTime
import fr.saime.app.ui.focus.endTime
import fr.saime.app.ui.focus.endedTitle
import fr.saime.app.ui.focus.startLabel
import fr.saime.app.ui.focus.stepTitle
import fr.saime.app.ui.focus.suspendedLabel
import fr.saime.app.ui.goal.common.duration
import fr.saime.app.ui.nav.AppLinks
import fr.saime.app.ui.theme.LightSaimeColors
import fr.saime.domain.engine.focus.FocusAction
import fr.saime.domain.engine.focus.FocusPhase
import fr.saime.domain.engine.focus.FocusStatus
import fr.saime.domain.model.FocusSettings
import fr.saime.domain.model.FocusStep
import fr.saime.domain.time.Clock
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/** Les deux notifications du minuteur : le segment en cours, silencieuse, et la fin d'un segment, qui sonne. */
@Singleton
class FocusNotifications @Inject constructor(
    @ApplicationContext private val context: Context,
    private val clock: Clock,
    private val channels: NotificationChannels,
) {
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val resources get() = context.resources

    /** Ce que montre la notification en cours. Elle ne se repose que s'il change : l'utilisateur peut l'avoir écartée. */
    private data class Progress(val step: FocusStep, val phase: FocusPhase, val endsAt: Instant?, val cycleLength: Int)

    private var shown: Progress? = null

    /** Le segment en cours et son compte à rebours, que le système anime seul. Rien s'il n'y en a pas. */
    fun showProgress(status: FocusStatus, repost: Boolean) {
        val step = status.step
        if (step == null || status.phase == FocusPhase.IDLE || status.phase == FocusPhase.WAITING) {
            shown = null
            manager.cancel(PROGRESS_ID)
            return
        }
        val progress = Progress(step, status.phase, status.endsAt, status.cycleLength)
        if (progress == shown && !repost) return
        shown = progress
        val endsAt = status.endsAt
        val notification = builder(SaimeChannel.FOCUS)
            .setOngoing(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            // À part : HyperOS la replierait sinon avec les rappels.
            .setGroup(PROGRESS_GROUP)
            .apply {
                if (endsAt != null) {
                    setContentTitle(resources.stepTitle(step, status.cycleLength))
                    setContentText(resources.getString(R.string.focus_ends_at, resources.endTime(endsAt, clock.zone())))
                    setWhen(clock.toSystemTime(endsAt).toEpochMilli())
                    setShowWhen(true)
                    setUsesChronometer(true)
                    setChronometerCountDown(true)
                    addAction(0, resources.getString(R.string.focus_suspend), actionIntent(FocusAction.PAUSE))
                } else {
                    setContentTitle(resources.getString(step.kind.suspendedLabel))
                    setContentText(resources.getString(R.string.focus_remaining, status.countdown))
                    setShowWhen(false)
                    addAction(0, resources.getString(R.string.focus_resume), actionIntent(FocusAction.RESUME))
                }
            }
            .build()
        manager.notify(PROGRESS_ID, notification)
    }

    /** [ended] vient de finir ; [status] dit ce qui suit, commencé ou à démarrer. Remplace l'annonce précédente. */
    fun announce(ended: FocusStep, status: FocusStatus, settings: FocusSettings) {
        val next = status.step ?: return
        val waiting = status.phase == FocusPhase.WAITING
        val channel = when {
            settings.endSound == settings.endVibration -> SaimeChannel.FOCUS
            settings.endSound -> SaimeChannel.FOCUS_SOUND
            else -> SaimeChannel.FOCUS_VIBRATION
        }
        channels.ensure(channel)
        val text = resources.getString(
            if (waiting) R.string.focus_next_waiting else R.string.focus_next_started,
            resources.stepTitle(next, status.cycleLength).replaceFirstChar(Char::lowercase),
            resources.duration(status.planned.toMinutes().toInt()),
        )
        manager.notify(
            END_ID,
            builder(channel)
                .setContentTitle(resources.endedTitle(ended))
                .setContentText(text)
                // Un minuteur que l'utilisateur a lancé : il passe le mode Ne pas déranger comme une alarme.
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setSilent(!settings.endSound && !settings.endVibration)
                .setGroup(END_GROUP)
                .setAutoCancel(true)
                .setShowWhen(true)
                .setWhen(clock.toSystemTime(clock.now()).toEpochMilli())
                .apply {
                    if (waiting) addAction(0, resources.getString(next.kind.startLabel), actionIntent(FocusAction.START))
                }
                .build(),
        )
    }

    fun withdrawEnd() = manager.cancel(END_ID)

    private fun builder(channel: SaimeChannel) = NotificationCompat.Builder(context, channel.id)
        .setSmallIcon(R.drawable.ic_notification)
        .setColor(LightSaimeColors.sproutDeep.toArgb())
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        .setContentIntent(
            PendingIntent.getActivity(context, 0, AppLinks.intent(context, AppLinks.focus()), PENDING_FLAGS),
        )

    private fun actionIntent(action: FocusAction): PendingIntent = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, FocusActionReceiver::class.java).setAction(action.name),
        PENDING_FLAGS,
    )

    companion object {
        /** À la suite de ceux de la veille (`WatchNotifications`), sans étiquette comme eux. */
        const val PROGRESS_ID = 110
        const val END_ID = 111
        private const val PROGRESS_GROUP = "focus"
        private const val END_GROUP = "focus_end"
        private const val PENDING_FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    }
}
