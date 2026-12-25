package fr.saime.app.data.usage

import android.app.Application
import android.app.usage.UsageEvents.Event
import android.app.usage.UsageStatsManager
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.ResolveInfo
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowUsageStatsManager.EventBuilder

/** La traduction entre Android et le domaine. Le comportement réel du téléphone se vérifie avec l'action `USAGE`. */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class AndroidUsageTest {
    private fun add(at: String, type: Int, app: String) {
        shadowOf(context().getSystemService(UsageStatsManager::class.java)).addEvent(
            EventBuilder.buildEvent().setTimeStamp(instant(at).toEpochMilli()).setEventType(type)
                .setPackage(app).setClass("Main").build(),
        )
    }

    /** Sous Android 14, la requête filtrée n'existe pas : c'est l'application qui trie. */
    @Test
    @Config(sdk = [34])
    fun `le journal ne garde que les événements utiles des applications demandées`() = runTest {
        add("2026-12-25T10:00", Event.ACTIVITY_RESUMED, INSTA)
        add("2026-12-25T10:01", Event.USER_INTERACTION, INSTA)
        add("2026-12-25T10:02", Event.ACTIVITY_RESUMED, CHROME)
        add("2026-12-25T10:03", Event.ACTIVITY_PAUSED, INSTA)
        add("2026-12-25T10:04", Event.SCREEN_NON_INTERACTIVE, "android")
        val log = AndroidUsageEventLog(context())

        assertEquals(
            listOf(resumed("2026-12-25T10:00"), paused("2026-12-25T10:03"), screenLeft("2026-12-25T10:04")),
            log.read(instant("2026-12-25T09:00"), instant("2026-12-25T11:00"), setOf(INSTA)),
        )
        assertEquals(4, log.read(instant("2026-12-25T09:00"), instant("2026-12-25T11:00"), packages = null)?.size)
    }

    @Test
    fun `les applications lançables sont triées, sans doublon ni Saime`() = runTest {
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        listOf("b.app" to "Écran", "a.app" to "Zoo", "c.app" to "eau", "b.app" to "Écran", context().packageName to "Saime")
            .forEach { (name, label) ->
                @Suppress("DEPRECATION") // Seule façon de déclarer un résultat à Robolectric.
                shadowOf(context().packageManager).addResolveInfoForIntent(launcher, resolveInfo(name, label))
            }
        val apps = InstalledApps(context())

        assertEquals(
            listOf(InstalledApp("c.app", "eau"), InstalledApp("b.app", "Écran"), InstalledApp("a.app", "Zoo")),
            apps.launchable(),
        )
        assertNull(apps.icon("absente"))
    }

    private fun resolveInfo(name: String, label: String) = ResolveInfo().apply {
        activityInfo = ActivityInfo().apply {
            packageName = name
            this.name = "Main"
            applicationInfo = ApplicationInfo().apply {
                packageName = name
                nonLocalizedLabel = label
            }
        }
    }
}
