package fr.saime.app.focus

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.android.AndroidEntryPoint
import fr.saime.app.notif.runInBackground
import fr.saime.domain.engine.focus.FocusAction
import javax.inject.Inject

/**
 * L'heure de fin d'un segment, ou un événement qui a pu faire perdre l'alarme : démarrage du téléphone, mise à jour,
 * changement d'heure ou de fuseau. Il ne passe pas par le rafraîchissement de la journée, qui peut durer dix secondes.
 */
@AndroidEntryPoint
class FocusWakeUpReceiver : BroadcastReceiver() {
    @Inject lateinit var center: FocusCenter

    override fun onReceive(context: Context, intent: Intent) {
        // L'alarme de fin n'a pas d'action.
        val lost = intent.action != null
        runInBackground { center.sync(lost) }
    }
}

/** Les boutons des notifications du minuteur : le geste est fait sans ouvrir l'application. */
@AndroidEntryPoint
class FocusActionReceiver : BroadcastReceiver() {
    @Inject lateinit var center: FocusCenter

    override fun onReceive(context: Context, intent: Intent) {
        val action = FocusAction.entries.find { it.name == intent.action } ?: return
        runInBackground { center.perform(action) }
    }
}
