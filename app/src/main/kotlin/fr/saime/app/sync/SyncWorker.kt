package fr.saime.app.sync

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.concurrent.TimeUnit

/** Filet de sécurité : rafraîchit la journée environ toutes les 15 minutes, application fermée comprise. */
@HiltWorker
class SyncWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val sync: DaySync,
) : CoroutineWorker(context, params) {

    /** Un échec n'annule pas les passages suivants. */
    override suspend fun doWork(): Result = if (sync.run("travail périodique")) Result.success() else Result.failure()

    companion object {
        const val UNIQUE_NAME = "day-sync"

        /** Le minimum permis par WorkManager. */
        const val PERIOD_MINUTES = 15L

        /** Sans effet si le travail est déjà programmé : relancer l'application ne repousse pas son échéance. */
        fun schedule(context: Context) {
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<SyncWorker>(PERIOD_MINUTES, TimeUnit.MINUTES).build(),
            )
        }
    }
}
