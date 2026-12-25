package fr.saime.app.sync

import android.content.Context
import android.util.Log
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import dagger.hilt.android.qualifiers.ApplicationContext
import fr.saime.domain.usecase.UserGesture
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Branche la boucle de rafraîchissement au lancement : travail périodique et passages au premier plan. */
class SyncInitializer @Inject constructor(
    @ApplicationContext private val context: Context,
    private val sync: DaySync,
    private val gesture: UserGesture,
    private val today: TodayStateHolder,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** À appeler une seule fois, sur le fil principal. */
    fun start() {
        ProcessLifecycleOwner.get().lifecycle.addObserver(ForegroundObserver())
        // Hors du fil principal : la première demande ouvre la base de WorkManager.
        scope.launch { SyncWorker.schedule(context) }
    }

    /** `onStart` arrive quand un premier écran s'affiche, pas à chaque changement d'écran ni à chaque rotation. */
    private inner class ForegroundObserver : DefaultLifecycleObserver {
        private var opened = false

        override fun onStart(owner: LifecycleOwner) {
            val trigger = if (opened) "retour au premier plan" else "ouverture"
            opened = true
            today.setUpToDate(false)
            scope.launch {
                try {
                    gesture.noteInteraction()
                } catch (e: Exception) {
                    Log.e(DaySync.TAG, "Interaction non enregistrée", e)
                }
                sync.run(trigger)
                // Même en échec : l'état affiché est alors le meilleur que l'on ait.
                if (owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) today.setUpToDate(true)
            }
        }

        override fun onStop(owner: LifecycleOwner) = today.setUpToDate(false)
    }
}
