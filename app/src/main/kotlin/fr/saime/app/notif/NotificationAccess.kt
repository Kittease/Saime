package fr.saime.app.notif

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** Ce que le téléphone autorise. L'accueil et les réglages demandent avec [rememberNotificationPermission]. */
class NotificationAccess @Inject constructor(@ApplicationContext private val context: Context) {

    fun canNotify(): Boolean = NotificationManagerCompat.from(context).areNotificationsEnabled()

    /** Les canaux coupés un par un dans les réglages du téléphone : leurs notifications n'apparaissent pas. */
    fun blockedChannels(): List<SaimeChannel> {
        val manager = NotificationManagerCompat.from(context)
        return SaimeChannel.entries.filter {
            manager.getNotificationChannelCompat(it.id)?.importance == NotificationManagerCompat.IMPORTANCE_NONE
        }
    }

    /**
     * Vrai d'office : le manifeste déclare `USE_EXACT_ALARM`, que l'utilisateur n'a ni à accorder ni à retirer. Il
     * n'y a donc rien à lui demander.
     */
    fun canScheduleExactAlarms(): Boolean =
        context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    /** L'écran du téléphone où réactiver les notifications de Saime et régler ses canaux. */
    fun settingsIntent(): Intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
}

@Stable
interface NotificationPermission {
    val granted: Boolean

    /** Affiche la demande du système ou, s'il ne la montre plus après deux refus, l'écran de réglage. */
    fun request()
}

/** L'autorisation de notifier, relue à chaque retour sur l'écran. */
@Composable
fun rememberNotificationPermission(): NotificationPermission {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val access = remember(context) { NotificationAccess(context) }
    var granted by remember { mutableStateOf(access.canNotify()) }
    var explainedBefore by remember { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted = access.canNotify()
        // Un refus que le système n'invite pas à expliquer, ni avant ni après : la boîte de dialogue n'est pas apparue.
        if (!granted && !explainedBefore && activity?.shouldExplain() == false) {
            context.startActivity(access.settingsIntent())
        }
    }
    LifecycleResumeEffect(access) {
        granted = access.canNotify()
        onPauseOrDispose {}
    }
    return remember(launcher, activity) {
        object : NotificationPermission {
            override val granted get() = granted

            override fun request() {
                explainedBefore = activity?.shouldExplain() == true
                launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}

private fun Activity.shouldExplain(): Boolean =
    shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)
