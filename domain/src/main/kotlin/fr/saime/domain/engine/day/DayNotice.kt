package fr.saime.domain.engine.day

import fr.saime.domain.engine.mascot.MascotEngine
import fr.saime.domain.engine.streak.StreakResult
import fr.saime.domain.model.DaySummary
import fr.saime.domain.model.GoalStatus
import java.time.LocalTime

/** Où en est la journée en cours, en deux mots : l'étiquette du widget Aujourd'hui. */
sealed interface DayNotice {
    data object Paused : DayNotice

    data object Perfect : DayNotice

    data object Validated : DayNotice

    /** Trop d'objectifs ratés : le seuil ne peut plus être atteint. */
    data object OutOfReach : DayNotice

    /** Il manque [goals] objectifs. [urgent] : c'est le soir, et il y a une série à perdre. */
    data class Remaining(val goals: Int, val urgent: Boolean) : DayNotice

    companion object {
        /**
         * @param streak rejeu de la série avec cette même journée [today].
         * @param time heure locale, dans la journée [today].
         */
        fun of(today: DaySummary, streak: StreakResult, time: LocalTime): DayNotice {
            val evaluation = DayEvaluation(today.goals, today.threshold)
            return when {
                today.paused -> Paused
                evaluation.perfect -> Perfect
                evaluation.validated -> Validated
                today.goals.count { it.status != GoalStatus.MISSED } < today.threshold -> OutOfReach
                else -> Remaining(
                    goals = today.threshold - evaluation.metCount,
                    urgent = streak.atRisk && time >= MascotEngine.EVENING,
                )
            }
        }
    }
}

/** Cercle de la journée : un morceau par objectif à atteindre pour la valider. Il est fermé quand [lit] vaut [pieces]. */
data class DayCircle(val pieces: Int, val lit: Int)

val DaySummary.circle: DayCircle get() = DayCircle(pieces = threshold, lit = minOf(metCount, threshold))
