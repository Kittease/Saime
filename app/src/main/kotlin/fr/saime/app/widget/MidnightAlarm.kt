package fr.saime.app.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import fr.saime.app.sync.DaySync
import fr.saime.domain.time.Clock
import fr.saime.domain.time.SystemClock
import java.time.Duration
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Fait passer les widgets à la nouvelle journée. L'alarme ne réveille pas le téléphone : écran éteint, elle attend
 * qu'il se rallume, et personne ne voit le widget entre-temps.
 */
class MidnightAlarm @Inject constructor(
    @ApplicationContext private val context: Context,
    private val clock: Clock,
) {
    /** Remplace l'alarme précédente. */
    fun schedule(day: LocalDate) {
        val manager = context.getSystemService(AlarmManager::class.java)
        val operation = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, MidnightReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val delay = Duration.between(clock.now(), day.atStartOfDay(clock.zone()).toInstant())
        // Le système ignore le décalage de l'horloge de debug. Une seconde de marge : jamais avant minuit.
        val at = (SystemClock.now() + delay).toEpochMilli() + MARGIN_MILLIS
        if (manager.canScheduleExactAlarms()) {
            manager.setExact(AlarmManager.RTC, at, operation)
        } else {
            manager.setWindow(AlarmManager.RTC, at, WINDOW_MILLIS, operation)
        }
    }

    private companion object {
        const val MARGIN_MILLIS = 1_000L

        /** Le minimum que le système accorde sans l'autorisation des alarmes exactes. */
        const val WINDOW_MILLIS = 10 * 60 * 1_000L
    }
}

@AndroidEntryPoint
class MidnightReceiver : BroadcastReceiver() {
    @Inject lateinit var sync: DaySync

    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                sync.run("minuit")
            } finally {
                pending.finish()
            }
        }
    }
}
