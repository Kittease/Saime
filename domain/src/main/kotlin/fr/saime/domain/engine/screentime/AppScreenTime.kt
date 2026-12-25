package fr.saime.domain.engine.screentime

import fr.saime.domain.engine.day.DayEvaluation
import fr.saime.domain.engine.day.preferred
import fr.saime.domain.model.DaySummary
import fr.saime.domain.model.Entry
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalStatus
import fr.saime.domain.model.TrackedApp

/** Temps passé dans une application suivie pendant une journée. */
data class AppScreenTime(
    val app: TrackedApp,
    /** `null` si elle n'a pas été mesurée, faute d'accès aux statistiques d'usage. */
    val minutes: Double?,
) {
    /** Minutes entamées non comptées, comme dans le Bien-être numérique du téléphone. */
    val wholeMinutes: Int? get() = minutes?.toInt()

    /** La limite elle-même est encore permise, comme pour l'objectif du jour. */
    val exceeded: Boolean get() = minutes != null && minutes > app.limitMinutes

    /** Part de la limite consommée, de 0 à 1. */
    val ratio: Float get() = consumed.coerceIn(0.0, 1.0).toFloat()

    /** Part de la limite consommée, au-delà de 1 si elle est dépassée. */
    internal val consumed: Double
        get() = when {
            minutes == null || minutes <= 0 -> 0.0
            app.limitMinutes <= 0 -> Double.POSITIVE_INFINITY
            else -> minutes / app.limitMinutes
        }

    companion object {
        /**
         * Chaque application suivie, la plus proche de sa limite d'abord : c'est elle que montre l'objectif.
         *
         * @param entries entrées de la journée, tous objectifs confondus.
         */
        fun of(apps: List<TrackedApp>, entries: List<Entry>): List<AppScreenTime> {
            val byPackage = entries.filter { it.goal == GoalId.SCREEN_TIME }.groupBy { it.key }
            return apps
                .map { AppScreenTime(it, byPackage[it.packageName].orEmpty().preferred()?.value) }
                .sortedByDescending { it.consumed }
        }
    }
}

/** Ce que devient la journée une fois le temps d'écran perdu. */
enum class LostScreenTime {
    /** Assez d'autres objectifs sont déjà atteints. */
    DAY_VALIDATED,

    /** Les objectifs encore en jeu suffisent à valider la journée. */
    DAY_WINNABLE,
    DAY_OUT_OF_REACH,
    ;

    companion object {
        /** `null` si le temps d'écran n'est pas raté, ou si la journée est en pause : rien n'y est perdu. */
        fun of(day: DaySummary): LostScreenTime? {
            val lost = day.goals.any { it.goal == GoalId.SCREEN_TIME && it.status == GoalStatus.MISSED }
            return when {
                !lost || day.paused -> null
                DayEvaluation(day.goals, day.threshold).validated -> DAY_VALIDATED
                day.goals.count { it.status != GoalStatus.MISSED } >= day.threshold -> DAY_WINNABLE
                else -> DAY_OUT_OF_REACH
            }
        }
    }
}
