package fr.saime.app

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import fr.saime.app.data.StorageInitializer
import javax.inject.Inject

@HiltAndroidApp
class SaimeApplication : Application() {
    @Inject
    lateinit var storageInitializer: StorageInitializer

    override fun onCreate() {
        super.onCreate()
        storageInitializer.start()
    }
}
