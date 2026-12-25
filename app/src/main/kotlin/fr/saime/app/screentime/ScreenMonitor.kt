package fr.saime.app.screentime

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow

enum class ScreenEvent { ON, OFF, UNLOCKED }

/** Ce qui arrive à l'écran du téléphone. */
fun interface ScreenMonitor {
    /** Commence par l'état actuel, `ON` ou `OFF`. */
    fun events(): Flow<ScreenEvent>
}

/** Ces diffusions ne sont reçues que par un processus vivant : le manifeste ne peut pas les déclarer. */
class AndroidScreenMonitor @Inject constructor(@ApplicationContext private val context: Context) : ScreenMonitor {
    private val power = context.getSystemService(PowerManager::class.java)
    private val keyguard = context.getSystemService(KeyguardManager::class.java)

    override fun events(): Flow<ScreenEvent> = callbackFlow {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                when (intent.action) {
                    Intent.ACTION_SCREEN_OFF -> trySend(ScreenEvent.OFF)
                    Intent.ACTION_USER_PRESENT -> trySend(ScreenEvent.UNLOCKED)
                    Intent.ACTION_SCREEN_ON -> {
                        trySend(ScreenEvent.ON)
                        // Rallumé avant de s'être verrouillé : il n'y aura pas de déverrouillage.
                        if (!keyguard.isKeyguardLocked) trySend(ScreenEvent.UNLOCKED)
                    }
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        trySend(if (power.isInteractive) ScreenEvent.ON else ScreenEvent.OFF)
        awaitClose { context.unregisterReceiver(receiver) }
    }.buffer(Channel.UNLIMITED)
}
