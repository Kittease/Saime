package fr.saime.domain.engine.recap

import fr.saime.domain.model.GoalId
import java.time.LocalDate

/** Bilan d'une semaine, du lundi au dimanche, comparée à la précédente (conception §7). */
data class WeeklyRecap(
    /** Toujours un lundi. */
    val weekStart: LocalDate,
    val validated: DayCount,
    val perfect: DayCount,
    /** XP des journées de la semaine, sans les bonus ponctuels (coffres, accueil). */
    val xp: Int,
    /** Objectifs suivis au moins un jour hors pause cette semaine, dans l'ordre de [GoalId]. */
    val goals: List<GoalRecap>,
    /** `null` si rien n'est encore compté, ou si aucun objectif n'a été raté. */
    val weakest: GoalId?,
    /** `null` si aucun objectif n'a progressé, ou sans comparaison possible. */
    val bestProgress: GoalId?,
    val trend: WeekTrend,
    /** La semaine est finie, mais le coucher de dimanche arrivera avec la nuit : les chiffres peuvent encore changer. */
    val awaitsBedtime: Boolean,
    /** Synthèse de la mascotte, prête à être affichée. */
    val message: String,
) {
    /** Les trois plans à proposer pour la semaine suivante ; vide sans objectif [weakest]. */
    val plans: List<WeeklyPlan> get() = weakest?.let(WeeklyPlans::forGoal).orEmpty()
}

data class DayCount(
    val reached: Int,
    /** Jours déjà joués : ni pause, ni jour sans donnée, ni journée en cours encore indécise. Sert à comparer. */
    val counted: Int,
    /**
     * Jours à afficher à côté de [reached] : ceux de la semaine jusqu'à aujourd'hui compris, hors pause, même si la
     * journée en cours est indécise. La même base pour toute la semaine, sauf un objectif suivi une partie des jours.
     */
    val elapsed: Int,
    /**
     * Jours réussis en plus ou en moins par rapport à la semaine précédente, sur les seuls jours de la semaine
     * comptés dans les deux : une semaine entamée ou commencée un mercredi reste comparable. `null` s'il n'y en a aucun.
     */
    val change: Int?,
) {
    /** `null` tant qu'aucun jour n'est compté. */
    val rate: Float? get() = if (counted == 0) null else reached.toFloat() / counted
}

data class GoalRecap(
    val goal: GoalId,
    val days: DayCount,
    /**
     * Moyenne par jour mesuré, dans l'unité de `GoalProgress.value` : pour le sport, des séances ; pour le temps
     * d'écran, les minutes de l'application la plus proche de sa limite. `null` sans aucune mesure.
     */
    val average: Double?,
    val previousAverage: Double?,
)

enum class WeekPhase {
    UPCOMING,

    /** Jusqu'au dimanche compris : les chiffres peuvent encore changer. */
    IN_PROGRESS,
    OVER,
}

enum class WeekTrend {
    /** Pas de semaine précédente, ou aucun jour en commun avec elle. */
    NO_COMPARISON,
    BETTER,
    SAME,
    WORSE,
}
