package fr.saime.app.screentime

import android.app.AlarmManager
import android.app.Application
import android.app.NotificationManager
import android.app.Service
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import fr.saime.app.data.usage.NoUsageAccess
import fr.saime.app.notif.FirstUnlockSource
import fr.saime.app.notif.NotificationChannels
import fr.saime.app.notif.WakeUpReceiver
import fr.saime.domain.repo.SettingsRepository
import fr.saime.domain.usecase.RefreshDay
import java.util.Optional
import javax.inject.Inject
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

/** Le cycle de vie du service, sur le vrai graphe Hilt. Ce qu'il fait de ses journées est dans [LiveWatcherTest]. */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
@Config(application = HiltTestApplication::class)
class WatchServiceTest {
    @get:Rule
    val hilt = HiltAndroidRule(this)

    @get:Rule
    val noUsageAccess = NoUsageAccess()

    @Inject lateinit var refreshDay: RefreshDay
    @Inject lateinit var settings: SettingsRepository
    @Inject lateinit var starter: WatchStarter
    @Inject lateinit var channels: NotificationChannels
    @Inject lateinit var firstUnlock: Optional<FirstUnlockSource>

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val manager = app.getSystemService(NotificationManager::class.java)

    @Before
    fun inject() {
        hilt.inject()
        channels.create()
    }

    private fun setUp(onboardingDone: Boolean = true, liveWatch: Boolean = true) = runBlocking {
        settings.update {
            it.copy(onboardingDone = onboardingDone, notifications = it.notifications.copy(liveWatch = liveWatch))
        }
        refreshDay()
    }

    private fun startedService(): String? = shadowOf(app).nextStartedService?.component?.className

    private fun await(what: String, condition: () -> Boolean) {
        repeat(500) {
            ShadowLooper.idleMainLooper()
            if (condition()) return
            Thread.sleep(20)
        }
        throw AssertionError("Toujours pas après 10 s : $what")
    }

    private fun title(): String? = manager.activeNotifications.find { it.id == WatchNotifications.STATUS_ID }
        ?.notification?.extras?.getCharSequence("android.title")?.toString()

    @Test
    fun `un rafraîchissement lance le service, sauf veille coupée ou accueil pas terminé`() {
        setUp(onboardingDone = false)
        assertNull(startedService())
        setUp(liveWatch = false)
        assertNull(startedService())
        setUp()
        assertEquals(WatchService::class.java.name, startedService())
    }

    @Test
    fun `le démarrage du téléphone lance le service`() {
        setUp()
        startedService()
        app.sendBroadcast(
            Intent(Intent.ACTION_BOOT_COMPLETED).setComponent(ComponentName(app, WakeUpReceiver::class.java)),
        )
        await("service demandé") { startedService() == WatchService::class.java.name }
    }

    @Test
    fun `tué, le service est relancé par l'alarme de garde, tant que la veille est active`() {
        setUp()
        startedService()
        starter.running = true
        fireGuard()
        assertNull(startedService(), "il tourne déjà")

        // Un processus neuf repart de zéro.
        starter.running = false
        fireGuard()
        await("service relancé") { startedService() == WatchService::class.java.name }

        runBlocking { settings.update { it.copy(notifications = it.notifications.copy(liveWatch = false)) } }
        val last = assertNotNull(guard()).operation
        app.getSystemService(AlarmManager::class.java).cancel(assertNotNull(last))
        runBlocking { starter.ensureRunning(WatchStarter.GUARD_EVERY) }
        assertNull(guard())
        assertNull(startedService())
    }

    private fun guard() = shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms.find { alarm ->
        alarm.operation?.let { shadowOf(it).savedIntent.component?.className } == WatchGuardReceiver::class.java.name
    }

    /** Déclenche l'alarme et attend qu'elle ait posé la suivante. */
    private fun fireGuard() {
        val alarm = assertNotNull(guard())
        assertEquals(AlarmManager.RTC, alarm.type, "l'alarme ne doit pas réveiller le téléphone")
        Thread.sleep(5)
        assertNotNull(alarm.operation).send()
        await("alarme suivante") { guard()?.let { it.triggerAtMs > alarm.triggerAtMs } == true }
    }

    @Test
    fun `le service montre la journée et s'arrête quand la veille est coupée`() {
        setUp()
        startedService()
        val controller = Robolectric.buildService(WatchService::class.java).create()
        assertEquals(Service.START_STICKY, controller.get().onStartCommand(Intent(), 0, 1))
        assertTrue(starter.running)
        await("résumé du jour") { title()?.startsWith("Aujourd'hui ") == true }

        // Déjà lancé : un rafraîchissement ne redemande rien.
        runBlocking { refreshDay() }
        assertNull(startedService())

        runBlocking { settings.update { it.copy(notifications = it.notifications.copy(liveWatch = false)) } }
        await("service arrêté") { shadowOf(controller.get()).isStoppedBySelf }
        assertFalse(starter.running)
        assertNull(title())
        controller.destroy()
    }

    @Test
    fun `le manifeste déclare le type du service et sa raison`() {
        val info = app.packageManager.getServiceInfo(
            ComponentName(app, WatchService::class.java),
            PackageManager.ComponentInfoFlags.of(0),
        )
        assertEquals(ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE, info.foregroundServiceType)
        assertFalse(info.exported)
    }

    @Test
    fun `le planificateur reçoit l'heure du premier déverrouillage`() {
        assertIs<WatchMemory>(assertNotNull(firstUnlock.orElse(null)))
    }
}
