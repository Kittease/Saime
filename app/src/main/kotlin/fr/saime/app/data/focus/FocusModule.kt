package fr.saime.app.data.focus

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.dataStoreFile
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import fr.saime.app.data.db.FocusSessionDao
import fr.saime.app.data.db.SaimeDatabase
import fr.saime.app.data.settings.jsonDataStore
import fr.saime.domain.model.FocusTimer
import fr.saime.domain.repo.FocusRepository
import fr.saime.domain.repo.SettingsRepository
import fr.saime.domain.time.Clock
import fr.saime.domain.usecase.FocusActions
import fr.saime.domain.usecase.UserGesture
import javax.inject.Singleton

/** Le minuteur Pomodoro : son état, son journal et ses actions. */
@Module
@InstallIn(SingletonComponent::class)
abstract class FocusModule {
    @Binds
    abstract fun focusRepository(impl: StoredFocusRepository): FocusRepository

    companion object {
        @Provides
        fun focusSessionDao(database: SaimeDatabase): FocusSessionDao = database.focusSessionDao()

        /** Le minuteur en cours : il survit à la mort du processus, mais n'entre pas dans l'export. */
        @Provides
        @Singleton
        fun focusTimerStore(@ApplicationContext context: Context): DataStore<FocusTimer?> =
            jsonDataStore(context.dataStoreFile("focus.json"), FocusTimer.serializer(), { FocusTimer.Idle })

        @Provides
        fun focusActions(
            clock: Clock,
            settings: SettingsRepository,
            focus: FocusRepository,
            gesture: UserGesture,
        ): FocusActions = FocusActions(clock, settings, focus, gesture)
    }
}
