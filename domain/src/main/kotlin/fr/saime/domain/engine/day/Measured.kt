package fr.saime.domain.engine.day

import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalProgress
import fr.saime.domain.model.GoalStatus

/**
 * Faux si la valeur n'en est pas une. Une donnée automatique jamais reçue vaut 0 et devient `MISSED` à la clôture :
 * elle fausserait une moyenne, et ne doit pas s'afficher comme un vrai zéro. Pour une saisie manuelle, 0 veut bien
 * dire « rien fait ».
 */
val GoalProgress.measured: Boolean
    get() = when (goal) {
        GoalId.READING, GoalId.SPORT, GoalId.WATER -> true
        GoalId.STEPS, GoalId.SCREEN_TIME, GoalId.SLEEP_DURATION, GoalId.BEDTIME ->
            value > 0 || status == GoalStatus.MET || status == GoalStatus.ON_TRACK
    }

/** Raté parce que la nuit mesurée n'atteint pas la cible, et non faute de mesure. */
val GoalProgress.nightTooShort: Boolean
    get() = goal == GoalId.SLEEP_DURATION && status == GoalStatus.MISSED && measured
