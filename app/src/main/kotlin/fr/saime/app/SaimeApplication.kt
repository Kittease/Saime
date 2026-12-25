package fr.saime.app

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import dagger.hilt.android.HiltAndroidApp
import fr.saime.app.data.StorageInitializer
import fr.saime.app.notif.NotificationChannels
import fr.saime.app.sync.SyncInitializer
import javax.inject.Inject

@HiltAndroidApp
class SaimeApplication : Application(), Configuration.Provider {
    @Inject
    lateinit var storageInitializer: StorageInitializer

    @Inject
    lateinit var syncInitializer: SyncInitializer

    @Inject
    lateinit var notificationChannels: NotificationChannels

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    /** WorkManager crée ainsi les `@HiltWorker` ; son initialisation automatique est retirée du manifeste. */
    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    override fun onCreate() {
        super.onCreate()
        storageInitializer.start()
        notificationChannels.create()
        syncInitializer.start()
    }
}
