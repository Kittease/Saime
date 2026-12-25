package fr.saime.domain.usecase

import fr.saime.domain.engine.badge.BadgeEngine
import fr.saime.domain.engine.badge.BadgeResult
import fr.saime.domain.engine.day.DayEvaluator
import fr.saime.domain.engine.mascot.MascotEngine
import fr.saime.domain.engine.mascot.MascotState
import fr.saime.domain.engine.streak.StreakEngine
import fr.saime.domain.engine.streak.StreakResult
import fr.saime.domain.engine.xp.ChestEngine
import fr.saime.domain.engine.xp.LevelProgress
import fr.saime.domain.engine.xp.XpEngine
import fr.saime.domain.model.Celebration
import fr.saime.domain.model.Chest
import fr.saime.domain.model.DaySummary
import fr.saime.domain.model.FreezeEvent
import fr.saime.domain.model.FreezeEventKind
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalProgress
import fr.saime.domain.model.PlayerState
import fr.saime.domain.repo.DayRepository
import fr.saime.domain.repo.EntryRepository
import fr.saime.domain.repo.PlayerRepository
import fr.saime.domain.repo.SettingsRepository
import fr.saime.domain.source.AutoSource
import fr.saime.domain.source.DayListener
import fr.saime.domain.source.SourceResult
import fr.saime.domain.time.Clock
import java.time.LocalDate
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/** L'état complet après un rafraîchissement. */
data class RefreshResult(
    val today: DaySummary,
    /** `null` le premier jour. */
    val yesterday: DaySummary?,
    val streak: StreakResult,
    val totalXp: Int,
    val level: LevelProgress,
    val badges: BadgeResult,
    /** Humeur et situation au moment du rafraîchissement : elles changent aussi avec l'heure. */
    val mascot: MascotState,
    /** L'état enregistré, célébrations en attente comprises. */
    val player: PlayerState,
    /** Celles que ce rafraîchissement a mises en file. */
    val newCelebrations: List<Celebration>,
    /** Résultat de chaque source, par [AutoSource.id]. */
    val sources: Map<String, SourceResult>,
    /** Erreurs levées par des [DayListener] ; les autres ont été prévenus. */
    val listenerFailures: List<Exception>,
)

/** Le coucher d'hier, celui de la nuit qui vient de finir (conception §2.2) ; `null` si hier ne le comptait pas. */
val RefreshResult.lastBedtime: GoalProgress?
    get() = yesterday?.goals?.find { it.goal == GoalId.BEDTIME }

/**
 * Le cœur de l'application (architecture §5) : relit les sources, clôture les journées passées, recalcule
 * aujourd'hui, la série, l'XP et les badges, met en file les célébrations et prévient les abonnés.
 *
 * Il doit y avoir une seule instance dans l'application : c'est elle qui fait attendre les appels simultanés. Pour la
 * même raison, une source ou un abonné ne doit pas appeler [RefreshDay] et attendre son résultat.
 *
 * L'historique commence à `Settings.startDate`, ou à la première journée enregistrée tant que l'accueil n'est pas
 * terminé.
 */
class RefreshDay(
    private val clock: Clock,
    private val settingsRepository: SettingsRepository,
    private val entryRepository: EntryRepository,
    private val dayRepository: DayRepository,
    private val playerRepository: PlayerRepository,
    private val sources: Set<AutoSource>,
    private val listeners: Set<DayListener>,
) {
    private val mutex = Mutex()
    private val _latest = MutableStateFlow<RefreshResult?>(null)

    /**
     * Le dernier résultat, d'où que vienne l'appel ; `null` avant le premier. Il est à jour avant que les abonnés
     * soient prévenus : ils peuvent le lire. Ses [RefreshResult.listenerFailures] sont donc toujours vides.
     */
    val latest: StateFlow<RefreshResult?> = _latest.asStateFlow()

    /**
     * Exécute [block] sans aucun rafraîchissement en même temps : celui en cours finit d'abord, les suivants attendent.
     * Pour remplacer toutes les données, qu'un rafraîchissement commencé avant réécrirait avec les anciennes. [block]
     * ne doit pas appeler [RefreshDay] : il s'attendrait lui-même.
     */
    suspend fun <T> withoutRefresh(block: suspend () -> T): T = mutex.withLock { block() }

    suspend operator fun invoke(): RefreshResult = mutex.withLock {
        val now = clock.now().atZone(clock.zone())
        val today = now.toLocalDate()
        val yesterday = today.minusDays(1)
        val saved = dayRepository.getRange(EPOCH..today).associateBy { it.date }
        val start = minOf(settingsRepository.get().startDate ?: saved.keys.firstOrNull() ?: today, today)
        val past = start.datesUntil(today).toList()
        val unclosed = past.filter { saved[it]?.closed != true }

        // Après quelques jours d'absence, les journées à clôturer ont aussi besoin de leurs mesures.
        val sourceResults = readSources((unclosed + yesterday + today).distinct().sorted())

        // Lus après les sources, qui peuvent prendre du temps : l'utilisateur a pu agir entre-temps.
        val settings = settingsRepository.get()
        val player = playerRepository.get()
        val entries = entryRepository.getRange(EPOCH..today)

        val entriesByDate = entries.groupBy { it.date }

        val rereadable = player.lastClosure?.date?.takeIf { it == yesterday && it in past }
        val settled = settleDays(
            toClose = (unclosed + listOfNotNull(rereadable)).distinct().sorted(),
            today = today,
            settings = settings,
            entries = entriesByDate,
            player = player,
        )
        val settledByDate = settled.closed.associateBy { it.date }
        // Données de la 0.2.0 ou d'avant : tous leurs couchers sont à décaler d'un jour, une fois.
        val shift = if (player.bedtimeShiftedOn == null) {
            BedtimeShift(saved.values.filter { it.date >= start }, player)
        } else {
            null
        }
        val history = past.map { date ->
            settledByDate[date] ?: saved.getValue(date).let { day ->
                // Une journée que la nuit suivante n'a jamais complétée l'est ici, au plus tard à la clôture du lendemain.
                if (shift == null && !day.awaitsBedtime) return@let day
                val rules = player.lastClosure?.takeIf { it.date == date }?.settings ?: settings
                DayEvaluator.withBedtime(day, entriesByDate, rules.bedtimeToleranceMinutes, date == yesterday)
            }
        }
        val completed = history
            .filter { saved[it.date]?.awaitsBedtime == true && !it.awaitsBedtime }
            .map { it.date }.toSet()

        val givenBack = shift?.freezesLost(history + settled.today, today).orEmpty()
        val streak = StreakEngine.replay(history, settled.today, player.freezeEvents + givenBack)
        val days = (history + settled.today).zip(streak.days) { day, streakDay ->
            day.copy(outcome = streakDay.outcome, xp = XpEngine.dayXp(day, streakDay.comeback))
        }
        val todaySummary = days.last()
        val xpGivenBack = listOfNotNull(shift?.xpLost(days, today))
        val totalXp = XpEngine.totalXp(days, player.xpBonuses + xpGivenBack)
        val chestsKeptBefore = player.bedtimeShiftedOn ?: today
        val level = XpEngine.levelProgress(totalXp)
        val badges = BadgeEngine.evaluate(
            closedDays = days.dropLast(1),
            today = todaySummary,
            entries = entries,
            player = player.copy(sportCyclesCompleted = settled.sport.cyclesCompleted),
        )

        val celebrations = DayCelebrations(
            days = days,
            streak = streak,
            chests = player.chests.updatedWith(days, chestsKeptBefore),
            level = level.level,
            newBadges = badges.new,
            knownFreezeEvents = player.freezeEvents,
        )
        // Dans cet ordre, une interruption entre deux écritures se rattrape au rafraîchissement suivant : une
        // célébration déjà en file ne se répète pas, et `lastClosure` empêche d'avancer deux fois le cycle.
        val queued = playerRepository.enqueueCelebrations(celebrations.due(settledByDate.keys, completed))
        player.pendingCelebrations.filter(celebrations::isRefuted)
            .forEach { playerRepository.markCelebrationSeen(it.key) }
        val updated = playerRepository.update { current ->
            // L'utilisateur a pu ouvrir un coffre ou changer son cycle de sport pendant le calcul.
            val edited = current.lastClosure
                ?.takeIf { it != player.lastClosure && it.date == settled.lastClosure?.date }
            val closure = if (edited == null) settled.lastClosure else settled.lastClosure?.copy(stepsNow = edited.stepsNow)
            val sport = when {
                edited != null && closure != null -> closure.sportNow
                current.sport == player.sport -> settled.sport
                else -> current.sport
            }
            current.copy(
                sportPosition = sport.position,
                sportCyclesCompleted = sport.cyclesCompleted,
                freezeEvents = streak.freezeEvents.withChestsOf(current.freezeEvents),
                xpBonuses = current.xpBonuses + xpGivenBack,
                badges = badges.earned,
                chests = current.chests.updatedWith(days, chestsKeptBefore),
                lastClosure = closure,
            )
        }
        val changed = days.filter { it != saved[it.date] }
        if (changed.isNotEmpty()) dayRepository.save(changed)
        // Noté en dernier : interrompu avant, le décalage recommence, quitte à compenser deux fois.
        val newPlayer = if (shift == null) updated else playerRepository.update { it.copy(bedtimeShiftedOn = today) }

        val result = RefreshResult(
            today = todaySummary,
            yesterday = days.getOrNull(days.lastIndex - 1),
            streak = streak,
            totalXp = totalXp,
            level = level,
            badges = badges,
            mascot = MascotEngine.state(
                today = todaySummary,
                streak = streak,
                time = now.toLocalTime(),
                level = level.level,
                settings = settings,
                chests = newPlayer.chests,
            ),
            player = newPlayer,
            newCelebrations = queued,
            sources = sourceResults,
            listenerFailures = emptyList(),
        )
        _latest.value = result
        result.copy(listenerFailures = notifyListeners(todaySummary, newPlayer))
    }

    private suspend fun readSources(days: List<LocalDate>): Map<String, SourceResult> = coroutineScope {
        sources.map { source -> async { source.id to read(source, days) } }.awaitAll().toMap()
    }

    /** Une source bloquée retiendrait tous les rafraîchissements suivants, d'où le délai maximal. */
    private suspend fun read(source: AutoSource, days: List<LocalDate>): SourceResult = try {
        withTimeoutOrNull(SOURCE_TIMEOUT) {
            if (source.isAvailable()) source.refresh(days) else SourceResult.Unavailable
        } ?: SourceResult.Failure("Pas de réponse après $SOURCE_TIMEOUT")
    } catch (e: Exception) {
        // Seule notre propre annulation remonte, pas un délai dépassé à l'intérieur de la source.
        currentCoroutineContext().ensureActive()
        SourceResult.Failure(e.message ?: e.toString(), e)
    }

    private suspend fun notifyListeners(today: DaySummary, player: PlayerState): List<Exception> =
        listeners.mapNotNull { listener ->
            try {
                listener.onDayRefreshed(today, player)
                null
            } catch (e: Exception) {
                currentCoroutineContext().ensureActive()
                e
            }
        }

    private companion object {
        /** Antérieur à toute donnée. */
        val EPOCH: LocalDate = LocalDate.ofEpochDay(0)
        val SOURCE_TIMEOUT = 10.seconds
    }
}

/**
 * Un coffre par journée parfaite de [days]. Un coffre ouvert, ou gagné avant [keptBefore], reste acquis même si la journée
 * n'est plus parfaite.
 */
private fun List<Chest>.updatedWith(days: List<DaySummary>, keptBefore: LocalDate): List<Chest> {
    val dates = days.map { it.date }.toSet()
    val deserved = days.mapNotNull(ChestEngine::chestFor)
    val kept = filter {
        it.openedOn != null || it.earnedOn < keptBefore || it.earnedOn !in dates || it in deserved
    }
    val known = kept.map { it.earnedOn }.toSet()
    return (kept + deserved.filter { it.earnedOn !in known }).sortedBy { it.earnedOn }
}

/** Le rejeu garde les gels trouvés dans les coffres, mais il ne connaît pas ceux trouvés depuis qu'il a commencé. */
private fun List<FreezeEvent>.withChestsOf(current: List<FreezeEvent>): List<FreezeEvent> =
    (filter { it.kind != FreezeEventKind.CHEST } + current.filter { it.kind == FreezeEventKind.CHEST })
        .sortedBy { it.date }
