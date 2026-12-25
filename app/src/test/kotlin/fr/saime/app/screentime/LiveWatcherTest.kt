package fr.saime.app.screentime

import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.saime.app.data.usage.CHROME
import fr.saime.app.data.usage.FakeUsageEventLog
import fr.saime.app.data.usage.ForegroundAppProbe
import fr.saime.app.data.usage.INSTA
import fr.saime.app.data.usage.UsageAccess
import fr.saime.app.data.usage.UsageSource
import fr.saime.app.data.usage.context
import fr.saime.app.data.usage.instant
import fr.saime.app.data.usage.setUsageAccess
import fr.saime.app.notif.NotificationAccess
import fr.saime.app.notif.NotificationChannels
import fr.saime.app.sync.DaySync
import fr.saime.app.sync.TodayStateHolder
import fr.saime.domain.engine.screentime.UsageEvent
import fr.saime.domain.engine.screentime.UsageEventType
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalStatus
import fr.saime.domain.model.Settings
import fr.saime.domain.repo.InMemoryDayRepository
import fr.saime.domain.repo.InMemoryEntryRepository
import fr.saime.domain.repo.InMemoryPlayerRepository
import fr.saime.domain.repo.InMemorySettingsRepository
import fr.saime.domain.source.DayListener
import fr.saime.domain.time.Clock
import fr.saime.domain.time.FixedClock.Companion.PARIS
import fr.saime.domain.usecase.RefreshDay
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Des journées entières en temps virtuel : vrais moteurs et vraie sonde, sur un journal d'usage écrit à la main. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class LiveWatcherTest {
    private val manager = context().getSystemService(NotificationManager::class.java)

    private inner class Phone(private val scope: TestScope, start: String) {
        private val origin = instant(start)
        val clock = object : Clock {
            override fun now(): Instant = origin.plusMillis(scope.currentTime)
            override fun zone() = PARIS
        }
        val log = FakeUsageEventLog()
        val settings = InMemorySettingsRepository(Settings(onboardingDone = true, startDate = clock.today()))
        val screen = Channel<ScreenEvent>(Channel.UNLIMITED)
        val memory = WatchMemory(context())
        val stats = WatchStats(clock)
        var refreshes = 0
        private val entries = InMemoryEntryRepository()
        private val access = UsageAccess(context())
        val refreshDay = RefreshDay(
            clock, settings, entries, InMemoryDayRepository(), InMemoryPlayerRepository(),
            sources = setOf(UsageSource(access, log, settings, entries, clock)),
            listeners = setOf(DayListener { _, _ -> refreshes++ }),
        )

        init {
            context().setUsageAccess(granted = true)
            NotificationChannels(context()).create()
        }

        fun watch() = scope.backgroundScope.launch { newWatcher().run() }.also { scope.runCurrent() }

        private fun newWatcher() = LiveWatcher(
            clock, { screen.receiveAsFlow() }, ForegroundAppProbe(access, log, clock), DaySync(refreshDay),
            TodayStateHolder(refreshDay), settings, entries, memory, NotificationAccess(context()),
            WatchNotifications(context(), clock), stats,
        )

        fun send(event: ScreenEvent) {
            screen.trySend(event)
            scope.runCurrent()
        }

        fun open(app: String) = add(UsageEventType.RESUMED, app)

        fun close(app: String) = add(UsageEventType.PAUSED, app)

        private fun add(type: UsageEventType, app: String) {
            log.events = log.events!! + UsageEvent(clock.now(), type, app, "Main")
        }

        fun wait(duration: kotlin.time.Duration) {
            scope.advanceTimeBy(duration)
            scope.runCurrent()
        }
    }

    private fun shown(id: Int): Notification? = manager.activeNotifications.find { it.id == id }?.notification
    private val Notification.title get() = extras.getCharSequence(Notification.EXTRA_TITLE).toString()
    private fun status() = assertNotNull(shown(WatchNotifications.STATUS_ID)).title
    private fun statusText() =
        assertNotNull(shown(WatchNotifications.STATUS_ID)).extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
            ?.replace('\u00A0', ' ')
    private fun alert() = shown(WatchNotifications.ALERT_ID)?.title

    @Test
    fun `une visite trop longue, du compte à rebours à la dernière relance`() = runTest {
        val phone = Phone(this, "2026-12-25T18:00")
        phone.watch()
        phone.send(ScreenEvent.ON)
        assertEquals("Aujourd'hui 1/7", status())
        assertEquals("💧 0 / 2 L", statusText())

        phone.open(INSTA)
        phone.wait(2.seconds)
        assertEquals("Instagram : 15 min restantes", status())
        val countdown = assertNotNull(shown(WatchNotifications.STATUS_ID))
        assertTrue(countdown.extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN))
        assertEquals("watch", countdown.channelId)

        val alerts = mutableListOf<Pair<String, Long>>()
        repeat(60 * 60) {
            phone.wait(1.seconds)
            alert()?.takeIf { it != alerts.lastOrNull()?.first }?.let { alerts += it to currentTime / 1_000 }
        }
        assertEquals(
            listOf(
                "Instagram : plus que 5 min",
                "Instagram : limite atteinte",
                "Instagram : 5 min de trop",
                "Toujours sur Instagram",
                "Instagram : 15 min de trop",
            ),
            alerts.map { it.first },
        )
        // Au plus une sonde de retard.
        listOf(10, 15, 20, 25, 30).zip(alerts).forEach { (minute, alert) ->
            assertTrue(alert.second in minute * 60L..minute * 60L + 4, "$alert")
        }
        assertEquals("screen_live", shown(WatchNotifications.ALERT_ID)?.channelId)
        assertEquals("Instagram : limite dépassée de 45 min", status())
        val goal = phone.refreshDay.latest.value!!.today.goals.single { it.goal == GoalId.SCREEN_TIME }
        assertEquals(GoalStatus.MISSED, goal.status)
    }

    @Test
    fun `quitter l'application rend le résumé, y revenir reprend le compte sans répéter l'alerte`() = runTest {
        val phone = Phone(this, "2026-12-25T18:00")
        phone.watch()
        phone.send(ScreenEvent.ON)
        phone.open(INSTA)
        phone.wait(11.minutes)
        assertEquals("Instagram : plus que 5 min", alert())

        phone.close(INSTA)
        phone.open(CHROME)
        phone.wait(2.seconds)
        assertEquals("Aujourd'hui 1/7", status())
        assertNull(alert())

        phone.wait(30.minutes)
        phone.close(CHROME)
        phone.open(INSTA)
        phone.wait(4.seconds)
        assertEquals("Instagram : 4 min restantes", status())
        assertNull(alert())

        // Un processus relancé n'a plus rien en mémoire vive, mais se souvient de l'alerte.
        assertNotNull(phone.memory.lastAlert(LocalDate.of(2026, 12, 25), phone.settings.get().trackedApps.single()))
    }

    @Test
    fun `écran éteint, aucune sonde`() = runTest {
        val phone = Phone(this, "2026-12-25T18:00")
        phone.watch()
        phone.send(ScreenEvent.ON)
        phone.open(INSTA)
        phone.wait(1.minutes)

        phone.log.events = phone.log.events!! + UsageEvent(phone.clock.now(), UsageEventType.SCREEN_LEFT)
        phone.send(ScreenEvent.OFF)
        assertEquals("Aujourd'hui 1/7", status())
        val reads = phone.log.reads.size
        val probes = phone.stats[WatchEvent.PROBE]
        assertTrue(probes.count in 30..32, "$probes")
        phone.wait(120.minutes)
        assertEquals(reads, phone.log.reads.size)
        assertEquals(probes, phone.stats[WatchEvent.PROBE])

        phone.send(ScreenEvent.ON)
        phone.wait(10.seconds)
        assertTrue(phone.log.reads.size > reads)
    }

    @Test
    fun `sans rien d'ouvert, la veille ne rafraîchit qu'au changement de jour`() = runTest {
        val phone = Phone(this, "2026-12-25T23:30")
        phone.watch()
        phone.send(ScreenEvent.ON)
        phone.wait(29.minutes)
        assertEquals(1, phone.refreshes)
        phone.wait(5.minutes)
        assertEquals(2, phone.refreshes)
        assertEquals(LocalDate.of(2026, 12, 26), phone.refreshDay.latest.value!!.today.date)
    }

    @Test
    fun `passé minuit, une visite en cours repart de zéro`() = runTest {
        val phone = Phone(this, "2026-12-25T23:50")
        phone.watch()
        phone.send(ScreenEvent.ON)
        phone.open(INSTA)
        phone.wait(9.minutes)
        assertEquals("Instagram : 6 min restantes", status())
        phone.wait(2.minutes)
        assertEquals("Instagram : 14 min restantes", status())
    }

    @Test
    fun `la notification permanente suit un rafraîchissement venu d'ailleurs, écran éteint compris`() = runTest {
        val phone = Phone(this, "2026-12-25T18:00")
        phone.watch()
        phone.send(ScreenEvent.OFF)
        phone.settings.update { it.copy(enabledGoals = it.enabledGoals - GoalId.WATER) }
        phone.refreshDay()
        runCurrent()
        assertEquals("Aujourd'hui 1/6", status())
    }

    @Test
    fun `le premier déverrouillage après le lever est noté une fois et rafraîchit la journée`() = runTest {
        val phone = Phone(this, "2026-12-25T07:00")
        phone.watch()
        phone.send(ScreenEvent.ON)
        phone.send(ScreenEvent.UNLOCKED)
        assertNull(phone.memory.firstUnlockAt())

        phone.wait(40.minutes)
        val before = phone.refreshes
        phone.send(ScreenEvent.UNLOCKED)
        assertEquals(Duration.ZERO, Duration.between(phone.memory.firstUnlockAt(), phone.clock.now()).abs())
        assertEquals(before + 1, phone.refreshes)

        phone.wait(5.minutes)
        phone.send(ScreenEvent.UNLOCKED)
        assertEquals(before + 1, phone.refreshes)
    }

    @Test
    fun `sans autorisation de notifier, l'alerte n'est pas comptée comme envoyée`() = runTest {
        val phone = Phone(this, "2026-12-25T18:00")
        shadowOf(manager).setNotificationsEnabled(false)
        phone.watch()
        phone.send(ScreenEvent.ON)
        phone.open(INSTA)
        phone.wait(12.minutes)
        assertNull(phone.memory.lastAlert(phone.clock.today(), phone.settings.get().trackedApps.single()))
        assertFalse(phone.refreshes > 3, "${phone.refreshes} rafraîchissements")
    }
}
