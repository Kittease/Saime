package fr.saime.app.screentime

import android.os.Bundle
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoMap
import dagger.multibindings.StringKey
import fr.saime.app.debug.DebugAction
import fr.saime.app.debug.DumpSection
import fr.saime.app.debug.optional
import fr.saime.app.debug.required
import fr.saime.domain.repo.SettingsRepository
import fr.saime.domain.time.Clock
import fr.saime.domain.usecase.RefreshDay
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/** `APP_LIMIT --ei minutes 2` : la limite d'une application suivie, la première par défaut, ou `--es package …`. */
class AppLimitAction @Inject constructor(
    private val settings: SettingsRepository,
    private val refreshDay: RefreshDay,
) : DebugAction {
    override suspend fun run(extras: Bundle): String {
        val minutes = requireNotNull(extras.required("minutes").toIntOrNull()?.takeIf { it >= 0 }) {
            "limite illisible, attendu un nombre de minutes"
        }
        val apps = settings.get().trackedApps
        val wanted = extras.optional("package")
        val app = requireNotNull(apps.find { wanted == null || it.packageName == wanted }) {
            "application non suivie, au choix : ${apps.map { it.packageName }}"
        }
        settings.update { rules ->
            rules.copy(
                trackedApps = rules.trackedApps.map {
                    if (it.packageName == app.packageName) it.copy(limitMinutes = minutes) else it
                },
            )
        }
        refreshDay()
        return "${app.label} : $minutes min par jour"
    }
}

/** Clé `watch` de `DUMP` : le service tourne-t-il, dernière alerte du jour par application, premier déverrouillage. */
class WatchDump @Inject constructor(
    private val clock: Clock,
    private val settings: SettingsRepository,
    private val starter: WatchStarter,
    private val memory: WatchMemory,
) : DumpSection {
    override suspend fun read(): JsonElement = buildJsonObject {
        put("running", starter.running)
        put(
            "firstUnlock",
            memory.firstUnlockAt()?.atZone(clock.zone())?.toLocalDateTime()?.truncatedTo(ChronoUnit.SECONDS)?.toString(),
        )
        putJsonObject("lastAlert") {
            settings.get().trackedApps.forEach { put(it.packageName, memory.lastAlert(clock.today(), it)?.name) }
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class WatchDebugModule {
    @Binds
    @IntoMap
    @StringKey("APP_LIMIT")
    abstract fun appLimit(impl: AppLimitAction): DebugAction

    @Binds
    @IntoMap
    @StringKey("watch")
    abstract fun watch(impl: WatchDump): DumpSection
}
