package fr.saime.app.data.usage

import android.app.usage.UsageEvents
import android.app.usage.UsageEvents.Event
import android.app.usage.UsageEventsQuery
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import fr.saime.domain.engine.screentime.UsageEvent
import fr.saime.domain.engine.screentime.UsageEventType
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Le journal d'usage du téléphone, daté par l'horloge du téléphone et non par celle de l'application. */
fun interface UsageEventLog {
    /**
     * Les événements de [from] (compris) à [to] (exclu) : ceux de [packages], ou de toutes les applications si
     * `null`, et toujours les extinctions d'écran. `null` si le téléphone refuse de répondre. Sans l'accès aux
     * statistiques d'usage, la liste est vide : vérifier [UsageAccess.isGranted].
     */
    suspend fun read(from: Instant, to: Instant, packages: Set<String>?): List<UsageEvent>?
}

class AndroidUsageEventLog @Inject constructor(@ApplicationContext context: Context) : UsageEventLog {
    private val manager = context.getSystemService(UsageStatsManager::class.java)

    override suspend fun read(from: Instant, to: Instant, packages: Set<String>?): List<UsageEvent>? =
        withContext(Dispatchers.IO) {
            query(from.toEpochMilli(), to.toEpochMilli(), packages)?.toList()
                ?.filter { packages == null || it.type == UsageEventType.SCREEN_LEFT || it.packageName in packages }
        }

    /** Filtrer côté système évite de recopier des milliers d'événements ; possible depuis Android 15. */
    private fun query(from: Long, to: Long, packages: Set<String>?): UsageEvents? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return manager.queryEvents(from, to)
        val query = UsageEventsQuery.Builder(from, to).setEventTypes(*TYPES.keys.toIntArray())
        if (packages != null) query.setPackageNames(*packages.toTypedArray(), DEVICE_PACKAGE)
        return manager.queryEvents(query.build())
    }

    private fun UsageEvents.toList(): List<UsageEvent> = buildList {
        val event = Event()
        while (getNextEvent(event)) {
            val type = TYPES[event.eventType] ?: continue
            val at = Instant.ofEpochMilli(event.timeStamp)
            add(
                if (type == UsageEventType.SCREEN_LEFT) UsageEvent(at, type)
                else UsageEvent(at, type, event.packageName.orEmpty(), event.className.orEmpty()),
            )
        }
    }

    private companion object {
        /** Paquet au nom duquel Android note les événements du téléphone lui-même. */
        const val DEVICE_PACKAGE = "android"

        val TYPES = mapOf(
            Event.ACTIVITY_RESUMED to UsageEventType.RESUMED,
            Event.ACTIVITY_PAUSED to UsageEventType.PAUSED,
            Event.ACTIVITY_STOPPED to UsageEventType.STOPPED,
            Event.SCREEN_NON_INTERACTIVE to UsageEventType.SCREEN_LEFT,
            Event.KEYGUARD_SHOWN to UsageEventType.SCREEN_LEFT,
            Event.DEVICE_SHUTDOWN to UsageEventType.SCREEN_LEFT,
        )
    }
}
