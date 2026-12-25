package fr.saime.app.data.health

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.PackageManager.PackageInfoFlags
import android.content.pm.PackageManager.ResolveInfoFlags
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dagger.hilt.android.testing.HiltTestApplication
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Ce que Health Connect exige du manifeste, faute de quoi il refuse toute autorisation. */
@RunWith(AndroidJUnit4::class)
@Config(application = HiltTestApplication::class)
class HealthManifestTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun `chaque autorisation demandée est déclarée`() {
        val declared = context.packageManager
            .getPackageInfo(context.packageName, PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()))
            .requestedPermissions.orEmpty().toSet()

        assertEquals(emptyList(), HealthReadPermission.entries.map { it.androidName } - declared)
    }

    @Test
    fun `l'explication s'ouvre depuis Health Connect, et de là seulement`() {
        val intent = Intent("android.intent.action.VIEW_PERMISSION_USAGE")
            .addCategory("android.intent.category.HEALTH_PERMISSIONS")
            .setPackage(context.packageName)

        val activity = context.packageManager.queryIntentActivities(intent, ResolveInfoFlags.of(0)).single().activityInfo

        assertTrue(activity.exported)
        assertEquals("android.permission.START_VIEW_PERMISSION_USAGE", activity.permission)
        assertEquals("fr.saime.app.ui.health.HealthRationaleActivity", activity.targetActivity)
    }
}
