package fr.saime.app.notif

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import dagger.hilt.android.qualifiers.ApplicationContext
import fr.saime.domain.time.Clock
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/** L'alarme qui réveille l'application à la prochaine échéance du planificateur. Il n'y en a jamais qu'une. */
@Singleton
class PlannerAlarm @Inject constructor(
    @ApplicationContext private val context: Context,
    private val clock: Clock,
    private val access: NotificationAccess,
) {
    /** L'échéance posée par ce processus, à l'heure de l'application. */
    @Volatile
    var next: Instant? = null
        private set

    /** Remplace l'alarme précédente ; `null` la retire. */
    @SuppressLint("MissingPermission") // Lint ne connaît que SCHEDULE_EXACT_ALARM ; USE_EXACT_ALARM suffit.
    fun schedule(at: Instant?) {
        val manager = context.getSystemService(AlarmManager::class.java)
        val operation = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, WakeUpReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        if (at == null) {
            manager.cancel(operation)
        } else {
            // Arrondi vers le haut : une milliseconde trop tôt, le créneau ne serait pas encore ouvert.
            val millis = clock.toSystemTime(at).plusNanos(999_999).toEpochMilli()
            if (access.canScheduleExactAlarms()) {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, operation)
            } else {
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, operation)
            }
        }
        next = at
    }
}
