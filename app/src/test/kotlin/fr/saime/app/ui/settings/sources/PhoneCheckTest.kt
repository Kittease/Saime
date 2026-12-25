package fr.saime.app.ui.settings.sources

import android.app.AppOpsManager
import android.app.Application
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInfo
import android.os.PowerManager
import android.os.Process
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.saime.app.data.health.FakeHealthConnect
import fr.saime.app.data.health.HealthAvailability
import fr.saime.app.data.health.HealthModule
import fr.saime.app.data.health.HealthReadPermission
import fr.saime.app.data.health.StepsSource
import fr.saime.app.data.usage.UsageAccess
import fr.saime.app.data.usage.UsageSource
import fr.saime.app.notif.NotificationAccess
import fr.saime.app.notif.NotificationChannels
import fr.saime.app.notif.SaimeChannel
import fr.saime.app.screentime.WatchStarter
import fr.saime.app.screentime.WatchStats
import fr.saime.domain.engine.checkup.CheckIssue
import fr.saime.domain.engine.checkup.CheckItem
import fr.saime.domain.engine.checkup.WatchAppLink
import fr.saime.domain.model.Entry
import fr.saime.domain.model.EntrySource
import fr.saime.domain.model.GoalId
import fr.saime.domain.repo.InMemoryEntryRepository
import fr.saime.domain.repo.InMemorySettingsRepository
import fr.saime.domain.source.SourceResult
import fr.saime.domain.time.FixedClock
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** La date est passée : Health Connect refuse une mesure postérieure à l'heure réelle. */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class PhoneCheckTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val clock = FixedClock("2026-12-23T15:00")
    private val health = FakeHealthConnect()
    private val entries = InMemoryEntryRepository()
    private val settings = InMemorySettingsRepository()
    private val watch = WatchStarter(context, settings, NotificationAccess(context), WatchStats(clock))
    private val phone = PhoneCheck(
        context,
        health.connect,
        UsageAccess(context),
        NotificationAccess(context),
        entries,
        settings,
        watch,
        clock,
    )

    private suspend fun read(vararg sources: Pair<String, SourceResult>) = phone.read(mapOf(*sources))

    private fun installMiFitness(vararg permissions: String) {
        val packages = shadowOf(context.packageManager)
        packages.installPackage(
            PackageInfo().apply {
                packageName = HealthModule.MI_FITNESS
                requestedPermissions = arrayOf(*permissions)
                requestedPermissionsFlags = IntArray(permissions.size) { PackageInfo.REQUESTED_PERMISSION_GRANTED }
            },
        )
        val launcher = ComponentName(HealthModule.MI_FITNESS, "Main")
        packages.addActivityIfNotPresent(launcher)
        packages.addIntentFilterForActivity(
            launcher,
            IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) },
        )
    }

    @Test
    fun `chaque accès du téléphone est lu séparément`() = runTest {
        val ops = shadowOf(context.getSystemService(AppOpsManager::class.java))
        val notifications = shadowOf(context.getSystemService(NotificationManager::class.java))
        val power = shadowOf(context.getSystemService(PowerManager::class.java))
        health.granted = setOf(HealthReadPermission.SLEEP)
        ops.setMode(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName,
            AppOpsManager.MODE_IGNORED,
        )
        notifications.setNotificationsEnabled(false)
        power.setIgnoringBatteryOptimizations(context.packageName, false)
        val before = read().granted
        assertTrue(CheckItem.SLEEP in before)
        listOf(
            CheckItem.STEPS,
            CheckItem.HEALTH_BACKGROUND,
            CheckItem.USAGE_STATS,
            CheckItem.NOTIFICATIONS,
            CheckItem.BATTERY,
        ).forEach { assertFalse(it in before, "$it") }

        health.granted = HealthReadPermission.entries.toSet()
        ops.setMode(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName,
            AppOpsManager.MODE_ALLOWED,
        )
        notifications.setNotificationsEnabled(true)
        power.setIgnoringBatteryOptimizations(context.packageName, true)
        val after = read().granted
        val expected = CheckItem.HEALTH + CheckItem.USAGE_STATS + CheckItem.NOTIFICATIONS + CheckItem.BATTERY
        assertTrue(after.containsAll(expected), "$after")
        assertFalse(CheckItem.AUTOSTART in after)
    }

    @Test
    fun `l'heure d'une mesure et celle de son arrivée sont distinctes`() = runTest {
        health.addSleep("2026-12-22T23:00", "2026-12-23T07:00")
        health.addSteps(900, "2026-12-23T09:00", "2026-12-23T09:30", receivedAt = "2026-12-23T11:15")
        val facts = read()
        assertEquals(FakeHealthConnect.instant("2026-12-23T09:30"), facts.lastData[CheckItem.STEPS])
        assertEquals(FakeHealthConnect.instant("2026-12-23T07:00"), facts.lastData[CheckItem.SLEEP])
        assertNull(facts.lastData[CheckItem.EXERCISE])
        assertEquals(FakeHealthConnect.instant("2026-12-23T11:15"), facts.watchReceivedAt)
    }

    @Test
    fun `les pas du téléphone ne passent pas pour ceux de la montre`() = runTest {
        health.addSteps(900, "2026-12-23T09:00", "2026-12-23T09:30", app = FakeHealthConnect.PHONE)
        val facts = read()
        assertNull(facts.watchReceivedAt)
        assertTrue(facts.watchReadable)
    }

    @Test
    fun `sans lecture possible, le silence de la montre n'est pas une réponse`() = runTest {
        health.failure = IllegalStateException("quota dépassé")
        assertFalse(read().watchReadable)
        health.failure = null
        health.granted = emptySet()
        assertFalse(read().watchReadable)
        health.availability = HealthAvailability.UPDATE_REQUIRED
        assertFalse(read().healthConnectAvailable)
    }

    @Test
    fun `des pas non additionnés se distinguent d'une autre panne`() = runTest {
        health.addSteps(900, "2026-12-23T09:00", "2026-12-23T09:30")
        health.aggregated = emptySet()
        val steps = StepsSource(health.connect, entries).refresh(listOf(clock.today()))
        val facts = read(StepsSource.ID to steps, UsageSource.ID to SourceResult.Failure("journal absent"))
        assertEquals(
            mapOf(
                CheckItem.STEPS to CheckIssue.STEPS_NOT_COUNTED,
                CheckItem.USAGE_STATS to CheckIssue.READ_FAILED,
            ),
            facts.failures,
        )
    }

    @Test
    fun `la dernière mesure du temps d'écran ignore les valeurs forcées`() = runTest {
        val measured = FakeHealthConnect.instant("2026-12-23T14:00")
        val screenTime = Entry(
            goal = GoalId.SCREEN_TIME,
            date = clock.today(),
            at = measured,
            value = 12.0,
            source = EntrySource.USAGE_STATS,
            key = "app",
        )
        entries.put(screenTime)
        entries.put(screenTime.copy(at = clock.now(), source = EntrySource.DEBUG))
        assertEquals(measured, read().lastData[CheckItem.USAGE_STATS])
    }

    @Test
    fun `Mi Fitness est relié s'il peut écrire les trois types de mesure`() = runTest {
        assertEquals(WatchAppLink.NOT_INSTALLED, read().watchApp)
        val steps = HealthPermission.getWritePermission(StepsRecord::class)
        val sleep = HealthPermission.getWritePermission(SleepSessionRecord::class)
        installMiFitness(steps, sleep)
        assertEquals(WatchAppLink.NOT_CONNECTED, read().watchApp)
        installMiFitness(steps, sleep, HealthPermission.getWritePermission(ExerciseSessionRecord::class))
        assertEquals(WatchAppLink.CONNECTED, read().watchApp)
    }

    @Test
    fun `une catégorie coupée se voit, sauf celle de la notification permanente`() = runTest {
        NotificationChannels(context).create()
        assertFalse(read().channelMuted)
        mute(SaimeChannel.WATCH)
        assertFalse(read().channelMuted)
        mute(SaimeChannel.STREAK)
        assertTrue(read().channelMuted)
    }

    @Test
    fun `le service de veille se lit en direct, sauf si l'utilisateur l'a coupé`() = runTest {
        settings.update { it.copy(onboardingDone = true) }
        assertTrue(read().liveWatchOn)
        assertFalse(read().liveWatchRunning)
        watch.running = true
        assertTrue(read().liveWatchRunning)
        settings.update { it.copy(notifications = it.notifications.copy(liveWatch = false)) }
        assertFalse(read().liveWatchOn)
    }

    private fun mute(channel: SaimeChannel) {
        context.getSystemService(NotificationManager::class.java)
            .getNotificationChannel(channel.id).importance = NotificationManager.IMPORTANCE_NONE
    }
}
