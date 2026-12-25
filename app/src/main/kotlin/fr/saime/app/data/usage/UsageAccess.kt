package fr.saime.app.data.usage

import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Process
import android.provider.Settings
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** L'accès spécial « statistiques d'usage » : il ne se demande pas, l'utilisateur l'accorde dans les réglages. */
class UsageAccess @Inject constructor(@ApplicationContext private val context: Context) {
    fun isGranted(): Boolean = context.getSystemService(AppOpsManager::class.java)
        .unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName) ==
        AppOpsManager.MODE_ALLOWED

    /** L'écran où l'accorder à Saime. À relire au retour avec [isGranted] : l'écran ne renvoie pas de résultat. */
    fun settingsIntent(): Intent =
        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.fromParts("package", context.packageName, null))
}
