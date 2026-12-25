package fr.saime.app.ui.settings.sources

import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.PowerManager
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.request.ReadRecordsRequest
import dagger.hilt.android.qualifiers.ApplicationContext
import fr.saime.app.data.health.ExerciseSource
import fr.saime.app.data.health.HealthAvailability
import fr.saime.app.data.health.HealthConnect
import fr.saime.app.data.health.HealthModule
import fr.saime.app.data.health.HealthReadPermission
import fr.saime.app.data.health.SleepSource
import fr.saime.app.data.health.StepsNotCountedException
import fr.saime.app.data.health.StepsSource
import fr.saime.app.data.health.wholeDays
import fr.saime.app.data.usage.UsageAccess
import fr.saime.app.data.usage.UsageSource
import fr.saime.app.notif.NotificationAccess
import fr.saime.app.notif.SaimeChannel
import fr.saime.app.screentime.WatchStarter
import fr.saime.domain.engine.checkup.CheckFacts
import fr.saime.domain.engine.checkup.CheckIssue
import fr.saime.domain.engine.checkup.CheckItem
import fr.saime.domain.engine.checkup.WatchAppLink
import fr.saime.domain.engine.screentime.LiveWatchEngine
import fr.saime.domain.model.EntrySource
import fr.saime.domain.model.GoalId
import fr.saime.domain.repo.EntryRepository
import fr.saime.domain.repo.SettingsRepository
import fr.saime.domain.source.SourceResult
import fr.saime.domain.time.Clock
import java.time.Instant
import javax.inject.Inject
import kotlin.reflect.KClass

/** Lit sur le téléphone ce que la page affiche. Ne juge rien : c'est le travail de `Checkup`. */
class PhoneCheck @Inject constructor(
    @ApplicationContext private val context: Context,
    private val health: HealthConnect,
    private val usage: UsageAccess,
    private val notifications: NotificationAccess,
    private val entries: EntryRepository,
    private val settings: SettingsRepository,
    private val liveWatch: WatchStarter,
    private val clock: Clock,
) {
    /** @param sources résultat de chaque source au dernier rafraîchissement de la journée. */
    suspend fun read(sources: Map<String, SourceResult>): CheckFacts {
        val access = health.access()
        val reads = WATCH_RECORDS
            .filterKeys { HEALTH_ITEMS.getValue(it) in access.granted }
            .mapValues { (_, type) -> latest(type) }
        val records = reads.mapNotNull { (item, read) -> read.record?.let { item to it } }.toMap()
        val lastData = records.mapValues { (_, record) -> minOf(record.end, record.receivedAt) }
        return CheckFacts(
            watchApp = watchApp(),
            healthConnectAvailable = access.availability == HealthAvailability.AVAILABLE,
            granted = HEALTH_ITEMS.filterValues { it in access.granted }.keys + grantedOnPhone(),
            failures = failures(sources),
            lastData = lastUsageAt()?.let { lastData + (CheckItem.USAGE_STATS to it) } ?: lastData,
            watchReceivedAt = records.values.maxOfOrNull { it.receivedAt },
            watchReadable = reads.values.any { it.succeeded },
            channelMuted = channelMuted(),
            liveWatchOn = LiveWatchEngine.isOn(settings.get()),
            liveWatchRunning = liveWatch.running,
        )
    }

    private fun grantedOnPhone(): Set<CheckItem> = buildSet {
        if (usage.isGranted()) add(CheckItem.USAGE_STATS)
        if (notifications.canNotify()) add(CheckItem.NOTIFICATIONS)
        if (notifications.canScheduleExactAlarms()) add(CheckItem.EXACT_ALARMS)
        val power = context.getSystemService(PowerManager::class.java)
        if (power.isIgnoringBatteryOptimizations(context.packageName)) add(CheckItem.BATTERY)
    }

    /** La notification permanente se coupe sans rien perdre : seule sa catégorie ne compte pas. */
    private fun channelMuted(): Boolean {
        val manager = context.getSystemService(NotificationManager::class.java)
        return (SaimeChannel.entries - SaimeChannel.WATCH).any {
            manager.getNotificationChannel(it.id)?.importance == NotificationManager.IMPORTANCE_NONE
        }
    }

    private fun watchApp(): WatchAppLink {
        val packages = context.packageManager
        if (packages.getLaunchIntentForPackage(HealthModule.MI_FITNESS) == null) return WatchAppLink.NOT_INSTALLED
        val connected = WATCH_RECORDS.values.all { type ->
            packages.checkPermission(HealthPermission.getWritePermission(type), HealthModule.MI_FITNESS) ==
                PackageManager.PERMISSION_GRANTED
        }
        return if (connected) WatchAppLink.CONNECTED else WatchAppLink.NOT_CONNECTED
    }

    private fun failures(sources: Map<String, SourceResult>): Map<CheckItem, CheckIssue> =
        SOURCES.mapNotNull { (item, id) ->
            val failure = sources[id] as? SourceResult.Failure ?: return@mapNotNull null
            val issue = when (failure.cause) {
                is StepsNotCountedException -> CheckIssue.STEPS_NOT_COUNTED
                else -> CheckIssue.READ_FAILED
            }
            item to issue
        }.toMap()

    private suspend fun lastUsageAt(): Instant? {
        val today = clock.today()
        return entries.getRange(today.minusDays(LOOK_BACK_DAYS)..today)
            .filter { it.goal == GoalId.SCREEN_TIME && it.source == EntrySource.USAGE_STATS }
            .maxOfOrNull { it.at }
    }

    private class WatchRecord(val end: Instant, val receivedAt: Instant)

    private class WatchRead(val succeeded: Boolean, val record: WatchRecord?)

    /** Lu dans Santé Connect plutôt que dans les entrées de Saime, qui ne gardent ni les séances ni l'heure d'arrivée. */
    private suspend fun latest(type: KClass<out Record>): WatchRead {
        var found: WatchRecord? = null
        val result = health.read { client ->
            val today = clock.today()
            val record = client.readRecords(
                ReadRecordsRequest(
                    recordType = type,
                    timeRangeFilter = wholeDays(today.minusDays(LOOK_BACK_DAYS), today),
                    dataOriginFilter = health.watchOrigins,
                    ascendingOrder = false,
                    pageSize = 1,
                ),
            ).records.firstOrNull()
            found = record?.let { WatchRecord(it.end(), it.metadata.lastModifiedTime) }
            if (record == null) 0 else 1
        }
        return WatchRead(result is SourceResult.Success, found)
    }

    private fun Record.end(): Instant = when (this) {
        is StepsRecord -> endTime
        is SleepSessionRecord -> endTime
        is ExerciseSessionRecord -> endTime
        else -> error("type non géré : ${this::class}")
    }

    companion object {
        /** Santé Connect ne donne pas plus ancien. */
        const val LOOK_BACK_DAYS = 30L

        private val HEALTH_ITEMS = mapOf(
            CheckItem.STEPS to HealthReadPermission.STEPS,
            CheckItem.SLEEP to HealthReadPermission.SLEEP,
            CheckItem.EXERCISE to HealthReadPermission.EXERCISE,
            CheckItem.HEALTH_BACKGROUND to HealthReadPermission.BACKGROUND,
        )
        private val WATCH_RECORDS = mapOf(
            CheckItem.STEPS to StepsRecord::class,
            CheckItem.SLEEP to SleepSessionRecord::class,
            CheckItem.EXERCISE to ExerciseSessionRecord::class,
        )
        private val SOURCES = mapOf(
            CheckItem.STEPS to StepsSource.ID,
            CheckItem.SLEEP to SleepSource.ID,
            CheckItem.EXERCISE to ExerciseSource.ID,
            CheckItem.USAGE_STATS to UsageSource.ID,
        )
    }
}
