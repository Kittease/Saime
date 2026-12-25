package fr.saime.app.ui.settings.goals

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import fr.saime.domain.repo.SettingsRepository
import fr.saime.domain.time.Clock
import fr.saime.domain.usecase.GoalSettingsActions
import fr.saime.domain.usecase.RefreshDay
import fr.saime.domain.usecase.UserGesture

@Module
@InstallIn(SingletonComponent::class)
object GoalsSettingsModule {
    @Provides
    fun goalSettingsActions(
        clock: Clock,
        settings: SettingsRepository,
        refreshDay: RefreshDay,
        gesture: UserGesture,
    ): GoalSettingsActions = GoalSettingsActions(clock, settings, refreshDay, gesture)
}
