package fr.saime.app.ui.goal.screentime

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoMap
import fr.saime.app.ui.goal.GoalDetailScreen
import fr.saime.app.ui.goal.GoalKey
import fr.saime.domain.model.GoalId
import fr.saime.domain.repo.SettingsRepository
import fr.saime.domain.usecase.TrackedAppActions
import fr.saime.domain.usecase.UserGesture

@Module
@InstallIn(SingletonComponent::class)
object ScreenTimeDetailModule {
    @Provides
    @IntoMap
    @GoalKey(GoalId.SCREEN_TIME)
    fun screen(): GoalDetailScreen = GoalDetailScreen { _, navigator -> ScreenTimeScreen(navigator) }

    @Provides
    fun trackedAppActions(settings: SettingsRepository, gesture: UserGesture): TrackedAppActions =
        TrackedAppActions(settings, gesture)
}
