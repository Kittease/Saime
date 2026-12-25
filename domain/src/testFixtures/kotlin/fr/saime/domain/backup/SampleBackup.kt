package fr.saime.domain.backup

import fr.saime.domain.model.BadgeId
import fr.saime.domain.model.Celebration
import fr.saime.domain.model.Chest
import fr.saime.domain.model.ChestReward
import fr.saime.domain.model.ChosenPlan
import fr.saime.domain.model.DayClosure
import fr.saime.domain.model.DayOutcome
import fr.saime.domain.model.DaySummary
import fr.saime.domain.model.EarnedBadge
import fr.saime.domain.model.Entry
import fr.saime.domain.model.EntryMeta
import fr.saime.domain.model.EntrySource
import fr.saime.domain.model.FocusOutcome
import fr.saime.domain.model.FocusSession
import fr.saime.domain.model.FocusSettings
import fr.saime.domain.model.FreezeEvent
import fr.saime.domain.model.FreezeEventKind
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalProgress
import fr.saime.domain.model.GoalStatus
import fr.saime.domain.model.GoalTargets
import fr.saime.domain.model.NotificationKind
import fr.saime.domain.model.NotificationLogEntry
import fr.saime.domain.model.NotificationSettings
import fr.saime.domain.model.PausePeriod
import fr.saime.domain.model.PlayerState
import fr.saime.domain.model.Settings
import fr.saime.domain.model.SportCheckpoint
import fr.saime.domain.model.SportCycle
import fr.saime.domain.model.SportStepType
import fr.saime.domain.model.Suggestion
import fr.saime.domain.model.SuggestionStatus
import fr.saime.domain.model.TrackedApp
import fr.saime.domain.model.XpBonus
import fr.saime.domain.model.XpBonusReason
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

/** Des données où chaque partie est remplie : deux journées validées, puis aujourd'hui en cours. */
object SampleBackup {
    val TODAY: LocalDate = LocalDate.of(2026, 12, 25)
    private val yesterday = TODAY.minusDays(1)
    private val start = TODAY.minusDays(2)
    private val now = Instant.parse("2026-12-25T11:00:00.123456789Z")

    val settings = Settings(
        enabledGoals = setOf(GoalId.WATER, GoalId.SPORT, GoalId.SCREEN_TIME),
        targets = GoalTargets(steps = 8_000, bedtime = LocalTime.of(0, 15)),
        validationThreshold = 2,
        glassSizeMl = 330,
        sportCycle = SportCycle(listOf(SportStepType.STRENGTH, SportStepType.REST)),
        trackedApps = listOf(TrackedApp("com.google.android.youtube", "YouTube", 30)),
        notifications = NotificationSettings(disabledKinds = setOf(NotificationKind.BEHIND_STEPS), liveWatch = false),
        pause = PausePeriod(TODAY.plusDays(5), TODAY.plusDays(8)),
        firstName = "Zoé",
        currentBook = "L'Étranger",
        streakCommitmentDays = 14,
        onboardingDone = true,
        startDate = start,
        focus = FocusSettings(focusMinutes = 50, focusesPerCycle = 3, autoStartFocus = true, endSound = false),
    )

    val data = AppData(
        settings = settings,
        player = PlayerState(
            sportPosition = 1,
            sportCyclesCompleted = 4,
            freezeEvents = listOf(FreezeEvent(start, FreezeEventKind.INITIAL)),
            xpBonuses = listOf(XpBonus(start, 20, XpBonusReason.SEED_PLANTED), XpBonus(TODAY, 25, XpBonusReason.CHEST)),
            badges = listOf(EarnedBadge(BadgeId.WALKER, yesterday), EarnedBadge(BadgeId.PERFECT_DAY, start)),
            chests = listOf(Chest(start, openedOn = TODAY, reward = ChestReward.Xp(25)), Chest(yesterday)),
            pendingCelebrations = listOf(
                Celebration.ChestAvailable(yesterday),
                Celebration.BadgeEarned(yesterday, BadgeId.WALKER),
            ),
            lastOpenedAt = now,
            lastClosure = DayClosure(
                yesterday,
                settings.copy(glassSizeMl = 250),
                SportCheckpoint(0, 4),
                SportCheckpoint(1, 4),
                stepsNow = listOf(1, 0),
            ),
            weeklyPlans = listOf(ChosenPlan(LocalDate.of(2026, 12, 14), "water_2")),
        ),
        entries = listOf(
            entry(3, GoalId.WATER, yesterday, 250.0),
            entry(4, GoalId.WATER, yesterday, 250.0),
            entry(7, GoalId.SPORT, yesterday, 32.0, key = "seance", EntryMeta.TYPE to "STRENGTH"),
            entry(9, GoalId.STEPS, TODAY, 8_200.0, key = "day", source = EntrySource.HEALTH_CONNECT),
        ),
        days = listOf(
            day(start, DayOutcome.PERFECT, xp = 80),
            day(yesterday, DayOutcome.VALIDATED, xp = 40),
            day(TODAY, DayOutcome.IN_PROGRESS, xp = 10, met = 1),
        ),
        seenCelebrations = listOf(Celebration.DayPerfect(start), Celebration.LevelUp(yesterday, level = 2)),
        suggestions = listOf(
            Suggestion(
                "a", yesterday, now.minusSeconds(90_000), 32, SportStepType.CARDIO, "course", SuggestionStatus.DISMISSED,
            ),
            Suggestion("b", TODAY, now.minusSeconds(3_600), 45, SportStepType.STRENGTH),
        ),
        notifications = listOf(
            NotificationLogEntry(
                kind = NotificationKind.MORNING_BRIEF,
                variant = "brief_3",
                sentAt = now.minusSeconds(7_200),
                openedAt = now.minusSeconds(7_000),
            ),
            NotificationLogEntry(
                kind = NotificationKind.BEHIND_WATER,
                variant = "water_1",
                sentAt = now.minusSeconds(3_600),
                actedAt = now,
            ),
        ),
        focusSessions = listOf(
            FocusSession(yesterday, now.minusSeconds(90_000), 3_000, 3_000, FocusOutcome.COMPLETED),
            FocusSession(TODAY, now.minusSeconds(3_600), 3_000, 720, FocusOutcome.ABANDONED),
        ),
    )

    val backup = Backup(exportedAt = now, appVersion = "0.1.0", data = data)

    private fun entry(
        id: Long,
        goal: GoalId,
        date: LocalDate,
        value: Double,
        key: String? = null,
        vararg meta: Pair<String, String>,
        source: EntrySource = EntrySource.MANUAL,
    ) = Entry(id, goal, date, now.minusSeconds(100_000 - id), value, source, key, meta.toMap())

    private fun day(date: LocalDate, outcome: DayOutcome, xp: Int, met: Int = 2) = DaySummary(
        date = date,
        goals = listOf(GoalId.WATER, GoalId.SPORT, GoalId.SCREEN_TIME).mapIndexed { index, goal ->
            val status = if (index < met) GoalStatus.MET else GoalStatus.PENDING
            GoalProgress(goal, status, value = 1.5, target = 2.0, ratio = 0.75f, halfDone = true, mapOf("k" to "v"))
        },
        metCount = met,
        activeCount = 3,
        threshold = 2,
        closed = outcome != DayOutcome.IN_PROGRESS,
        paused = false,
        outcome = outcome,
        xp = xp,
    )
}
