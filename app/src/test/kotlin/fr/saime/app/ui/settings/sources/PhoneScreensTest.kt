package fr.saime.app.ui.settings.sources

import android.app.Activity
import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.provider.Settings
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlin.test.BeforeTest
import kotlin.test.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class PhoneScreensTest {
    private val activity = Robolectric.buildActivity(Activity::class.java).setup().get()

    @BeforeTest
    fun `refuser les écrans absents`() = shadowOf(activity.application).checkActivities(true)

    private fun install(action: String, scheme: String? = null) {
        val packages = shadowOf(activity.packageManager)
        val screen = ComponentName("systeme", action)
        packages.addActivityIfNotPresent(screen)
        packages.addIntentFilterForActivity(
            screen,
            IntentFilter(action).apply {
                addCategory(Intent.CATEGORY_DEFAULT)
                scheme?.let(::addDataScheme)
            },
        )
    }

    private fun opened() = shadowOf(activity).nextStartedActivity

    @Test
    fun `l'écran de HyperOS s'il existe, sinon la fiche de Saime`() {
        install(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package")
        PhoneScreens.openAutostart(activity)
        val fallback = opened()
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, fallback.action)
        assertEquals("package:${activity.packageName}", fallback.dataString)

        install("miui.intent.action.OP_AUTO_START")
        PhoneScreens.openAutostart(activity)
        assertEquals("miui.intent.action.OP_AUTO_START", opened().action)
    }

    @Test
    fun `aucun écran disponible ne fait pas planter la page`() {
        PhoneScreens.openBattery(activity)
        PhoneScreens.openExactAlarms(activity)
        assertEquals(null, opened())
    }
}
