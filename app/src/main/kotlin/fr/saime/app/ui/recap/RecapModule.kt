package fr.saime.app.ui.recap

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import fr.saime.domain.repo.PlayerRepository
import fr.saime.domain.time.Clock
import fr.saime.domain.usecase.RecapActions
import fr.saime.domain.usecase.UserGesture

@Module
@InstallIn(SingletonComponent::class)
object RecapModule {
    @Provides
    fun recapActions(clock: Clock, player: PlayerRepository, gesture: UserGesture): RecapActions =
        RecapActions(clock, player, gesture)
}
