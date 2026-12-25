package fr.saime.app.debug

import android.os.Bundle
import fr.saime.domain.source.SourceResult
import fr.saime.domain.usecase.RefreshDay
import java.time.LocalDateTime
import java.time.format.DateTimeParseException
import java.time.temporal.ChronoUnit
import javax.inject.Inject

/** `RESET` : tout effacer et revenir à l'heure réelle ; avec `--ez onboarding true`, revenir aussi à l'accueil. */
class ResetAction @Inject constructor(
    private val clock: DebugClock,
    private val eraser: StorageEraser,
    private val loader: ScenarioLoader,
    private val refreshDay: RefreshDay,
) : DebugAction {
    override suspend fun run(extras: Bundle): String {
        val onboarding = extras.optional("onboarding")?.toBooleanStrict() ?: false
        clock.reset()
        if (!onboarding) {
            loader.load(Scenarios.FRESH)
            return "Tout est effacé, accueil terminé"
        }
        eraser.erase()
        // L'application ouverte montrerait sinon l'état d'avant.
        refreshDay()
        return "Tout est effacé, retour à l'accueil"
    }
}

/** `SEED --es scenario streak6` : remplacer toutes les données par un état connu. */
class SeedAction @Inject constructor(private val loader: ScenarioLoader) : DebugAction {
    override suspend fun run(extras: Bundle): String {
        val name = extras.required("scenario")
        val scenario = requireNotNull(Scenarios.all[name]) { "scénario inconnu, au choix : ${Scenarios.all.keys}" }
        val result = loader.load(scenario)
        return "$name chargé : ${result.today.metCount}/${result.today.activeCount} le ${result.today.date}, " +
            "série de ${result.streak.current}"
    }
}

/** `SET_TIME --es at 2026-12-25T21:00`, ou `--es at now`. Ne recalcule rien : enchaîner avec `REFRESH`. */
class SetTimeAction @Inject constructor(private val clock: DebugClock) : DebugAction {
    override suspend fun run(extras: Bundle): String {
        val at = extras.required("at")
        if (at == "now") {
            clock.reset()
        } else {
            try {
                clock.setTo(LocalDateTime.parse(at))
            } catch (e: DateTimeParseException) {
                throw IllegalArgumentException("date illisible « $at », attendu 2026-12-25T21:00 ou now", e)
            }
        }
        return "Il est ${clock.localTime()} dans l'application"
    }
}

/** `REFRESH` : `RefreshDay`, qui prévient aussi le planificateur de notifications et les autres abonnés. */
class RefreshAction @Inject constructor(private val refreshDay: RefreshDay) : DebugAction {
    override suspend fun run(extras: Bundle): String {
        val result = refreshDay()
        val failures = result.sources.mapNotNull { (id, outcome) ->
            (outcome as? SourceResult.Failure)?.let { "source $id en échec (${it.message})" }
        } + result.listenerFailures.map { "abonné en échec ($it)" }
        return (listOf("Journée du ${result.today.date} rafraîchie") + failures).joinToString()
    }
}

internal fun DebugClock.localTime(): LocalDateTime =
    now().atZone(zone()).toLocalDateTime().truncatedTo(ChronoUnit.SECONDS)
