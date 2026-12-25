package fr.saime.app.ui.goal.reading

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
object ReadingDetailModule {
    @Provides
    @IntoMap
    @GoalKey(GoalId.READING)
    fun screen(): GoalDetailScreen = GoalDetailScreen { _, navigator -> ReadingScreen(navigator) }
}
