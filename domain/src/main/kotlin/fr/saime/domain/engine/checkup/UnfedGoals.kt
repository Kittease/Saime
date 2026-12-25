package fr.saime.domain.engine.checkup

import fr.saime.domain.engine.day.activeGoals
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.Settings

/** Les objectifs que cet élément remplit tout seul. Le sport n'en est pas : ses séances ne sont que proposées. */
val CheckItem.fedGoals: Set<GoalId>
    get() = when (this) {
        CheckItem.STEPS -> setOf(GoalId.STEPS)
        CheckItem.SLEEP -> setOf(GoalId.SLEEP_DURATION, GoalId.BEDTIME)
        CheckItem.USAGE_STATS -> setOf(GoalId.SCREEN_TIME)
        else -> emptySet()
    }

/** Les objectifs actifs qui resteront vides tant que l'un de ces [items] n'est pas accordé, dans l'ordre d'affichage. */
fun Checkup.unfedGoals(items: Collection<CheckItem>, settings: Settings): List<GoalId> = items
    .filter { this[it].issue in NO_ACCESS }
    .flatMap { it.fedGoals }
    .filter { it in settings.activeGoals }
    .sorted()

private val NO_ACCESS = setOf(CheckIssue.ACCESS_MISSING, CheckIssue.HEALTH_CONNECT_UNAVAILABLE)
