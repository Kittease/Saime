package fr.saime.app.notif

import android.Manifest
import android.app.NotificationManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.core.app.ActivityOptionsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import dagger.hilt.android.testing.HiltTestApplication
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** La demande d'autorisation, face à un système simulé. */
@RunWith(AndroidJUnit4::class)
@Config(application = HiltTestApplication::class)
class NotificationPermissionTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val notifications by lazy {
        shadowOf(compose.activity.getSystemService(NotificationManager::class.java))
    }
    private val requested = mutableListOf<Any?>()
    private lateinit var permission: NotificationPermission

    /** Ce que répond la boîte de dialogue, et si le système invite ensuite à expliquer la demande. */
    private var answer = { true to false }

    @Before
    fun show() {
        notifications.setNotificationsEnabled(false)
        val registry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(
                requestCode: Int,
                contract: ActivityResultContract<I, O>,
                input: I,
                options: ActivityOptionsCompat?,
            ) {
                requested += input
                val (granted, explain) = answer()
                notifications.setNotificationsEnabled(granted)
                shadowOf(compose.activity.packageManager)
                    .setShouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS, explain)
                dispatchResult(requestCode, granted)
            }
        }
        val owner = object : ActivityResultRegistryOwner {
            override val activityResultRegistry = registry
        }
        compose.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner) {
                permission = rememberNotificationPermission()
            }
        }
    }

    private fun request() {
        compose.runOnIdle { permission.request() }
        compose.waitForIdle()
    }

    private fun openedScreen() = shadowOf(compose.activity).nextStartedActivity?.action

    @Test
    fun `accordée, elle est lue aussitôt`() {
        assertFalse(permission.granted)
        request()
        assertTrue(permission.granted)
        assertEquals(listOf<Any?>(Manifest.permission.POST_NOTIFICATIONS), requested)
        assertNull(openedScreen())
    }

    @Test
    fun `un premier refus n'ouvre rien, un refus définitif ouvre les réglages`() {
        answer = { false to true }
        request()
        assertFalse(permission.granted)
        assertNull(openedScreen())

        // Deuxième refus : la boîte de dialogue vient d'apparaître, on n'insiste pas.
        answer = { false to false }
        request()
        assertNull(openedScreen())

        // Ensuite le système refuse sans rien montrer.
        request()
        assertEquals(Settings.ACTION_APP_NOTIFICATION_SETTINGS, openedScreen())
    }
}
