package fr.saime.domain.engine.recap

import fr.saime.domain.model.ChosenPlan
import fr.saime.domain.model.DaySummary
import fr.saime.domain.model.GoalId
import java.time.DayOfWeek
import java.time.LocalDate

/** Le choix d'un plan dans un bilan, tel que l'écran le montre. */
data class PlanChoice(
    val goal: GoalId,
    /** Les trois plans de [goal] tant que le choix est ouvert, sinon le seul plan choisi. */
    val plans: List<WeeklyPlan>,
    val chosen: WeeklyPlan?,
    /** Faux quand la semaine où suivre le plan est passée : le choix ne se change plus. */
    val open: Boolean,
    /** Le lundi où l'écran Aujourd'hui rappellera le plan ; `null` s'il est déjà arrivé. */
    val reminderOn: LocalDate?,
)

/** Le plan choisi dans un bilan, à suivre la semaine d'après (conception §7, « Bilan hebdomadaire »). */
object WeeklyPlanEngine {

    /**
     * Choix à proposer dans [recap], ou `null` s'il n'y en a pas. Un plan déjà choisi garde son objectif, même si un
     * autre est devenu le plus faible entre-temps : le dimanche soir, la semaine n'est pas finie.
     */
    fun choice(recap: WeeklyRecap, chosenPlans: List<ChosenPlan>, today: LocalDate): PlanChoice? {
        val open = isOpen(recap.weekStart, today)
        val chosen = chosenPlans.find { it.recapWeek == recap.weekStart }?.let { WeeklyPlans.byId(it.planId) }
        val goal = chosen?.goal ?: recap.weakest?.takeIf { open } ?: return null
        return PlanChoice(
            goal = goal,
            plans = if (open) WeeklyPlans.forGoal(goal) else listOfNotNull(chosen),
            chosen = chosen,
            open = open,
            reminderOn = recap.weekStart.plusWeeks(1).takeIf { it > today },
        )
    }

    /** Un plan se choisit dès la semaine du bilan, et jusqu'à la fin de celle où il est à suivre. */
    fun isOpen(recapWeek: LocalDate, today: LocalDate): Boolean = today in recapWeek..recapWeek.plusDays(13)

    /** Le plan à rappeler pendant la journée [today] : un lundi, si son objectif est toujours suivi. */
    fun reminder(chosenPlans: List<ChosenPlan>, today: DaySummary): WeeklyPlan? {
        if (today.date.dayOfWeek != DayOfWeek.MONDAY) return null
        val lastWeek = today.date.minusWeeks(1)
        return chosenPlans.find { it.recapWeek == lastWeek }
            ?.let { WeeklyPlans.byId(it.planId) }
            ?.takeIf { plan -> today.goals.any { it.goal == plan.goal } }
    }
}
