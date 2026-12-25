package fr.saime.app.notif

import android.content.Intent
import android.util.Log
import fr.saime.domain.engine.notif.NotificationAction
import fr.saime.domain.repo.NotificationLogRepository
import fr.saime.domain.time.Clock
import fr.saime.domain.usecase.ReadingActions
import fr.saime.domain.usecase.SportActions
import fr.saime.domain.usecase.UserGesture
import fr.saime.domain.usecase.WaterActions
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Ligne du journal à laquelle se rapporte une intention venue d'une notification. */
internal const val EXTRA_LOG_ID = "fr.saime.app.notif.LOG_ID"
internal const val NO_LOG_ID = -1L

internal const val TAG = "SaimeNotif"

/** Ce que l'utilisateur fait d'une notification : l'ouvrir, ou appuyer sur un de ses boutons. */
class NotificationResponses @Inject constructor(
    private val clock: Clock,
    private val log: NotificationLogRepository,
    private val gesture: UserGesture,
    private val water: WaterActions,
    private val reading: ReadingActions,
    private val sport: SportActions,
) {
    /** Le rafraîchissement qui suit le geste met la notification à jour, ou la retire. */
    suspend fun act(action: NotificationAction, logId: Long) {
        log.markActed(logId, clock.now())
        val result = when (action) {
            NotificationAction.ADD_GLASS -> water.addGlass()
            NotificationAction.ADD_CHAPTER -> reading.addChapter()
            NotificationAction.LOG_WORKOUT -> sport.completeDueSession()
        }
        Log.i(TAG, "Bouton $action : ${result.javaClass.simpleName}")
    }

    /** À appeler avec l'intention qui ouvre l'application ; sans effet si elle ne vient pas d'une notification. */
    fun noteOpening(intent: Intent) {
        val logId = intent.getLongExtra(EXTRA_LOG_ID, NO_LOG_ID)
        if (logId == NO_LOG_ID) return
        val at = clock.now()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                log.markOpened(logId, at)
                gesture.noteInteraction()
            } catch (e: Exception) {
                Log.e(TAG, "Ouverture non notée", e)
            }
        }
    }
}
