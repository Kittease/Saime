package fr.saime.app.notif

import android.util.Log
import fr.saime.app.sync.TodayStateHolder
import fr.saime.domain.engine.notif.NotificationFollowUp
import fr.saime.domain.engine.notif.NotificationPlanner
import fr.saime.domain.engine.notif.PlannedNotification
import fr.saime.domain.engine.notif.PlannedSlot
import fr.saime.domain.engine.notif.PlannerInput
import fr.saime.domain.engine.notif.StreakStatus
import fr.saime.domain.model.DaySummary
import fr.saime.domain.model.NotificationKind
import fr.saime.domain.model.NotificationLogEntry
import fr.saime.domain.model.PlayerState
import fr.saime.domain.repo.EntryRepository
import fr.saime.domain.repo.NotificationLogRepository
import fr.saime.domain.repo.SettingsRepository
import fr.saime.domain.source.DayListener
import fr.saime.domain.time.Clock
import fr.saime.domain.usecase.RefreshResult
import java.time.Instant
import java.util.Optional
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Entrées relues pour les heures habituelles de lecture et de sport. */
private const val HISTORY_DAYS = 7L

/**
 * Le premier déverrouillage du jour après l'heure de lever, qui déclenche le brief du matin. Le service de veille le
 * fournit avec `@Binds` ; sans lui, le brief part 45 min après l'heure de lever.
 */
fun interface FirstUnlockSource {
    /** `null` s'il n'a pas encore eu lieu. */
    suspend fun firstUnlockAt(): Instant?
}

/**
 * Prévenu après chaque rafraîchissement, d'où qu'il vienne : met à jour ou retire les notifications affichées, envoie
 * celle que le planificateur juge due et pose l'alarme de la prochaine échéance. Il n'a donc pas d'autre point
 * d'entrée : une alarme ou un bouton ne font que rafraîchir la journée.
 */
@Singleton
class NotificationCenter @Inject constructor(
    private val clock: Clock,
    private val settings: SettingsRepository,
    private val entries: EntryRepository,
    private val log: NotificationLogRepository,
    private val firstUnlock: Optional<FirstUnlockSource>,
    private val access: NotificationAccess,
    private val tray: NotificationTray,
    private val alarm: PlannerAlarm,
    // Provider : l'état du jour dépend de RefreshDay, qui dépend de ses abonnés.
    private val today: Provider<TodayStateHolder>,
) : DayListener {
    /** `NOTIFY`, en debug, peut tomber pendant un rafraîchissement. */
    private val mutex = Mutex()

    override suspend fun onDayRefreshed(today: DaySummary, player: PlayerState) {
        val state = this.today.get().state.value ?: return
        mutex.withLock {
            val input = readInput(state)
            followUp(input, state)
            val plan = NotificationPlanner.plan(input)
            // Sans autorisation, rien n'apparaîtrait : ne pas noter au journal un envoi qui n'a pas eu lieu.
            if (access.canNotify()) plan.notification?.let { send(it, input.now, state) }
            alarm.schedule(plan.nextCheckAt)
        }
    }

    /**
     * Envoie tout de suite une notification de ce type, sans regarder l'heure ni le budget. Elle compte au journal
     * comme les autres. `null` s'il n'y a rien à dire (`STREAK_SAVER` sans rien à sauver).
     */
    suspend fun sendNow(kind: NotificationKind, state: RefreshResult): PlannedNotification? = mutex.withLock {
        val input = readInput(state)
        NotificationPlanner.compose(kind, input)?.also { send(it, input.now, state) }
    }

    /** Les rappels d'aujourd'hui si tout restait à faire, avec les réglages du moment : l'aperçu des réglages. */
    suspend fun typicalDay(state: RefreshResult): List<PlannedSlot> = mutex.withLock {
        NotificationPlanner.typicalDay(readInput(state))
    }

    private suspend fun readInput(state: RefreshResult): PlannerInput {
        val now = clock.now()
        val date = now.atZone(clock.zone()).toLocalDate()
        val recentEntries = entries.getRange(date.minusDays(HISTORY_DAYS)..date)
        NotificationFollowUp.newReactions(log.getSince(Instant.EPOCH), recentEntries)
            .forEach { (id, at) -> log.markActed(id, at) }
        return PlannerInput(
            now = now,
            zone = clock.zone(),
            settings = settings.get(),
            today = state.today,
            streak = StreakStatus(state.streak.current, state.streak.atRisk, state.streak.freezeStock),
            player = state.player,
            log = log.getSince(Instant.EPOCH),
            recentEntries = recentEntries,
            firstUnlockAt = firstUnlock.orElse(null)?.firstUnlockAt(),
        )
    }

    private fun followUp(input: PlannerInput, state: RefreshResult) {
        for (displayed in tray.displayed()) {
            // Absente du journal, elle vient de données effacées depuis.
            val sent = input.log.find { it.id == displayed.logId && it.kind == displayed.kind }
            val current = sent?.takeIf { NotificationFollowUp.isRelevant(it, input) }
                ?.let { NotificationPlanner.compose(it.kind, input, it.variant) }
            if (sent == null || current == null) {
                tray.withdraw(displayed.kind)
                Log.i(TAG, "${displayed.kind} retirée")
            } else {
                tray.update(displayed, current, sent, state.notificationMascot)
            }
        }
    }

    private suspend fun send(notification: PlannedNotification, now: Instant, state: RefreshResult) {
        val entry = NotificationLogEntry(kind = notification.kind, variant = notification.variant, sentAt = now)
        tray.show(notification, entry.copy(id = log.add(entry)), state.notificationMascot)
        Log.i(TAG, "${notification.kind} envoyée (${notification.variant})")
    }
}

private val RefreshResult.notificationMascot get() = NotificationMascot(level.stage, mascot.mood)
