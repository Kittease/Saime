package fr.saime.app.focus

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import dagger.hilt.android.qualifiers.ApplicationContext
import fr.saime.app.notif.NotificationAccess
import fr.saime.app.notif.toSystemTime
import fr.saime.app.notif.wakeUp
import fr.saime.domain.time.Clock
import java.time.Instant
import javax.inject.Inject

/** L'alarme de fin du segment en cours. Il n'y en a jamais qu'une. */
class FocusAlarm @Inject constructor(
    @ApplicationContext private val context: Context,
    private val clock: Clock,
    private val access: NotificationAccess,
) {
    /** [at] à l'heure de l'application ; `null` retire l'alarme. */
    fun schedule(at: Instant?) {
        val operation = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, FocusWakeUpReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        context.getSystemService(AlarmManager::class.java)
            .wakeUp(operation, at?.let(clock::toSystemTime), exact = access.canScheduleExactAlarms())
    }
}
