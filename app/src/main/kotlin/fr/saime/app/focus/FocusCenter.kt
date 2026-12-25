package fr.saime.app.focus

import fr.saime.domain.engine.focus.FocusAction
import fr.saime.domain.engine.focus.FocusChange
import fr.saime.domain.engine.focus.FocusEngine
import fr.saime.domain.engine.focus.FocusPhase
import fr.saime.domain.engine.focus.FocusStatus
import fr.saime.domain.engine.focus.endToAnnounce
import fr.saime.domain.model.FocusSettings
import fr.saime.domain.model.FocusTimer
import fr.saime.domain.repo.FocusRepository
import fr.saime.domain.repo.SettingsRepository
import fr.saime.domain.time.Clock
import fr.saime.domain.usecase.FocusActions
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Le minuteur Pomodoro dans l'application : écrans, notifications et alarme passent tous par lui.
 *
 * Après chaque changement, l'alarme de fin est reposée, la notification en cours mise à jour, et une fin de segment
 * annoncée. Un appel va au bout même si son appelant est annulé : une fin n'est donnée qu'une fois, la perdre la rendrait
 * muette.
 */
@Singleton
class FocusCenter @Inject constructor(
    private val clock: Clock,
    private val settings: SettingsRepository,
    private val focus: FocusRepository,
    private val actions: FocusActions,
    private val alarm: FocusAlarm,
    private val notifications: FocusNotifications,
) {
    /** L'état affiché doit être celui du dernier changement, pas d'un appel plus lent. */
    private val mutex = Mutex()

    /** Le minuteur à l'instant présent, réémis à chaque seconde qui passe. Collecté, il enregistre aussi les fins. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val status: Flow<FocusStatus> =
        combine(focus.timer, settings.settings.map { it.focus }.distinctUntilChanged(), ::Pair)
            .transformLatest { (timer, rules) ->
                while (true) {
                    val now = clock.now()
                    val status = FocusEngine.status(timer, rules, now, clock.zone())
                    emit(status)
                    if (timer !is FocusTimer.Running) break
                    // Le minuteur enregistré change alors, et cette boucle est remplacée.
                    if (timer.endsAt <= now) sync()
                    delay(status.remaining.toMillis().mod(SECOND_MILLIS).coerceAtLeast(MIN_WAIT_MILLIS))
                }
            }

    /** Un geste de l'utilisateur : ce qu'annonçait la dernière fin est réglé. */
    suspend fun perform(action: FocusAction): FocusChange = change(gesture = true) { actions.perform(action) }

    suspend fun edit(transform: (FocusSettings) -> FocusSettings): FocusChange = change { actions.edit(transform) }

    /**
     * Enregistre les fins passées. [lost] : le système a pu perdre l'alarme et les notifications, ou l'heure a changé ;
     * tout est reposé.
     */
    suspend fun sync(lost: Boolean = false): FocusChange = change(repost = lost) { actions.sync() }

    /** La vue du minuteur est à l'écran : l'annonce n'a plus rien à apprendre. */
    fun onShown() = notifications.withdrawEnd()

    private suspend fun change(
        gesture: Boolean = false,
        repost: Boolean = false,
        block: suspend () -> FocusChange,
    ): FocusChange = withContext(NonCancellable) {
        mutex.withLock {
            val change = block()
            val rules = settings.get().focus
            val now = clock.now()
            val status = FocusEngine.status(change.timer, rules, now, clock.zone())
            // Celle du minuteur enregistré : si elle vient de passer, l'alarme sonne aussitôt et la fin est annoncée.
            alarm.schedule((change.timer as? FocusTimer.Running)?.endsAt)
            notifications.showProgress(status, repost)
            if (gesture || status.phase == FocusPhase.IDLE) notifications.withdrawEnd()
            change.endToAnnounce(now)?.let { notifications.announce(it.segment.step, status, rules) }
            change
        }
    }

    private companion object {
        const val SECOND_MILLIS = 1000L

        /** Pour ne pas se réveiller juste avant la seconde suivante. */
        const val MIN_WAIT_MILLIS = 20L
    }
}
