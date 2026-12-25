package fr.saime.app.notif

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import dagger.hilt.android.AndroidEntryPoint
import fr.saime.app.sync.DaySync
import fr.saime.domain.engine.notif.NotificationAction
import javax.inject.Inject
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Réveille l'application : alarme du planificateur, démarrage du téléphone, mise à jour, changement d'heure ou de
 * fuseau. Il suffit de rafraîchir la journée : [NotificationCenter], prévenu, envoie ce qui est dû et pose l'alarme
 * suivante, ce qui remplace aussi celles que le système a perdues.
 */
@AndroidEntryPoint
class WakeUpReceiver : BroadcastReceiver() {
    @Inject lateinit var sync: DaySync

    override fun onReceive(context: Context, intent: Intent) {
        val trigger = intent.action?.substringAfterLast('.') ?: "alarme"
        runInBackground { sync.run(trigger) }
    }
}

/** Les boutons d'une notification : le geste est enregistré sans ouvrir l'application. */
@AndroidEntryPoint
class NotificationActionReceiver : BroadcastReceiver() {
    @Inject lateinit var responses: NotificationResponses

    override fun onReceive(context: Context, intent: Intent) {
        val action = NotificationAction.entries.find { it.name == intent.action } ?: return
        val logId = intent.getLongExtra(EXTRA_LOG_ID, NO_LOG_ID)
        runInBackground { responses.act(action, logId) }
    }
}

/** Le système tue un récepteur trop long à rendre la main (10 s) : le travail continue alors sans sa protection. */
private val RECEIVER_LIMIT = 9.seconds

internal fun BroadcastReceiver.runInBackground(work: suspend () -> Unit) {
    // `null` si le récepteur est appelé directement, sans passer par le système.
    val pending: BroadcastReceiver.PendingResult? = goAsync()
    val scope = CoroutineScope(Dispatchers.Default)
    val job = scope.launch {
        try {
            work()
        } catch (e: Exception) {
            Log.e(TAG, "Échec de ${this@runInBackground.javaClass.simpleName}", e)
        }
    }
    scope.launch {
        withTimeoutOrNull(RECEIVER_LIMIT) { job.join() }
        pending?.finish()
    }
}
