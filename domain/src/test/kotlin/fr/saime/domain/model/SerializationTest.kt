package fr.saime.domain.model

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.serialization.encodeToString

class SerializationTest {
    private val day = LocalDate.of(2026, 12, 24)
    private val instant = Instant.parse("2026-12-24T20:15:30.123Z")

    /** Chaque champ diffère de sa valeur par défaut. */
    private val settings = Settings(
        enabledGoals = setOf(GoalId.WATER, GoalId.SPORT),
        targets = GoalTargets(
            steps = 8_000,
            readingChapters = 2,
            sleepMinutes = 480,
            bedtime = LocalTime.of(0, 15),
            waterMl = 1_500,
        ),
        validationThreshold = 2,
        glassSizeMl = 330,
        bedtimeToleranceMinutes = 5,
        sportCycle = SportCycle(listOf(SportStepType.STRENGTH, SportStepType.REST)),
        trackedApps = listOf(TrackedApp("com.google.android.youtube", "YouTube", 30)),
        wakeTime = LocalTime.of(6, 45),
        notifications = NotificationSettings(
            intensity = NotificationIntensity.INTENSE,
            quietStart = LocalTime.of(21, 0),
            disabledKinds = setOf(NotificationKind.BEHIND_STEPS),
            liveWatch = false,
        ),
        pause = PausePeriod(day, day.plusDays(3)),
        firstName = "Zoé",
        currentBook = "L'Étranger",
        streakCommitmentDays = 14,
        onboardingDone = true,
        startDate = day,
        focus = FocusSettings(
            focusMinutes = 50,
            shortBreakMinutes = 10,
            longBreakMinutes = 30,
            focusesPerCycle = 3,
            autoStartBreak = false,
            autoStartFocus = true,
            endSound = false,
            endVibration = false,
            keepScreenOn = false,
        ),
    )

    private val celebrations = listOf(
        Celebration.GoalMet(day, GoalId.WATER),
        Celebration.DayValidated(day, streak = 7),
        Celebration.DayPerfect(day),
        Celebration.ChestAvailable(day),
        Celebration.LevelUp(day, level = 3),
        Celebration.BadgeEarned(day, BadgeId.PHOENIX),
        Celebration.StreakMilestone(day, streak = 7),
        Celebration.FreezeEarned(day),
        Celebration.FreezeUsed(day, streak = 6),
        Celebration.StreakRepaired(day, streak = 6),
        Celebration.StreakLost(day, lostStreak = 12),
    )

    private val player = PlayerState(
        sportPosition = 2,
        sportCyclesCompleted = 4,
        freezeEvents = FreezeEventKind.entries.map { FreezeEvent(day, it) },
        xpBonuses = listOf(XpBonus(day, 20, XpBonusReason.SEED_PLANTED)),
        badges = listOf(EarnedBadge(BadgeId.STREAK_3, day)),
        chests = listOf(
            Chest(day),
            Chest(day.minusDays(1), openedOn = day, reward = ChestReward.Xp(25)),
            Chest(day.minusDays(2), openedOn = day, reward = ChestReward.Freeze),
        ),
        pendingCelebrations = celebrations,
        lastOpenedAt = instant,
        lastClosure = DayClosure(day.minusDays(1), settings, SportCheckpoint(1, 4), SportCheckpoint(2, 4), listOf(1, 0)),
        weeklyPlans = listOf(ChosenPlan(day.minusDays(3), "water_2")),
    )

    private inline fun <reified T> roundTrip(value: T): T =
        SaimeJson.decodeFromString(SaimeJson.encodeToString(value))

    @Test
    fun `Settings survit à un aller-retour JSON`() {
        assertEquals(Settings(), roundTrip(Settings()))
        assertEquals(settings, roundTrip(settings))
    }

    @Test
    fun `PlayerState survit à un aller-retour JSON`() {
        assertEquals(PlayerState(), roundTrip(PlayerState()))
        assertEquals(player, roundTrip(player))
    }

    @Test
    fun `les champs manquants prennent leur valeur par défaut`() {
        assertEquals(Settings(), SaimeJson.decodeFromString("{}"))
        assertEquals(PlayerState(), SaimeJson.decodeFromString("{}"))
        assertEquals(
            Settings(targets = GoalTargets(steps = 8_000), notifications = NotificationSettings(liveWatch = false)),
            SaimeJson.decodeFromString("""{"targets":{"steps":8000},"notifications":{"liveWatch":false}}"""),
        )
        assertEquals(PlayerState(sportPosition = 1), SaimeJson.decodeFromString("""{"sportPosition":1}"""))
    }

    @Test
    fun `les champs inconnus sont ignorés, à tous les niveaux`() {
        assertEquals(
            Settings(glassSizeMl = 330, targets = GoalTargets(steps = 8_000)),
            SaimeJson.decodeFromString(
                """{"future":{"a":[1]},"glassSizeMl":330,"targets":{"steps":8000,"weightKg":70}}""",
            ),
        )
        assertEquals(
            PlayerState(badges = listOf(EarnedBadge(BadgeId.STREAK_3, day))),
            SaimeJson.decodeFromString(
                """{"future":1,"badges":[{"badge":"STREAK_3","date":"2026-12-24","rarity":"gold"}]}""",
            ),
        )
    }

    @Test
    fun `une intensité inconnue redevient Standard`() = assertEquals(
        Settings(),
        SaimeJson.decodeFromString("""{"notifications":{"intensity":"EXTREME"}}"""),
    )

    @Test
    fun `les valeurs par défaut sont écrites`() {
        val json = SaimeJson.encodeToString(Settings())

        assertTrue(""""steps":10000""" in json, json)
        assertTrue(""""bedtime":"23:00"""" in json, json)
    }

    @Test
    fun `les données exportables survivent à un aller-retour JSON`() {
        val entry = Entry(
            id = 3,
            goal = GoalId.SPORT,
            date = day,
            at = instant,
            value = 32.0,
            source = EntrySource.MANUAL,
            key = "hc-1",
            meta = mapOf(EntryMeta.TYPE to SportStepType.CARDIO.name),
        )
        val summary = DaySummary(
            date = day,
            goals = listOf(
                GoalProgress(
                    goal = GoalId.SPORT,
                    status = GoalStatus.MET,
                    value = 1.0,
                    target = 1.0,
                    ratio = 0.7f,
                    halfDone = true,
                    detail = mapOf(ProgressDetail.DUE_STEP to SportStepType.CARDIO.name),
                ),
            ),
            metCount = 1,
            activeCount = 1,
            threshold = 1,
            closed = true,
            paused = false,
            outcome = DayOutcome.PERFECT,
            xp = 60,
        )
        val suggestion = Suggestion("hc-1", day, instant, 32, SportStepType.CARDIO, "course", SuggestionStatus.ACCEPTED)
        val logged = NotificationLogEntry(1, NotificationKind.STREAK_SAVER, "guilt-3", instant, instant, instant)

        assertEquals(entry, roundTrip(entry))
        assertEquals(summary, roundTrip(summary))
        assertEquals(suggestion, roundTrip(suggestion))
        assertEquals(logged, roundTrip(logged))
        val focus = FocusSession(day, instant, plannedSeconds = 1_500, doneSeconds = 90, FocusOutcome.ABANDONED)
        assertEquals(focus, roundTrip(focus))
    }

    @Test
    fun `chaque état du minuteur survit à un aller-retour JSON`() {
        val step = FocusStep(FocusSegmentKind.LONG_BREAK, focusNumber = 4)
        val segment = FocusSegment(step, plannedSeconds = 900, startedAt = instant, date = day)
        val timers = listOf(
            FocusTimer.Idle,
            FocusTimer.Waiting(step),
            FocusTimer.Running(segment, instant.plusSeconds(900)),
            FocusTimer.Paused(segment, remainingMillis = 1_234),
        )
        for (timer in timers) assertEquals(timer, roundTrip<FocusTimer>(timer))
    }

    @Test
    fun `chaque célébration a une clé distincte`() =
        assertEquals(celebrations.size, celebrations.map { it.key }.toSet().size)
}
