package fr.saime.app.focus

import android.app.AlarmManager
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import android.os.Bundle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cash.turbine.test
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import fr.saime.app.debug.DebugActions
import fr.saime.app.debug.DebugClock
import fr.saime.domain.engine.focus.FocusAction
import fr.saime.domain.engine.focus.FocusPhase
import fr.saime.domain.engine.focus.completedCount
import fr.saime.domain.model.FocusSegmentKind
import fr.saime.domain.model.FocusSettings
import fr.saime.domain.model.FocusTimer
import fr.saime.domain.repo.FocusRepository
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

/** Le minuteur de bout en bout, hors de l'écran : vrai graphe Hilt, récepteurs du manifeste, alarmes et volet. */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
@Config(application = HiltTestApplication::class, qualifiers = "fr-rFR")
class FocusCenterTest {
    @get:Rule
    val hilt = HiltAndroidRule(this)

    @Inject lateinit var debug: DebugActions
    @Inject lateinit var clock: DebugClock
    @Inject lateinit var center: FocusCenter
    @Inject lateinit var focus: FocusRepository

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val manager = app.getSystemService(NotificationManager::class.java)
    private val alarmManager = app.getSystemService(AlarmManager::class.java)

    @Before
    fun reset() {
        hilt.inject()
        run("RESET")
        time("10:00")
        manager.cancelAll()
    }

    private fun run(action: String, vararg extras: Pair<String, String>) = runBlocking {
        val outcome = debug.run(action, Bundle().apply { extras.forEach { (key, value) -> putString(key, value) } })
        assertTrue(outcome.success, outcome.text)
    }

    private fun time(time: String) = run("SET_TIME", "at" to "2026-12-25T$time")
    private fun act(action: FocusAction) = runBlocking { center.perform(action) }
    private fun edit(transform: (FocusSettings) -> FocusSettings) = runBlocking { center.edit(transform) }
    private fun timer() = runBlocking { focus.getTimer() }

    private fun shown(id: Int): Notification? = manager.activeNotifications.find { it.id == id }?.notification
    private val progress get() = shown(FocusNotifications.PROGRESS_ID)
    private val end get() = shown(FocusNotifications.END_ID)
    private val Notification.title get() = extras.getCharSequence(Notification.EXTRA_TITLE).toString()
    private val Notification.text get() = extras.getCharSequence(Notification.EXTRA_TEXT).toString()

    private fun alarm() = shadowOf(alarmManager).scheduledAlarms.find { alarm ->
        alarm.operation?.let { shadowOf(it).savedIntent.component?.className } == FocusWakeUpReceiver::class.java.name
    }

    /** L'alarme sonne : le système livre son intention au récepteur du manifeste. */
    private fun ring() = app.sendBroadcast(Intent(app, FocusWakeUpReceiver::class.java))

    private fun await(what: String, condition: () -> Boolean) {
        repeat(500) {
            ShadowLooper.idleMainLooper()
            if (condition()) return
            Thread.sleep(20)
        }
        throw AssertionError("Toujours pas après 10 s : $what")
    }

    @Test
    fun `démarrer pose l'alarme de fin et un compte à rebours silencieux`() {
        act(FocusAction.START)
        val shown = assertNotNull(progress)
        assertEquals("Focus 1 sur 4", shown.title)
        assertEquals("Fin à 10\u00A0h\u00A025", shown.text)
        assertTrue(shown.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
        assertTrue(shown.extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN))
        val expected = Instant.now() + Duration.ofMinutes(25)
        listOf(shown.`when`, assertNotNull(alarm()).triggerAtMs).forEach {
            assertTrue(Duration.between(expected, Instant.ofEpochMilli(it)).abs() < Duration.ofSeconds(5), "$it")
        }
        assertNull(end)
    }

    @Test
    fun `suspendre retire l'alarme, reprendre la repose, arrêter retire tout`() {
        act(FocusAction.START)
        act(FocusAction.PAUSE)
        assertNull(alarm())
        assertEquals("Focus suspendu", assertNotNull(progress).title)
        act(FocusAction.RESUME)
        assertNotNull(alarm())
        act(FocusAction.STOP)
        assertNull(alarm())
        assertNull(progress)
        assertEquals(0, runBlocking { focus.getSessions(clock.today()..clock.today()) }.completedCount)
    }

    @Test
    fun `à la fin d'un focus, l'alarme l'annonce une fois et la pause s'enchaîne`() {
        act(FocusAction.START)
        time("10:25:02")
        ring()
        await("fin annoncée") { end != null }
        val shown = assertNotNull(end)
        assertEquals("Focus 1 terminé", shown.title)
        assertEquals("En cours\u00A0: pause courte, 5\u00A0min", shown.text)
        assertEquals("focus", shown.channelId)
        await("pause en cours") { progress?.title == "Pause courte" }
        assertNotNull(alarm())
        assertEquals(1, runBlocking { focus.getSessions(clock.today()..clock.today()) }.completedCount)
        manager.cancel(FocusNotifications.END_ID)
        runBlocking { center.sync() }
        assertNull(end)
    }

    @Test
    fun `quand le suivant attend, le bouton de l'annonce le démarre et la retire`() {
        edit { it.copy(autoStartBreak = false) }
        act(FocusAction.START)
        time("10:25:02")
        runBlocking { center.sync() }
        assertNull(progress)
        val shown = assertNotNull(end)
        assertEquals("À démarrer\u00A0: pause courte, 5\u00A0min", shown.text)
        val button = shown.actions.single()
        assertEquals("Démarrer la pause courte", button.title)

        button.actionIntent.send()
        await("pause démarrée") { timer() is FocusTimer.Running }
        await("annonce retirée") { end == null }
        assertEquals(FocusSegmentKind.SHORT_BREAK, assertIs<FocusTimer.Running>(timer()).segment.step.kind)
    }

    @Test
    fun `le son et la vibration suivent les réglages`() {
        fun announced(sound: Boolean, vibration: Boolean): Notification {
            act(FocusAction.STOP)
            time("10:00")
            edit { it.copy(endSound = sound, endVibration = vibration) }
            act(FocusAction.START)
            time("10:25:02")
            runBlocking { center.sync() }
            return assertNotNull(end)
        }
        with(manager) {
            val both = getNotificationChannel(announced(sound = true, vibration = true).channelId)
            assertTrue(both.sound != null && both.shouldVibrate())
            val sound = getNotificationChannel(announced(sound = true, vibration = false).channelId)
            assertTrue(sound.sound != null && !sound.shouldVibrate())
            val vibration = getNotificationChannel(announced(sound = false, vibration = true).channelId)
            assertTrue(vibration.sound == null && vibration.shouldVibrate())
        }
        // Ni l'un ni l'autre : la notification arrive sans bruit, comme membre muet de son groupe.
        val silent = announced(sound = false, vibration = false)
        assertEquals(Notification.GROUP_ALERT_SUMMARY, silent.groupAlertBehavior)
    }

    @Test
    fun `l'alarme et le compte à rebours reviennent après un redémarrage ou un changement d'heure`() {
        act(FocusAction.START)
        for (event in listOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIME_CHANGED)) {
            assertNotNull(alarm()).operation?.let(alarmManager::cancel)
            manager.cancelAll()
            app.sendBroadcast(Intent(event).setPackage(app.packageName))
            await("alarme reposée après $event") { alarm() != null }
            await("notification reposée après $event") { progress != null }
        }
    }

    @Test
    fun `un rafraîchissement de la journée rattrape une alarme perdue`() {
        act(FocusAction.START)
        time("10:26")
        run("REFRESH")
        assertEquals("Focus 1 terminé", assertNotNull(end).title)
    }

    @Test
    fun `une fin ancienne s'enregistre sans rien annoncer`() {
        edit { it.copy(autoStartBreak = false) }
        act(FocusAction.START)
        time("12:00")
        runBlocking { center.sync() }
        assertNull(end)
        assertIs<FocusTimer.Waiting>(timer())
    }

    @Test
    fun `l'état affiché suit les secondes et enregistre la fin lui-même`() = runBlocking {
        run("FOCUS", "do" to "start", "seconds" to "2")
        center.status.test {
            assertEquals(FocusPhase.RUNNING, awaitItem().phase)
            while (true) {
                val status = awaitItem()
                if (status.step?.kind == FocusSegmentKind.SHORT_BREAK) break
            }
            cancelAndIgnoreRemainingEvents()
        }
        await("focus noté") {
            runBlocking { focus.getSessions(clock.today()..clock.today()) }.completedCount == 1
        }
    }
}
