package fr.saime.app.data.usage

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.PackageManager.NameNotFoundException
import android.graphics.drawable.Drawable
import dagger.hilt.android.qualifiers.ApplicationContext
import java.text.Collator
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class InstalledApp(val packageName: String, val label: String)

/** Les applications que l'utilisateur peut ouvrir, pour choisir celles à suivre. */
class InstalledApps @Inject constructor(@ApplicationContext context: Context) {
    private val ownPackage = context.packageName
    private val packages: PackageManager = context.packageManager

    /** Par ordre alphabétique, sans Saime. */
    suspend fun launchable(): List<InstalledApp> = withContext(Dispatchers.IO) {
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        packages.queryIntentActivities(launcher, PackageManager.ResolveInfoFlags.of(0))
            .map { it.activityInfo.applicationInfo }
            .distinctBy { it.packageName }
            .filter { it.packageName != ownPackage }
            .map { InstalledApp(it.packageName, it.loadLabel(packages).toString()) }
            .sortedWith(compareBy(Collator.getInstance()) { it.label })
    }

    /** À part, car chaque icône prend du temps à charger : ne demander que celles à l'écran. `null` si désinstallée. */
    suspend fun icon(packageName: String): Drawable? = withContext(Dispatchers.IO) {
        try {
            packages.getApplicationIcon(packageName)
        } catch (_: NameNotFoundException) {
            null
        }
    }
}
