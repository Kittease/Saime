package fr.saime.app.screentime

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import fr.saime.app.notif.NotificationAccess
import fr.saime.domain.engine.screentime.LiveWatchEngine
import fr.saime.domain.model.DaySummary
import fr.saime.domain.model.PlayerState
import fr.saime.domain.repo.SettingsRepository
import fr.saime.domain.source.DayListener
import fr.saime.domain.time.SystemClock
import java.time.Duration
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Lance [WatchService] après chaque rafraîchissement s'il ne tourne pas : ouverture, démarrage du téléphone, alarme,
 * widget. Tué à l'improviste, il est relancé par une alarme de garde : HyperOS empêche le système de le faire tant que
 * le démarrage automatique n'est pas accordé à Saime.
 *
 * L'alarme passe par une diffusion : HyperOS refuse parfois un service démarré directement dans un processus mort.
 * Elle ne peut rien contre le gel : sans « Pas de restriction » pour la batterie, HyperOS suspend souvent Saime à
 * l'ouverture d'une autre application, et retient ses alarmes, même exactes et avec réveil. Voir `docs/hyperos.md`.
 */
@Singleton
class WatchStarter @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
    private val access: NotificationAccess,
    private val stats: WatchStats,
) : DayListener {
    @Volatile
    var running = false
        internal set

    override suspend fun onDayRefreshed(today: DaySummary, player: PlayerState) {
        stats.count(WatchEvent.REFRESH)
        ensureRunning(ifRefused = RETRY)
    }

    /** @param ifRefused attente avant un nouvel essai, si le système refuse le service maintenant. */
    internal suspend fun ensureRunning(ifRefused: Duration) {
        // Veille coupée : l'alarme n'est pas reposée, et rien ne relance le service.
        if (!LiveWatchEngine.isOn(settings.get())) return
        guardIn(if (running || start()) GUARD_EVERY else ifRefused)
    }

    private fun start(): Boolean = try {
        context.startForegroundService(Intent(context, WatchService::class.java))
        true
    } catch (e: IllegalStateException) {
        // Interdit en arrière-plan, par exemple au travail périodique ; une alarme exacte en a le droit.
        Log.i(LiveWatcher.TAG, "Service refusé en arrière-plan : ${e.message}")
        false
    }

    /** Remplace l'alarme précédente. Elle ne réveille pas le téléphone : écran éteint, il n'y a rien à surveiller. */
    @SuppressLint("MissingPermission") // Lint ne connaît que SCHEDULE_EXACT_ALARM ; USE_EXACT_ALARM suffit.
    private fun guardIn(delay: Duration) {
        val manager = context.getSystemService(AlarmManager::class.java)
        val operation = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, WatchGuardReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val at = (SystemClock.now() + delay).toEpochMilli()
        if (access.canScheduleExactAlarms()) {
            manager.setExact(AlarmManager.RTC, at, operation)
        } else {
            manager.set(AlarmManager.RTC, at, operation)
        }
    }

    internal companion object {
        /** Durée maximale d'une panne, écran allumé. */
        val GUARD_EVERY: Duration = Duration.ofMinutes(1)
        val RETRY: Duration = Duration.ofSeconds(1)
    }
}

/** L'alarme de garde : vérifie que le service tourne, et repose l'alarme suivante. */
@AndroidEntryPoint
class WatchGuardReceiver : BroadcastReceiver() {
    @Inject lateinit var starter: WatchStarter
    @Inject lateinit var stats: WatchStats

    override fun onReceive(context: Context, intent: Intent) {
        stats.count(WatchEvent.GUARD)
        // `null` si le récepteur est appelé directement, sans passer par le système.
        val pending: PendingResult? = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                // Un refus ici se répéterait aussitôt : attendre le tour suivant.
                starter.ensureRunning(ifRefused = WatchStarter.GUARD_EVERY)
            } catch (e: Exception) {
                Log.e(LiveWatcher.TAG, "Garde en échec", e)
            } finally {
                pending?.finish()
            }
        }
    }
}
