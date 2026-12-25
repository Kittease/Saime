package fr.saime.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.dataStoreFile
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import fr.saime.app.data.db.DayDao
import fr.saime.app.data.db.EntryDao
import fr.saime.app.data.db.NotificationLogDao
import fr.saime.app.data.db.RoomDayRepository
import fr.saime.app.data.db.RoomEntryRepository
import fr.saime.app.data.db.RoomNotificationLogRepository
import fr.saime.app.data.db.RoomPlayerRepository
import fr.saime.app.data.db.RoomSuggestionRepository
import fr.saime.app.data.db.SaimeDatabase
import fr.saime.app.data.db.SuggestionDao
import fr.saime.app.data.settings.DataStoreSettingsRepository
import fr.saime.app.data.settings.PlayerCounters
import fr.saime.app.data.settings.jsonDataStore
import fr.saime.domain.engine.mascot.SpokenLines
import fr.saime.domain.model.Settings
import fr.saime.domain.repo.DayRepository
import fr.saime.domain.repo.EntryRepository
import fr.saime.domain.repo.NotificationLogRepository
import fr.saime.domain.repo.PlayerRepository
import fr.saime.domain.repo.SettingsRepository
import fr.saime.domain.repo.SuggestionRepository
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class DataModule {
    @Binds
    abstract fun entryRepository(impl: RoomEntryRepository): EntryRepository

    @Binds
    abstract fun dayRepository(impl: RoomDayRepository): DayRepository

    @Binds
    abstract fun playerRepository(impl: RoomPlayerRepository): PlayerRepository

    @Binds
    abstract fun suggestionRepository(impl: RoomSuggestionRepository): SuggestionRepository

    @Binds
    abstract fun notificationLogRepository(impl: RoomNotificationLogRepository): NotificationLogRepository

    @Binds
    abstract fun settingsRepository(impl: DataStoreSettingsRepository): SettingsRepository

    companion object {
        @Provides
        @Singleton
        fun database(@ApplicationContext context: Context): SaimeDatabase = SaimeDatabase.open(context)

        @Provides
        fun entryDao(database: SaimeDatabase): EntryDao = database.entryDao()

        @Provides
        fun dayDao(database: SaimeDatabase): DayDao = database.dayDao()

        @Provides
        fun suggestionDao(database: SaimeDatabase): SuggestionDao = database.suggestionDao()

        @Provides
        fun notificationLogDao(database: SaimeDatabase): NotificationLogDao = database.notificationLogDao()

        @Provides
        @Singleton
        fun settingsStore(@ApplicationContext context: Context): DataStore<Settings?> =
            jsonDataStore(context.dataStoreFile("settings.json"), Settings.serializer(), ::Settings)

        @Provides
        @Singleton
        fun playerCountersStore(@ApplicationContext context: Context): DataStore<PlayerCounters?> =
            jsonDataStore(context.dataStoreFile("player.json"), PlayerCounters.serializer(), ::PlayerCounters)

        /** Confort d'affichage, pas une donnée de l'utilisateur : ni dans Room, ni dans l'export. */
        @Provides
        @Singleton
        fun spokenLinesStore(@ApplicationContext context: Context): DataStore<SpokenLines?> =
            jsonDataStore(context.dataStoreFile("mascot.json"), SpokenLines.serializer(), ::SpokenLines)
    }
}
