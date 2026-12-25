package fr.saime.app.screentime

import android.util.Log
import fr.saime.app.data.usage.ForegroundAppProbe
import fr.saime.app.notif.NotificationAccess
import fr.saime.app.sync.DaySync
import fr.saime.app.sync.TodayStateHolder
import fr.saime.domain.engine.screentime.AppScreenTime
import fr.saime.domain.engine.screentime.LiveUsage
import fr.saime.domain.engine.screentime.LiveWatchEngine
import fr.saime.domain.engine.screentime.LiveWatchTexts
import fr.saime.domain.model.TrackedApp
import fr.saime.domain.repo.EntryRepository
import fr.saime.domain.repo.SettingsRepository
import fr.saime.domain.time.Clock
import fr.saime.domain.usecase.RefreshResult
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * La veille en direct (conception §6.5), tant que [run] tourne : écran allumé, regarde quelle application est à
 * l'écran, tient la notification permanente à jour et envoie les alertes ; écran éteint, attend.
 *
 * Déroulement dans logcat, tag `SaimeWatch` ; chaque sonde aussi après `adb shell setprop log.tag.SaimeWatch DEBUG`.
 */
class LiveWatcher @Inject constructor(
    private val clock: Clock,
    private val screen: ScreenMonitor,
    private val probe: ForegroundAppProbe,
    private val sync: DaySync,
    private val today: TodayStateHolder,
    private val settings: SettingsRepository,
    private val entries: EntryRepository,
    private val memory: WatchMemory,
    private val access: NotificationAccess,
    private val notifications: WatchNotifications,
    private val stats: WatchStats,
) {
    /** Le temps d'une application au dernier rafraîchissement ; il avance ensuite tout seul. */
    private class Measure(val app: TrackedApp, val state: RefreshResult, val used: Duration, val at: Instant)

    /** @property limitAt fin du compte à rebours ; à la seconde, pour ne pas trembler d'une sonde à l'autre. */
    private class Live(val usage: LiveUsage, val limitAt: Instant?)

    private val screenOn = MutableStateFlow(false)
    private val live = MutableStateFlow<Live?>(null)

    /** Paquet de l'application suivie à l'écran, mesurée ou non. */
    private var watched: String? = null
    private var measure: Measure? = null
    private var dayAsked: LocalDate? = null

    /** Ne rend pas la main : à annuler pour arrêter la veille. */
    suspend fun run() = coroutineScope {
        launch {
            screen.events().collect { event ->
                when (event) {
                    ScreenEvent.ON -> noteScreen(on = true)
                    ScreenEvent.OFF -> noteScreen(on = false)
                    // À part : l'extinction de l'écran ne doit pas attendre la fin du rafraîchissement.
                    ScreenEvent.UNLOCKED -> launch { noteUnlock() }
                }
            }
        }
        launch { status().collect(notifications::showStatus) }
        // Processus relancé par le système : personne n'a encore calculé la journée.
        if (today.state.value == null) sync.run("veille")

        while (true) {
            screenOn.first { it }
            Log.i(TAG, "Écran allumé : sonde toutes les $INTERVAL")
            while (screenOn.value) {
                look()
                withTimeoutOrNull(INTERVAL) { screenOn.first { !it } }
            }
            Log.i(TAG, "Écran éteint : aucune sonde")
            follow(null)
        }
    }

    private fun noteScreen(on: Boolean) {
        stats.noteScreen(on)
        screenOn.value = on
    }

    private fun status(): Flow<WatchStatus> =
        combine(today.state.filterNotNull(), settings.settings, live) { state, rules, live ->
            if (live == null) {
                WatchStatus(LiveWatchTexts.summary(state.today, rules))
            } else {
                WatchStatus(LiveWatchTexts.countdown(live.usage), live = true, live.limitAt)
            }
        }.distinctUntilChanged()

    private suspend fun look() {
        val date = clock.today()
        // Une seule demande par jour : si elle échoue, les autres rafraîchissements prendront le relais.
        if (today.state.value?.today?.date != date && dayAsked != date) {
            dayAsked = date
            sync.run("nouvelle journée")
        }
        val visible = probe.foregroundPackage()
        stats.count(WatchEvent.PROBE)
        if (Log.isLoggable(TAG, Log.DEBUG)) Log.d(TAG, "Sonde : $visible")
        val app = LiveWatchEngine.watchedApp(visible, settings.get(), date)
        follow(app)
        if (app != null) {
            measure(app)?.let { alertIfDue(it, date) }
        }
    }

    /** À chaque changement d'application suivie, la journée est rafraîchie : le compte part d'une vraie mesure. */
    private suspend fun follow(app: TrackedApp?) {
        if (app?.packageName == watched) return
        watched = app?.packageName
        live.value = null
        notifications.withdrawAlert()
        Log.i(TAG, app?.let { "${it.label} à l'écran" } ?: "Application suivie quittée")
        sync.run(app?.let { "${it.label} ouverte" } ?: "application suivie quittée")
    }

    /** Le temps passé dans [app] jusqu'à maintenant, aussitôt montré ; `null` si le téléphone ne l'a pas mesuré. */
    private suspend fun measure(app: TrackedApp): LiveUsage? {
        val current = measure?.takeIf { it.state === today.state.value && it.app == app } ?: newMeasure(app)
        measure = current
        val usage = current?.let {
            LiveUsage(app, it.used + Duration.between(it.at, clock.now()).coerceAtLeast(Duration.ZERO))
        }
        live.value = usage?.let {
            Live(it, (current.at + it.limit - current.used).truncatedTo(ChronoUnit.SECONDS).takeUnless { _ -> it.exceeded })
        }
        return usage
    }

    private suspend fun newMeasure(app: TrackedApp): Measure? {
        val state = today.state.value ?: return null
        val minutes = AppScreenTime.of(listOf(app), entries.getDay(state.today.date)).single().minutes ?: return null
        return Measure(app, state, Duration.ofMillis((minutes * MILLIS_PER_MINUTE).toLong()), clock.now())
    }

    private suspend fun alertIfDue(estimate: LiveUsage, date: LocalDate) {
        val app = estimate.app
        val last = memory.lastAlert(date, app)
        if (LiveWatchEngine.alertDue(estimate, last) == null || !access.canNotify()) return
        // Une mesure fraîche confirme le palier, et l'objectif passe à « raté » avant que l'alerte le dise.
        sync.run("${app.label} près de sa limite")
        val usage = measure(app) ?: return
        val state = today.state.value ?: return
        val alert = LiveWatchEngine.alertDue(usage, last) ?: return
        memory.noteAlert(date, app, alert)
        notifications.showAlert(LiveWatchTexts.alert(alert, usage, state.today))
        Log.i(TAG, "Alerte $alert : ${app.label}, ${usage.used.toSeconds()} s sur ${usage.limit.toSeconds()}")
    }

    /** Le rafraîchissement qui suit laisse partir le brief du matin. */
    private suspend fun noteUnlock() {
        val now = clock.now()
        if (!LiveWatchEngine.isFirstUnlock(now, memory.firstUnlockAt(), settings.get().wakeTime, clock.zone())) return
        memory.noteFirstUnlock(now)
        Log.i(TAG, "Premier déverrouillage depuis le lever")
        sync.run("premier déverrouillage")
    }

    companion object {
        const val TAG = "SaimeWatch"

        /** Retard maximal d'une alerte. Une sonde prend 1 à 2 ms. */
        val INTERVAL = 2.seconds
        private const val MILLIS_PER_MINUTE = 60_000
    }
}
