package fr.saime.app.ui.onboarding

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import fr.saime.domain.repo.PlayerRepository
import fr.saime.domain.repo.SettingsRepository
import fr.saime.domain.time.Clock
import fr.saime.domain.usecase.OnboardingActions
import fr.saime.domain.usecase.UserGesture

@Module
@InstallIn(SingletonComponent::class)
object OnboardingModule {
    @Provides
    fun onboardingActions(
        clock: Clock,
        settings: SettingsRepository,
        player: PlayerRepository,
        gesture: UserGesture,
    ): OnboardingActions = OnboardingActions(clock, settings, player, gesture)
}
