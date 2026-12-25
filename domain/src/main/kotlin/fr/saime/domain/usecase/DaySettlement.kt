package fr.saime.domain.usecase

import fr.saime.domain.engine.day.DayEvaluation
import fr.saime.domain.engine.day.DayEvaluator
import fr.saime.domain.engine.day.entriesFor
import fr.saime.domain.engine.sport.SportCycleEngine
import fr.saime.domain.engine.sport.SportCycleState
import fr.saime.domain.model.DayClosure
import fr.saime.domain.model.DayOutcome
import fr.saime.domain.model.DaySummary
import fr.saime.domain.model.Entry
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.PlayerState
import fr.saime.domain.model.Settings
import fr.saime.domain.model.SportCheckpoint
import java.time.LocalDate

/** Ce que donnent les mesures, avant la série et l'XP : `outcome` et `xp` restent à remplir. */
internal data class SettledDays(
    /** Journées clôturées ou rejouées, dans l'ordre chronologique. */
    val closed: List<DaySummary>,
    val today: DaySummary,
    /** Avancement du cycle de sport pour aujourd'hui. */
    val sport: SportCheckpoint,
    val lastClosure: DayClosure?,
)

/**
 * Clôture les journées [toClose], chronologiques et toutes passées, puis évalue [today].
 *
 * Une journée déjà clôturée ne se rejoue que si c'est la dernière ([PlayerState.lastClosure]). Elle garde alors ses
 * réglages, et le cycle de sport repart de là où il en était avant elle ; les changements faits au cycle depuis
 * s'appliquent ensuite ([DayClosure.stepsNow]).
 */
internal fun settleDays(
    toClose: List<LocalDate>,
    today: LocalDate,
    settings: Settings,
    entries: Map<LocalDate, List<Entry>>,
    player: PlayerState,
): SettledDays {
    var sport = player.sport
    var closure = player.lastClosure

    // L'horloge a reculé (voyage vers l'ouest) : la journée clôturée n'est pas finie, ses effets sont annulés.
    closure?.takeIf { it.date >= today }?.let {
        if (sport == it.sportNow) sport = it.inCurrentCycle(it.sportBefore)
        closure = null
    }

    val closed = toClose.map { date ->
        val previous = closure?.takeIf { it.date == date }
        val rules = previous?.settings ?: settings
        val before = previous?.sportBefore ?: sport
        val dayEntries = entries.entriesFor(date)
        // Une pause ne se retire pas après coup : l'arrêter aujourd'hui ne doit pas casser la série d'hier.
        val paused = rules.pausedOn(date) || settings.pausedOn(date)

        val after = if (paused || GoalId.SPORT !in rules.enabledGoals) {
            before
        } else {
            SportCycleEngine.close(rules.sportCycle, before.toState(), dayEntries).toCheckpoint()
        }
        val settledClosure = DayClosure(date, rules, before, after, previous?.stepsNow.orEmpty())
        // Une position changée autrement que par le cycle est un choix, qui l'emporte.
        if (previous == null || sport == previous.sportNow) sport = settledClosure.sportNow
        closure = settledClosure

        // Avant-hier et plus tôt, la nuit ne viendra plus : le coucher manquant est raté.
        val awaited = date == today.minusDays(1)
        summaryOf(date, rules, dayEntries, before, paused, closed = true, bedtimeAwaited = awaited)
    }
    return SettledDays(
        closed = closed,
        today = summaryOf(today, settings, entries.entriesFor(today), sport, settings.pausedOn(today), closed = false),
        sport = sport,
        lastClosure = closure,
    )
}

internal val PlayerState.sport: SportCheckpoint get() = SportCheckpoint(sportPosition, sportCyclesCompleted)

/** Mêmes règles que [DayEvaluator], pour une journée déjà évaluée. */
internal val DaySummary.evaluation: DayEvaluation get() = DayEvaluation(goals, threshold)

private fun summaryOf(
    date: LocalDate,
    settings: Settings,
    entries: List<Entry>,
    sport: SportCheckpoint,
    paused: Boolean,
    closed: Boolean,
    bedtimeAwaited: Boolean = false,
): DaySummary {
    val dueStep = SportCycleEngine.dueStep(settings.sportCycle, sport.position)
    val evaluation = DayEvaluator.evaluate(settings, entries, dueStep, closed, bedtimeAwaited)
    return DaySummary(
        date = date,
        goals = evaluation.goals,
        metCount = evaluation.metCount,
        activeCount = evaluation.activeCount,
        threshold = evaluation.threshold,
        closed = closed,
        paused = paused,
        outcome = DayOutcome.IN_PROGRESS,
        xp = 0,
    )
}

private fun Settings.pausedOn(date: LocalDate): Boolean = pause?.contains(date) == true

private fun SportCheckpoint.toState() = SportCycleState(position, cyclesCompleted)

private fun SportCycleState.toCheckpoint() = SportCheckpoint(position, cyclesCompleted)
