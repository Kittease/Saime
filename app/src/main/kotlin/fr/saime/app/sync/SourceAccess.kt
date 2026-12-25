package fr.saime.app.sync

import fr.saime.app.data.health.SleepSource
import fr.saime.app.data.health.StepsSource
import fr.saime.app.data.usage.UsageSource
import fr.saime.domain.engine.checkup.CheckItem
import fr.saime.domain.engine.checkup.fedGoals
import fr.saime.domain.engine.day.awaitsMeasure
import fr.saime.domain.model.GoalId
import fr.saime.domain.source.SourceResult
import fr.saime.domain.usecase.RefreshResult

private val SOURCE_ITEMS = mapOf(
    StepsSource.ID to CheckItem.STEPS,
    SleepSource.ID to CheckItem.SLEEP,
    UsageSource.ID to CheckItem.USAGE_STATS,
)

/** Les objectifs que leur source ne remplit plus, faute d'autorisation. */
val RefreshResult.unfedGoals: Set<GoalId>
    get() = SOURCE_ITEMS.filterKeys { sources[it] == SourceResult.Unavailable }.values.flatMapTo(mutableSetOf()) { it.fedGoals }

/** Parmi eux, ceux qui attendent encore une mesure aujourd'hui : à signaler partout où l'objectif se montre. */
val RefreshResult.goalsWithoutAccess: Set<GoalId>
    get() = unfedGoals.let { unfed ->
        today.goals.filter { it.goal in unfed && it.awaitsMeasure }.mapTo(mutableSetOf()) { it.goal }
    }
