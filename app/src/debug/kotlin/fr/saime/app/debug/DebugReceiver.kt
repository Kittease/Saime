package fr.saime.app.debug

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Bundle
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Porte d'entrée des outils de debug :
 * `adb shell am broadcast -n fr.saime.app/.debug.DebugReceiver -a fr.saime.app.debug.DUMP`.
 *
 * `am broadcast` attend la fin de l'action et affiche son résultat : `result=-1` si elle a réussi, `result=1` sinon.
 */
@AndroidEntryPoint
class DebugReceiver : BroadcastReceiver() {
    @Inject lateinit var actions: DebugActions

    override fun onReceive(context: Context, intent: Intent) {
        val ordered = isOrderedBroadcast
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val name = intent.action.orEmpty().removePrefix(ACTION_PREFIX)
                val outcome = actions.run(name, intent.extras ?: Bundle.EMPTY)
                if (ordered) pending.setResult(if (outcome.success) Activity.RESULT_OK else FAILED, outcome.text, null)
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        const val ACTION_PREFIX = "fr.saime.app.debug."
        const val FAILED = 1
    }
}
