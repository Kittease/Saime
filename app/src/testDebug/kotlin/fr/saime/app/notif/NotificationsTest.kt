package fr.saime.app.notif

import android.app.AlarmManager
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.os.Bundle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import fr.saime.app.MainActivity
import fr.saime.app.data.usage.NoUsageAccess
import fr.saime.app.debug.DebugActions
import fr.saime.app.debug.DebugClock
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.NotificationKind
import fr.saime.domain.model.NotificationKind.ANCHOR_READING
import fr.saime.domain.model.NotificationKind.BEHIND_WATER
import fr.saime.domain.model.NotificationKind.FAREWELL
import fr.saime.domain.model.NotificationKind.STREAK_SAVER
import fr.saime.domain.model.NotificationKind.WIND_DOWN
import fr.saime.domain.model.NotificationLogEntry
import fr.saime.domain.repo.EntryRepository
import fr.saime.domain.repo.NotificationLogRepository
import fr.saime.domain.repo.PlayerRepository
import fr.saime.domain.usecase.ReadingActions
import fr.saime.domain.usecase.WaterActions
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import javax.inject.Inject
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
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

/** Les notifications de bout en bout : vrai graphe Hilt, récepteurs du manifeste, alarmes et volet de Robolectric. */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
@Config(application = HiltTestApplication::class)
class NotificationsTest {
    @get:Rule
    val hilt = HiltAndroidRule(this)

    @get:Rule
    val noUsageAccess = NoUsageAccess()

    @Inject lateinit var debug: DebugActions
    @Inject lateinit var clock: DebugClock
    @Inject lateinit var log: NotificationLogRepository
    @Inject lateinit var entries: EntryRepository
    @Inject lateinit var player: PlayerRepository
    @Inject lateinit var water: WaterActions
    @Inject lateinit var reading: ReadingActions
    @Inject lateinit var responses: NotificationResponses
    @Inject lateinit var alarm: PlannerAlarm

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val manager = app.getSystemService(NotificationManager::class.java)
    private val alarms = shadowOf(app.getSystemService(AlarmManager::class.java))

    @Before
    fun inject() = hilt.inject()

    private fun debug(action: String, vararg extras: Pair<String, String>): String = runBlocking {
        val outcome = debug.run(action, Bundle().apply { extras.forEach { (key, value) -> putString(key, value) } })
        assertTrue(outcome.success, outcome.text)
        outcome.text
    }

    /**
     * Un scénario à une heure donnée d'un mercredi, sans rien d'envoyé : `evening_danger` se charge à 21 h, quand le
     * rappel peut déjà être dû.
     */
    private fun seed(scenario: String, time: String) {
        shadowOf(manager).setNotificationsEnabled(false)
        debug("SET_TIME", "at" to "${DATE}T03:00")
        debug("SEED", "scenario" to scenario)
        debug("SET_TIME", "at" to "${DATE}T$time")
        shadowOf(manager).setNotificationsEnabled(true)
    }

    private fun journal(): List<NotificationLogEntry> = runBlocking { log.getSince(Instant.EPOCH) }

    private fun displayed(kind: NotificationKind): Notification? =
        manager.activeNotifications.find { it.tag == kind.name }?.notification

    private val Notification.text get() = extras.getCharSequence(Notification.EXTRA_TEXT).toString()

    private fun waterMl(): Double = runBlocking { entries.getDay(clock.today()) }
        .filter { it.goal == GoalId.WATER }.sumOf { it.value }

    /** Les récepteurs travaillent en tâche de fond. */
    private fun await(what: String, condition: () -> Boolean) {
        repeat(500) {
            ShadowLooper.idleMainLooper()
            if (condition()) return
            Thread.sleep(20)
        }
        throw AssertionError("Toujours pas après 10 s : $what")
    }

    @Test
    fun `l'alarme est reposée après un redémarrage, une mise à jour et un changement d'heure`() {
        seed("evening_danger", "12:00")
        val events = listOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
        )
        for (event in events) {
            alarms.scheduledAlarms.toList().forEach { alarm -> alarm.operation?.let(::cancel) }
            assertNull(ours(), "l'alarme devrait avoir disparu")

            app.sendBroadcast(Intent(event).setPackage(app.packageName))

            await("alarme reposée après $event") { ours() != null }
            val next = assertNotNull(alarm.next)
            assertTrue(next > clock.now())
            val expected = next - clock.offset
            val actual = Instant.ofEpochMilli(assertNotNull(ours()).triggerAtMs)
            assertTrue(Duration.between(expected, actual).abs() < Duration.ofSeconds(2), "$expected, $actual")
        }
    }

    private fun cancel(operation: PendingIntent) =
        app.getSystemService(AlarmManager::class.java).cancel(operation)

    private fun ours() = alarms.scheduledAlarms.find { alarm ->
        alarm.operation?.let { shadowOf(it).savedIntent.component?.className } == WakeUpReceiver::class.java.name
    }

    @Test
    fun `d'alarme en alarme, chaque notification part à son heure`() {
        seed("evening_danger", "20:40")
        debug("REFRESH")
        assertEquals(emptyList(), journal())

        // Le seul moteur est l'alarme : on avance l'horloge jusqu'à elle, puis on la déclenche.
        repeat(6) {
            val current = assertNotNull(ours())
            val due = assertNotNull(alarm.next)
            if (due.atZone(clock.zone()).toLocalDate() > clock.today()) return@repeat
            clock.setTo(due.atZone(clock.zone()).toLocalDateTime())
            assertNotNull(current.operation).send()
            await("alarme suivante") { alarm.next?.let { it > due } == true }
        }

        assertEquals(listOf(ANCHOR_READING, STREAK_SAVER, WIND_DOWN), journal().map { it.kind })
        val saver = journal()[1]
        assertTrue(saver.sentAt.atZone(clock.zone()).toLocalTime() in LocalTime.of(20, 50)..LocalTime.of(21, 15))
        val notification = assertNotNull(displayed(STREAK_SAVER))
        assertEquals("streak", notification.channelId)
        assertContains(notification.text + notification.extras.getString(Notification.EXTRA_TITLE), "2 verres")
        assertEquals(listOf("+1 verre", "Chapitre lu"), notification.actions.map { it.title })
    }

    @Test
    fun `le bouton +1 verre agit sans ouvrir l'application et met la notification à jour`() {
        seed("perfect_yesterday", "15:30")
        debug("NOTIFY", "kind" to "BEHIND_WATER")
        val before = assertNotNull(displayed(BEHIND_WATER))
        val waterBefore = waterMl()

        before.actions.single { it.title == "+1 verre" }.actionIntent.send()

        await("notification mise à jour") { displayed(BEHIND_WATER)?.text?.let { it != before.text } == true }
        assertEquals(waterBefore + 250, waterMl())
        assertNull(shadowOf(app).nextStartedActivity)
        val after = assertNotNull(displayed(BEHIND_WATER))
        assertNotEquals(0, after.flags and Notification.FLAG_ONLY_ALERT_ONCE)
        assertEquals(before.`when` / 60_000, after.`when` / 60_000)
        assertNotNull(journal().single { it.kind == BEHIND_WATER }.actedAt)
    }

    @Test
    fun `un objectif atteint retire son rappel`() {
        seed("perfect_yesterday", "15:30")
        debug("NOTIFY", "kind" to "ANCHOR_READING")
        debug("NOTIFY", "kind" to "BEHIND_WATER")

        runBlocking { reading.addChapter() }

        assertNull(displayed(ANCHOR_READING))
        assertNotNull(displayed(BEHIND_WATER))
        // Le geste a été fait dans l'application, pas avec le bouton : il compte quand même.
        assertNotNull(journal().single { it.kind == ANCHOR_READING }.actedAt)
        assertNull(journal().single { it.kind == BEHIND_WATER }.actedAt)
    }

    @Test
    fun `rien ne part pendant les heures de silence`() {
        seed("evening_danger", "23:00")
        debug("REFRESH")
        assertEquals(emptyList(), journal())
        assertEquals(0, manager.activeNotifications.size)
        assertTrue(assertNotNull(alarm.next) > clock.now())
    }

    @Test
    fun `sans autorisation, rien n'est noté au journal`() {
        seed("evening_danger", "21:30")
        shadowOf(manager).setNotificationsEnabled(false)
        debug("REFRESH")
        assertEquals(emptyList(), journal())

        shadowOf(manager).setNotificationsEnabled(true)
        debug("REFRESH")
        assertEquals(listOf(STREAK_SAVER), journal().map { it.kind })
    }

    @Test
    fun `ouvrir une notification est noté et compte comme une interaction`() {
        seed("evening_danger", "20:00")
        debug("NOTIFY", "kind" to "STREAK_SAVER")
        runBlocking { player.update { it.copy(lastOpenedAt = null) } }

        assertNotNull(displayed(STREAK_SAVER)?.contentIntent).send()

        val intent = shadowOf(app).nextStartedActivity
        assertEquals(MainActivity::class.java.name, intent.component?.className)
        assertEquals("saime://today", intent.dataString)
        responses.noteOpening(intent)
        await("ouverture notée") { journal().single().openedAt != null }
        await("interaction notée") { runBlocking { player.get().lastOpenedAt } != null }
    }

    @Test
    fun `chaque type s'affiche dans son canal, avec ses boutons et son écran`() {
        seed("perfect_yesterday", "16:00")
        val links = NotificationKind.entries.associateWith { kind ->
            debug("NOTIFY", "kind" to kind.name)
            assertNotNull(displayed(kind), kind.name).let { shadowOf(it.contentIntent).savedIntent.dataString }
        }
        assertEquals("saime://goal/WATER", links[BEHIND_WATER])
        assertEquals("saime://goal/READING", links[ANCHOR_READING])
        assertEquals("saime://recap/2027-02-01", links[NotificationKind.WEEKLY_RECAP])
        assertEquals("saime://today", links[FAREWELL])
        assertEquals("recap", displayed(NotificationKind.WEEKLY_RECAP)?.channelId)
        assertEquals("reminders", displayed(WIND_DOWN)?.channelId)
    }

    @Test
    fun `changer de données retire les notifications d'avant et n'envoie pas d'adieu`() {
        seed("perfect_yesterday", "15:30")
        debug("NOTIFY", "kind" to "BEHIND_WATER")

        debug("SEED", "scenario" to "month")

        assertTrue(FAREWELL !in journal().map { it.kind })
        val ids = journal().map { it.id }
        manager.activeNotifications.forEach { assertContains(ids, it.notification.extras.getLong(EXTRA_LOG_ID)) }
    }

    private companion object {
        /** Un mercredi. */
        const val DATE = "2027-02-03"
    }
}
