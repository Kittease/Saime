package fr.saime.app.data.usage

import android.os.Bundle
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoMap
import dagger.multibindings.StringKey
import fr.saime.app.debug.DebugAction
import fr.saime.domain.model.EntrySource
import fr.saime.domain.model.GoalId
import fr.saime.domain.repo.EntryRepository
import fr.saime.domain.time.Clock
import javax.inject.Inject
import kotlin.time.measureTimedValue
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/**
 * `USAGE` : l'accès, l'application au premier plan, la durée des lectures et les minutes mesurées aujourd'hui et
 * hier pour chaque application suivie. Il relit la source, sans recalculer la journée.
 */
class UsageDebugAction @Inject constructor(
    private val clock: Clock,
    private val access: UsageAccess,
    private val source: UsageSource,
    private val probe: ForegroundAppProbe,
    private val apps: InstalledApps,
    private val entries: EntryRepository,
) : DebugAction {
    override suspend fun run(extras: Bundle): String {
        val today = clock.today()
        val (foreground, probeTime) = measureTimedValue { probe.foregroundPackage() }
        val (result, sourceTime) = measureTimedValue {
            if (source.isAvailable()) source.refresh(listOf(today.minusDays(1), today)) else null
        }
        val (launchable, appsTime) = measureTimedValue { apps.launchable() }
        val measured = listOf(today, today.minusDays(1)).associateWith { day ->
            entries.getDay(day).filter { it.goal == GoalId.SCREEN_TIME && it.source == EntrySource.USAGE_STATS }
        }
        return buildJsonObject {
            put("granted", access.isGranted())
            put("foreground", foreground)
            put("source", result?.toString() ?: "indisponible")
            put("probeMs", probeTime.inWholeMilliseconds)
            put("sourceMs", sourceTime.inWholeMilliseconds)
            put("launchableApps", launchable.size)
            put("launchableAppsMs", appsTime.inWholeMilliseconds)
            putJsonObject("minutes") {
                measured.forEach { (day, apps) ->
                    putJsonObject(day.toString()) { apps.forEach { put(it.key.orEmpty(), it.value) } }
                }
            }
        }.toString()
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class UsageDebugModule {
    @Binds
    @IntoMap
    @StringKey("USAGE")
    abstract fun usage(impl: UsageDebugAction): DebugAction
}
