package fr.saime.app.debug

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoMap
import dagger.multibindings.StringKey
import fr.saime.app.sync.TodayStateHolder
import javax.inject.Inject
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/** Clé `goalStats` de `DUMP` : série, record et taux sur 30 jours de chaque objectif. */
class GoalStatsDump @Inject constructor(private val today: TodayStateHolder) : DumpSection {
    override suspend fun read(): JsonElement = buildJsonObject {
        today.state.value?.streak?.goals?.forEach { (goal, streak) ->
            putJsonObject(goal.name) {
                put("current", streak.current)
                put("best", streak.best)
                put("successRate", streak.successRate)
            }
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class GoalStatsDumpModule {
    @Binds
    @IntoMap
    @StringKey("goalStats")
    abstract fun goalStats(impl: GoalStatsDump): DumpSection
}
