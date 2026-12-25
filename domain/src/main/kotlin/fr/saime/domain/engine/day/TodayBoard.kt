package fr.saime.domain.engine.day

import fr.saime.domain.engine.streak.GoalStreak
import fr.saime.domain.model.Chest
import fr.saime.domain.model.DaySummary
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalProgress
import fr.saime.domain.model.GoalStatus
import java.time.LocalDate

/** Où en est la journée en cours, de la moins à la plus aboutie. */
enum class DayStage { IN_PROGRESS, VALIDATED, PERFECT }

/** Saisie en un tap d'un objectif (conception §2). */
enum class QuickAction { ADD_CHAPTER, COMPLETE_SESSION, ADD_GLASS }

/** La journée en cours, rangée comme l'écran Aujourd'hui la montre. */
data class TodayBoard(
    val stage: DayStage,
    /** Pas encore atteints, dans l'ordre de [GoalId] ; ceux qui sont déjà ratés viennent en dernier. */
    val remaining: List<GoalProgress>,
    /** Ceux qui comptent dans la journée (`MET` et `ON_TRACK`), dans l'ordre de [GoalId]. */
    val achieved: List<GoalProgress>,
    /** Du plus ancien au plus récent. */
    val chestsToOpen: List<Chest>,
) {
    companion object {
        fun of(today: DaySummary, chests: List<Chest>): TodayBoard {
            val evaluation = DayEvaluation(today.goals, today.threshold)
            val (achieved, remaining) = today.goals.sortedBy { it.goal }.partition { it.isAchieved }
            return TodayBoard(
                stage = when {
                    evaluation.perfect -> DayStage.PERFECT
                    evaluation.validated -> DayStage.VALIDATED
                    else -> DayStage.IN_PROGRESS
                },
                remaining = remaining.sortedBy { it.status == GoalStatus.MISSED },
                achieved = achieved,
                chestsToOpen = chests
                    .filter { it.openedOn == null && it.availableOn <= today.date }
                    .sortedBy { it.earnedOn },
            )
        }
    }
}

/**
 * La série de [goal] à montrer pendant la journée. Un objectif déjà raté a perdu la sienne, même si elle ne retombe à 0
 * qu'à la clôture : il ne reste que son record et son taux. Une journée en pause ne casse rien.
 */
fun DaySummary.shownStreak(goal: GoalId, streak: GoalStreak): GoalStreak {
    val missed = goals.any { it.goal == goal && it.status == GoalStatus.MISSED }
    return if (missed && !paused) streak.copy(current = 0) else streak
}

/** Compte dans la journée, au moins pour l'instant. */
val GoalProgress.isAchieved: Boolean
    get() = status == GoalStatus.MET || status == GoalStatus.ON_TRACK

/** L'objectif attend encore une mesure : si sa source n'a plus accès aux données, il ne bougera pas. */
val GoalProgress.awaitsMeasure: Boolean
    get() = status != GoalStatus.MET && status != GoalStatus.MISSED

/**
 * Part de l'anneau à remplir. Il suit d'abord l'état : le `ratio` d'un coucher réussi est nul, puisqu'il mesure la
 * tolérance consommée. Atteint ou raté, il est plein.
 */
val GoalProgress.ringFill: Float
    get() = when (status) {
        GoalStatus.MET, GoalStatus.MISSED -> 1f
        GoalStatus.PENDING, GoalStatus.ON_TRACK -> ratio
        GoalStatus.UNKNOWN -> 0f
    }

/**
 * L'action rapide à proposer, s'il y en a une. On peut toujours boire ou lire davantage ; une séance ne se propose
 * que si elle est encore à faire.
 */
val GoalProgress.quickAction: QuickAction?
    get() = when (goal) {
        GoalId.READING -> QuickAction.ADD_CHAPTER
        GoalId.WATER -> QuickAction.ADD_GLASS
        GoalId.SPORT -> QuickAction.COMPLETE_SESSION.takeUnless { isAchieved }
        GoalId.STEPS, GoalId.SCREEN_TIME, GoalId.SLEEP_DURATION, GoalId.BEDTIME -> null
    }

/** Premier jour encore modifiable pendant [DaySummary.date] (conception §2.3) : plus tôt, une suggestion est périmée. */
val DaySummary.oldestEditableDate: LocalDate get() = date.minusDays(1)
