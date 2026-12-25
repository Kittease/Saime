package fr.saime.app.ui.goal.sleep

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoMap
import fr.saime.app.ui.goal.GoalDetailScreen
import fr.saime.app.ui.goal.GoalKey
import fr.saime.domain.model.GoalId

@Module
@InstallIn(SingletonComponent::class)
object SleepDetailModule {
    @Provides
    @IntoMap
    @GoalKey(GoalId.SLEEP_DURATION)
    fun sleep(): GoalDetailScreen = GoalDetailScreen { goal, navigator -> SleepScreen(goal, navigator) }

    @Provides
    @IntoMap
    @GoalKey(GoalId.BEDTIME)
    fun bedtime(): GoalDetailScreen = GoalDetailScreen { goal, navigator -> SleepScreen(goal, navigator) }
}
