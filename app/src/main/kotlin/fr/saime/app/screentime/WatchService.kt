package fr.saime.app.screentime

import android.app.NotificationManager
import android.content.Intent
import android.content.pm.ServiceInfo
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import fr.saime.domain.engine.screentime.LiveWatchEngine
import fr.saime.domain.repo.SettingsRepository
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Garde Saime vivante et porte la notification permanente ; le travail est dans [LiveWatcher]. S'arrête de lui-même
 * quand la veille en direct est coupée dans les réglages. Lancé par [WatchStarter].
 */
@AndroidEntryPoint
class WatchService : LifecycleService() {
    @Inject lateinit var watcher: LiveWatcher
    @Inject lateinit var notifications: WatchNotifications
    @Inject lateinit var settings: SettingsRepository
    @Inject lateinit var starter: WatchStarter

    private var watch: Job? = null
    private var lastStartId = 0

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        lastStartId = startId
        if (watch?.isActive != true) {
            if (!enterForeground()) {
                stopSelf(startId)
                return START_NOT_STICKY
            }
            starter.running = true
            Log.i(LiveWatcher.TAG, if (intent == null) "Service relancé par le système" else "Service lancé")
            watch = lifecycleScope.launch {
                withContext(Dispatchers.Default) { watchUntilTurnedOff() }
                leave()
            }
        } else {
            // Chaque demande de démarrage au premier plan attend sa réponse.
            enterForeground()
        }
        return START_STICKY
    }

    /** Faux si le système refuse un service lancé depuis l'arrière-plan. */
    private fun enterForeground(): Boolean = try {
        // La notification déjà affichée, s'il y en a une : ne pas effacer un compte à rebours.
        val shown = getSystemService(NotificationManager::class.java).activeNotifications
            .find { it.id == WatchNotifications.STATUS_ID }?.notification
        ServiceCompat.startForeground(
            this,
            WatchNotifications.STATUS_ID,
            shown ?: notifications.starting(),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
        )
        true
    } catch (e: IllegalStateException) {
        Log.w(LiveWatcher.TAG, "Premier plan refusé par le système", e)
        false
    }

    private suspend fun watchUntilTurnedOff() = coroutineScope {
        val watching = launch { watcher.run() }
        settings.settings.first { !LiveWatchEngine.isOn(it) }
        watching.cancelAndJoin()
    }

    private fun leave() {
        Log.i(LiveWatcher.TAG, "Veille coupée")
        starter.running = false
        notifications.withdrawAlert()
        stopForeground(STOP_FOREGROUND_REMOVE)
        // Sans effet si la veille a été rallumée entre-temps : la nouvelle demande la relance.
        stopSelf(lastStartId)
    }

    override fun onDestroy() {
        starter.running = false
        super.onDestroy()
    }
}
