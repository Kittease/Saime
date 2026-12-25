package fr.saime.domain.engine.sport

import fr.saime.domain.model.Entry
import fr.saime.domain.model.EntryMeta
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.PausePeriod
import fr.saime.domain.model.SportCycle
import fr.saime.domain.model.SportStepType
import java.time.LocalDate

/** Avancement dans le cycle : `sportPosition` et `sportCyclesCompleted` de l'état du joueur. */
data class SportCycleState(
    val position: Int = 0,
    val cyclesCompleted: Int = 0,
)

/** Le sport d'une journée, au vu de l'étape due et des séances enregistrées. */
data class SportDayResult(
    val dueStep: SportStepType,
    /** Objectif du jour atteint : jour de repos, ou au moins une séance, quel que soit son type. */
    val met: Boolean,
    /** Séance faite un jour de repos : sans effet sur le cycle. */
    val bonus: Boolean,
    /** Le cycle passe à l'étape suivante à la clôture : jour de repos, ou séance du type dû. */
    val advances: Boolean,
)

/** Ce que le cycle prévoit pour un jour à venir ; [step] est `null` un jour de pause, où le cycle n'avance pas. */
data class PlannedStep(val date: LocalDate, val step: SportStepType?)

/** Le cycle de sport, qui avance étape par étape et non selon le calendrier (conception §2.2). */
object SportCycleEngine {
    /**
     * Étape due à cette position. Une position hors du cycle, parce qu'il a été raccourci, reprend à la première
     * étape. Un cycle vide ne demande rien : c'est toujours repos.
     */
    fun dueStep(cycle: SportCycle, position: Int): SportStepType =
        cycle.steps.getOrNull(cycle.inBounds(position)) ?: SportStepType.REST

    /** Résultat du jour. Parmi [entries], seules les entrées [GoalId.SPORT] comptent. */
    fun evaluate(dueStep: SportStepType, entries: List<Entry>): SportDayResult {
        val sessions = entries.filter { it.goal == GoalId.SPORT }
        val rest = dueStep == SportStepType.REST
        return SportDayResult(
            dueStep = dueStep,
            met = rest || sessions.isNotEmpty(),
            bonus = rest && sessions.isNotEmpty(),
            advances = rest || sessions.any { it.meta[EntryMeta.TYPE] == dueStep.name },
        )
    }

    /**
     * Avancement après la clôture d'une journée, dont [entries] sont les entrées. La position renvoyée est
     * toujours dans les bornes du cycle.
     *
     * Un cycle est terminé quand sa dernière étape est franchie. Un cycle sans aucune séance n'est jamais
     * compté : il ferait gagner le badge « Athlète » sans sport.
     */
    fun close(cycle: SportCycle, state: SportCycleState, entries: List<Entry>): SportCycleState {
        val position = cycle.inBounds(state.position)
        if (cycle.steps.isEmpty() || !evaluate(dueStep(cycle, position), entries).advances) {
            return state.copy(position = position)
        }
        val finished = position == cycle.steps.lastIndex
        val counted = finished && cycle.steps.any { it != SportStepType.REST }
        return SportCycleState(
            position = if (finished) 0 else position + 1,
            cyclesCompleted = state.cyclesCompleted + if (counted) 1 else 0,
        )
    }

    /**
     * Clôture plusieurs journées d'affilée, par exemple après quelques jours sans ouvrir l'application.
     * [days] porte les entrées de chaque journée, dans l'ordre chronologique, y compris des journées sans entrée.
     */
    fun closeAll(cycle: SportCycle, state: SportCycleState, days: List<List<Entry>>): SportCycleState =
        days.fold(state) { current, entries -> close(cycle, current, entries) }

    /**
     * Les [days] prochains jours à partir de [today], où l'étape à [position] est due, si chaque séance est faite à
     * temps.
     */
    fun preview(
        cycle: SportCycle,
        position: Int,
        today: LocalDate,
        days: Int = PREVIEW_DAYS,
        pause: PausePeriod? = null,
    ): List<PlannedStep> {
        var current = cycle.inBounds(position)
        return List(days) { day ->
            val date = today.plusDays(day.toLong())
            if (pause != null && date in pause) {
                PlannedStep(date, step = null)
            } else {
                PlannedStep(date, dueStep(cycle, current)).also { current = cycle.inBounds(current + 1) }
            }
        }
    }

    /** Deux semaines. */
    const val PREVIEW_DAYS = 14

    private fun SportCycle.inBounds(position: Int): Int = if (position in steps.indices) position else 0
}
