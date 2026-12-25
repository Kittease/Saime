package fr.saime.app.data.focus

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
import fr.saime.app.focus.FocusCenter
import fr.saime.domain.engine.focus.FocusAction
import fr.saime.domain.engine.focus.FocusChange
import fr.saime.domain.engine.focus.FocusEngine
import fr.saime.domain.engine.focus.completedCount
import fr.saime.domain.model.FocusTimer
import fr.saime.domain.repo.FocusRepository
import fr.saime.domain.repo.SettingsRepository
import fr.saime.domain.time.Clock
import javax.inject.Inject
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * `FOCUS --es do start` : un geste sur le minuteur (`start`, `pause`, `resume`, `skip`, `stop`), ou `sync` pour
 * enregistrer les fins de segment passées. `--ei seconds 20` fait ensuite durer 20 s le segment en cours.
 */
class FocusDebugAction @Inject constructor(
    private val clock: Clock,
    private val center: FocusCenter,
    private val focus: FocusRepository,
) : DebugAction {
    override suspend fun run(extras: Bundle): String {
        val name = extras.required("do")
        val seconds = extras.optional("seconds")?.let { text ->
            requireNotNull(text.toIntOrNull()?.takeIf { it > 0 }) { "« seconds » attend un nombre de secondes, pas « $text »" }
        }
        val action = FocusAction.entries.find { it.name.lowercase() == name }
        val change = when {
            action != null -> center.perform(action)
            name == SYNC -> center.sync()
            else -> throw IllegalArgumentException(
                "geste inconnu « $name », au choix : ${FocusAction.entries.map { it.name.lowercase() } + SYNC}",
            )
        }
        if (seconds != null) shorten(seconds)
        return "${focus.getTimer()} ; segments finis : ${change.ended.size}, focus notés : ${change.sessions.size}"
    }

    private suspend fun shorten(seconds: Int) {
        focus.update { timer ->
            require(timer is FocusTimer.Running) { "aucun segment ne tourne : « seconds » n'a rien à raccourcir" }
            val now = clock.now()
            val segment = timer.segment.copy(plannedSeconds = seconds, startedAt = now)
            FocusChange(FocusTimer.Running(segment, endsAt = now.plusSeconds(seconds.toLong())))
        }
        // L'alarme et la notification suivent la nouvelle heure de fin.
        center.sync()
    }

    private companion object {
        const val SYNC = "sync"
    }
}

/** Clé `focus` de `DUMP` : le minuteur à cet instant, et les focus du jour déjà au journal. N'enregistre rien. */
class FocusDump @Inject constructor(
    private val clock: Clock,
    private val settings: SettingsRepository,
    private val focus: FocusRepository,
) : DumpSection {
    override suspend fun read(): JsonElement {
        val rules = settings.get().focus
        val timer = focus.getTimer()
        val now = clock.now()
        val status = FocusEngine.status(timer, rules, now, clock.zone())
        val today = clock.today()
        val sessions = focus.getSessions(today..today)
        return buildJsonObject {
            put("phase", status.phase.name)
            put("kind", status.step?.kind?.name)
            put("focusNumber", status.step?.focusNumber)
            put("cycleLength", status.cycleLength)
            put("plannedSeconds", status.planned.toSeconds())
            put("remainingSeconds", status.remaining.toSeconds())
            put("endsAt", status.endsAt?.toString())
            put("endsNotSaved", FocusEngine.settle(timer, rules, now, clock.zone()).ended.size)
            put("completedToday", sessions.completedCount)
            put("abandonedToday", sessions.size - sessions.completedCount)
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class FocusDebugModule {
    @Binds
    @IntoMap
    @StringKey("FOCUS")
    abstract fun focusAction(impl: FocusDebugAction): DebugAction

    @Binds
    @IntoMap
    @StringKey("focus")
    abstract fun focusDump(impl: FocusDump): DumpSection
}
