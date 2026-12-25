package fr.saime.domain.engine.day

import fr.saime.domain.model.GoalProgress
import fr.saime.domain.model.GoalStatus

/** État d'une journée : ses objectifs actifs et ce qu'ils valent ensemble. */
data class DayEvaluation(
    /** Objectifs actifs seulement, dans l'ordre de `GoalId`. */
    val goals: List<GoalProgress>,
    /** Objectifs à atteindre pour valider la journée, plafonné au nombre d'objectifs actifs. */
    val threshold: Int,
) {
    val activeCount: Int = goals.size

    /** `MET` + `ON_TRACK`. */
    val metCount: Int = goals.count { it.status == GoalStatus.MET || it.status == GoalStatus.ON_TRACK }

    /** Une journée sans aucun objectif actif n'est ni validée ni parfaite. */
    val validated: Boolean = activeCount > 0 && metCount >= threshold

    val perfect: Boolean = activeCount > 0 && metCount == activeCount
}
