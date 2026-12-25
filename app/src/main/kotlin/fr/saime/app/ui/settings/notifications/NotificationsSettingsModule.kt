package fr.saime.app.ui.settings.notifications

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import fr.saime.domain.repo.SettingsRepository
import fr.saime.domain.usecase.NotificationSettingsActions
import fr.saime.domain.usecase.UserGesture

@Module
@InstallIn(SingletonComponent::class)
object NotificationsSettingsModule {
    @Provides
    fun notificationSettingsActions(settings: SettingsRepository, gesture: UserGesture): NotificationSettingsActions =
        NotificationSettingsActions(settings, gesture)
}
