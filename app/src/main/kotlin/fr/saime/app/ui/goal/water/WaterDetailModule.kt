package fr.saime.app.ui.goal.water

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
object WaterDetailModule {
    @Provides
    @IntoMap
    @GoalKey(GoalId.WATER)
    fun screen(): GoalDetailScreen = GoalDetailScreen { _, navigator -> WaterScreen(navigator) }
}
