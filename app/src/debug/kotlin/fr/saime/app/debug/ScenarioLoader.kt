package fr.saime.app.debug

import fr.saime.domain.engine.sport.SportCycleEngine
import fr.saime.domain.engine.sport.SportCycleState
import fr.saime.domain.engine.xp.XpEngine
import fr.saime.domain.model.Celebration
import fr.saime.domain.model.ChestReward
import fr.saime.domain.model.Entry
import fr.saime.domain.model.EntryKeys
import fr.saime.domain.model.EntryMeta
import fr.saime.domain.model.EntrySource
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.PausePeriod
import fr.saime.domain.model.Settings
import fr.saime.domain.model.SportStepType
import fr.saime.domain.model.XpBonus
import fr.saime.domain.model.XpBonusReason
import fr.saime.domain.repo.DayRepository
import fr.saime.domain.repo.EntryRepository
import fr.saime.domain.repo.PlayerRepository
import fr.saime.domain.repo.SettingsRepository
import fr.saime.domain.time.Clock
import fr.saime.domain.time.bedtimeToMinutes
import fr.saime.domain.usecase.RefreshDay
import fr.saime.domain.usecase.RefreshResult
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import javax.inject.Inject

/**
 * Remplace toutes les données par un [Scenario], en revivant chaque journée passée avec le vrai [RefreshDay] : la
 * série, l'XP, les badges et le cycle de sport sont ceux que l'application aurait calculés.
 */
class ScenarioLoader @Inject constructor(
    private val clock: DebugClock,
    private val settings: SettingsRepository,
    private val entries: EntryRepository,
    private val days: DayRepository,
    private val player: PlayerRepository,
    private val eraser: StorageEraser,
    private val refreshDay: RefreshDay,
) {
    /** Les dates partent d'aujourd'hui selon l'horloge de l'application, décalage compris. */
    suspend fun load(scenario: Scenario): RefreshResult {
        eraser.erase()
        scenario.time?.let { clock.setTo(clock.today().atTime(it)) }
        val today = clock.today()
        val start = today.minusDays(scenario.past.size.toLong())
        val dates = scenario.past.indices.map { start.plusDays(it.toLong()) }
        val pausedDates = dates.filterIndexed { index, _ -> scenario.past[index].paused }

        val rules = settings.update {
            it.copy(
                onboardingDone = true,
                startDate = start,
                pause = pausedDates.firstOrNull()?.let { from -> PausePeriod(from, until = pausedDates.last()) },
            )
        }
        val seed = XpBonus(start, XpEngine.SEED_PLANTED_XP, XpBonusReason.SEED_PLANTED)
        player.update { it.copy(xpBonuses = listOf(seed)) }

        dates.forEachIndexed { index, date ->
            live(date, scenario.past[index], scenario.past.getOrNull(index - 1), rules)
        }

        scenario.today?.let { entries.putAll(entriesOf(today, it, scenario.past.lastOrNull(), rules)) }
        // À part de l'application : ouverte, elle fêterait tout avant que ce soit marqué comme vu.
        quietRefresh(clock)()
        // Restent à montrer les deux événements de la nuit ; le reste masquerait l'écran à vérifier.
        markSeen { it !is Celebration.ChestAvailable && it !is Celebration.StreakLost }
        val now = clock.now()
        player.update { it.copy(lastOpenedAt = now) }
        return refreshDay()
    }

    /** Une soirée passée dans l'application : tout est noté, les coffres ouverts et les célébrations vues. */
    private suspend fun live(date: LocalDate, script: DayScript, eve: DayScript?, rules: Settings) {
        entries.putAll(entriesOf(date, script, eve, rules))
        quietRefresh(EveningClock(date, clock.zone()))()
        markSeen { true }
        player.update { state ->
            val toOpen = state.chests.filter { it.openedOn == null && it.availableOn <= date }
            state.copy(
                chests = state.chests.map { if (it in toOpen) it.copy(openedOn = date, reward = CHEST_REWARD) else it },
                xpBonuses = state.xpBonuses + toOpen.map { XpBonus(date, CHEST_REWARD.amount, XpBonusReason.CHEST) },
            )
        }
    }

    /** Calcule et enregistre comme le vrai, sans relire les sources ni prévenir personne. */
    private fun quietRefresh(clock: Clock) =
        RefreshDay(clock, settings, entries, days, player, sources = emptySet(), listeners = emptySet())

    private suspend fun markSeen(filter: (Celebration) -> Boolean) =
        player.get().pendingCelebrations.filter(filter).forEach { player.markCelebrationSeen(it.key) }

    /** La nuit finie le [date] a la durée de [script], mais commence au coucher de la veille, [eve]. */
    private suspend fun entriesOf(date: LocalDate, script: DayScript, eve: DayScript?, rules: Settings): List<Entry> {
        val bedtime = (eve ?: script).bedtime
        val now = clock.now()
        fun at(time: LocalTime): Instant = minOf(date.atTime(time).atZone(clock.zone()).toInstant(), now)

        // DEBUG l'emporte sur les vraies sources, qui relisent hier et aujourd'hui.
        fun measure(goal: GoalId, key: String, value: Int, at: LocalTime, meta: Map<String, String> = emptyMap()) =
            Entry(0, goal, date, at(at), value.toDouble(), EntrySource.DEBUG, key, meta)

        // MANUAL pour les gestes : ils s'annulent dans l'application comme les vrais.
        fun gesture(goal: GoalId, value: Int, at: LocalTime, meta: Map<String, String> = emptyMap()) =
            Entry(0, goal, date, at(at), value.toDouble(), EntrySource.MANUAL, key = null, meta)

        val asleepOn = if (bedtime >= LocalTime.NOON) date.minusDays(1) else date
        val asleepAt = asleepOn.atTime(bedtime).atZone(clock.zone()).toInstant()
        val night = mapOf(
            EntryMeta.START to asleepAt.toString(),
            EntryMeta.END to asleepAt.plusSeconds(script.sleepMinutes * 60L).toString(),
        )
        val dueStep = dueStep(rules, date)

        return buildList {
            add(measure(GoalId.SLEEP_DURATION, EntryKeys.NIGHT, script.sleepMinutes, WAKE_UP, night))
            add(measure(GoalId.BEDTIME, EntryKeys.NIGHT, bedtimeToMinutes(bedtime), WAKE_UP))
            add(
                measure(
                    GoalId.STEPS, EntryKeys.DAY, script.steps, EVENING,
                    mapOf(EntryMeta.LAST_DATA_AT to at(EVENING).toString()),
                ),
            )
            rules.trackedApps.forEach { app ->
                val label = mapOf(EntryMeta.LABEL to app.label)
                add(measure(GoalId.SCREEN_TIME, app.packageName, script.screenMinutes, EVENING, label))
            }
            repeat(script.glasses) { add(gesture(GoalId.WATER, rules.glassSizeMl, FIRST_GLASS.plusMinutes(it * 80L))) }
            if (script.sport && dueStep != SportStepType.REST) {
                add(gesture(GoalId.SPORT, SESSION_MINUTES, SPORT_TIME, mapOf(EntryMeta.TYPE to dueStep.name)))
            }
            repeat(script.chapters) { add(gesture(GoalId.READING, 1, READING_TIME.plusMinutes(it * 20L))) }
        }
    }

    /** L'étape due le [date]. Le cycle enregistré s'arrête à la veille : la clôture d'hier reste à faire. */
    private suspend fun dueStep(rules: Settings, date: LocalDate): SportStepType {
        val state = player.get()
        val current = SportCycleState(state.sportPosition, state.sportCyclesCompleted)
        val yesterday = date.minusDays(1)
        val open = yesterday >= rules.startDate && rules.pause?.contains(yesterday) != true
        val next = if (open) SportCycleEngine.close(rules.sportCycle, current, entries.getDay(yesterday)) else current
        return SportCycleEngine.dueStep(rules.sportCycle, next.position)
    }

    private class EveningClock(private val date: LocalDate, private val zone: ZoneId) : Clock {
        override fun now(): Instant = date.atTime(EVENING).atZone(zone).toInstant()
        override fun zone(): ZoneId = zone
    }

    private companion object {
        val WAKE_UP: LocalTime = LocalTime.of(7, 30)
        val FIRST_GLASS: LocalTime = LocalTime.of(8, 30)
        val SPORT_TIME: LocalTime = LocalTime.of(18, 15)
        val READING_TIME: LocalTime = LocalTime.of(21, 15)
        val EVENING: LocalTime = LocalTime.of(22, 0)
        const val SESSION_MINUTES = 35

        /** Fixe : le vrai tirage dépend de la date, et un gel trouvé changerait la suite de l'histoire. */
        val CHEST_REWARD = ChestReward.Xp(20)
    }
}
