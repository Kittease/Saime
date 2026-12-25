package fr.saime.domain.engine.notif

import fr.saime.domain.engine.day.DayEvaluator
import fr.saime.domain.model.DayOutcome
import fr.saime.domain.model.DaySummary
import fr.saime.domain.model.Entry
import fr.saime.domain.model.EntryKeys
import fr.saime.domain.model.EntrySource
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.NotificationIntensity
import fr.saime.domain.model.NotificationKind
import fr.saime.domain.model.NotificationLogEntry
import fr.saime.domain.model.PlayerState
import fr.saime.domain.model.Settings
import fr.saime.domain.model.SportStepType
import fr.saime.domain.time.FixedClock.Companion.PARIS
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

internal val WEDNESDAY: LocalDate = LocalDate.of(2026, 12, 23)
internal val SUNDAY: LocalDate = LocalDate.of(2026, 12, 27)
internal val READY = Settings(onboardingDone = true, startDate = LocalDate.of(2026, 11, 1))
internal val NO_STREAK = StreakStatus(current = 0, atRisk = false, freezesInStock = 0)
internal val STREAK_OF_12 = StreakStatus(current = 12, atRisk = true, freezesInStock = 0)

internal fun instant(date: LocalDate, time: String): Instant = date.atTime(LocalTime.parse(time)).atZone(PARIS).toInstant()

internal fun Instant.local(): LocalDateTime = atZone(PARIS).toLocalDateTime()

internal fun NotificationIntensity.applied(settings: Settings = READY): Settings =
    settings.copy(notifications = settings.notifications.copy(intensity = this))

/**
 * Une journée évaluée par le vrai moteur. Par défaut : nuit et temps d'écran réussis (3/5), rien d'autre de fait.
 * Une valeur `null` est une donnée pas encore reçue. Le coucher est ici déjà connu, pour ne pas se mêler aux autres
 * objectifs ; une vraie soirée se décrit avec `bedtimeMinutes = null`, et il est alors à venir.
 */
internal fun day(
    date: LocalDate = WEDNESDAY,
    settings: Settings = READY,
    waterMl: Int = 0,
    chapters: Int = 0,
    steps: Int? = 2_000,
    sessions: Int = 0,
    sleepMinutes: Int? = 480,
    bedtimeMinutes: Int? = 650,
    screenMinutes: Int? = 5,
    dueStep: SportStepType = SportStepType.CARDIO,
): DaySummary {
    fun entry(goal: GoalId, value: Int, key: String? = null) =
        Entry(goal = goal, date = date, at = instant(date, "12:00"), value = value.toDouble(), source = EntrySource.MANUAL, key = key)
    val entries = listOfNotNull(
        entry(GoalId.WATER, waterMl),
        entry(GoalId.READING, chapters),
        steps?.let { entry(GoalId.STEPS, it, EntryKeys.DAY) },
        sleepMinutes?.let { entry(GoalId.SLEEP_DURATION, it, EntryKeys.NIGHT) },
        bedtimeMinutes?.let { entry(GoalId.BEDTIME, it, EntryKeys.NIGHT) },
        screenMinutes?.let { entry(GoalId.SCREEN_TIME, it, settings.trackedApps.first().packageName) },
    ) + List(sessions) { entry(GoalId.SPORT, 30) }
    val evaluation = DayEvaluator.evaluate(settings, entries, dueStep, closed = false)
    return DaySummary(
        date = date,
        goals = evaluation.goals,
        metCount = evaluation.metCount,
        activeCount = evaluation.activeCount,
        threshold = evaluation.threshold,
        closed = false,
        paused = settings.pause?.contains(date) == true,
        outcome = DayOutcome.IN_PROGRESS,
        xp = 0,
    )
}

internal fun input(
    now: Instant,
    settings: Settings = READY,
    today: DaySummary = day(now.local().toLocalDate(), settings),
    streak: StreakStatus = NO_STREAK,
    player: PlayerState = PlayerState(lastOpenedAt = now),
    log: List<NotificationLogEntry> = emptyList(),
    recentEntries: List<Entry> = emptyList(),
    firstUnlockAt: Instant? = null,
) = PlannerInput(now, PARIS, settings, today, streak, player, log, recentEntries, firstUnlockAt)

internal fun sent(kind: NotificationKind, at: Instant, variant: String = "test", actedAt: Instant? = null) =
    NotificationLogEntry(kind = kind, variant = variant, sentAt = at, actedAt = actedAt)

internal class Simulation(val log: List<NotificationLogEntry>, private val start: Instant) {
    val sent: List<NotificationLogEntry> get() = log.filter { it.sentAt >= start }
    val kinds: List<NotificationKind> get() = sent.map { it.kind }
    fun timeOf(kind: NotificationKind): LocalTime = sent.single { it.kind == kind }.sentAt.local().toLocalTime()
}

/** Consulte le planificateur chaque minute, en tenant le journal ; [inputAt] décrit l'état à chaque instant. */
internal fun simulate(
    from: LocalDate,
    days: Int = 1,
    log: List<NotificationLogEntry> = emptyList(),
    inputAt: (Instant, List<NotificationLogEntry>) -> PlannerInput,
): Simulation {
    val start = from.atStartOfDay(PARIS).toInstant()
    val end = from.plusDays(days.toLong()).atStartOfDay(PARIS).toInstant()
    val journal = log.toMutableList()
    generateSequence(start) { it.plusSeconds(60) }.takeWhile { it < end }.forEach { now ->
        NotificationPlanner.plan(inputAt(now, journal.toList())).notification?.let { journal += sent(it.kind, now, it.variant) }
    }
    return Simulation(journal, start)
}

/** Comme [simulate], mais ne se réveille qu'aux échéances demandées par le planificateur, comme les alarmes. */
internal fun simulateAlarms(
    from: LocalDate,
    days: Int = 1,
    inputAt: (Instant, List<NotificationLogEntry>) -> PlannerInput,
): Simulation {
    val start = from.atStartOfDay(PARIS).toInstant()
    val end = start + Duration.ofDays(days.toLong())
    val journal = mutableListOf<NotificationLogEntry>()
    var now: Instant? = start
    while (now != null && now < end) {
        val plan = NotificationPlanner.plan(inputAt(now, journal.toList()))
        plan.notification?.let { journal += sent(it.kind, now, it.variant) }
        check(plan.nextCheckAt.let { it == null || it > now }) { "Échéance dans le passé" }
        now = plan.nextCheckAt
    }
    return Simulation(journal, start)
}
