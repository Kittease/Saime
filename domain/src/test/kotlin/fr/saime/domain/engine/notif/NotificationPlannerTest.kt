package fr.saime.domain.engine.notif

import fr.saime.domain.model.DaySummary
import fr.saime.domain.model.Entry
import fr.saime.domain.model.EntrySource
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.NotificationIntensity
import fr.saime.domain.model.NotificationIntensity.GENTLE
import fr.saime.domain.model.NotificationIntensity.INTENSE
import fr.saime.domain.model.NotificationIntensity.STANDARD
import fr.saime.domain.model.NotificationKind
import fr.saime.domain.model.NotificationKind.ANCHOR_READING
import fr.saime.domain.model.NotificationKind.ANCHOR_SPORT
import fr.saime.domain.model.NotificationKind.BEHIND_STEPS
import fr.saime.domain.model.NotificationKind.BEHIND_WATER
import fr.saime.domain.model.NotificationKind.FAREWELL
import fr.saime.domain.model.NotificationKind.FRESH_START
import fr.saime.domain.model.NotificationKind.MORNING_BRIEF
import fr.saime.domain.model.NotificationKind.STREAK_SAVER
import fr.saime.domain.model.NotificationKind.WEEKLY_RECAP
import fr.saime.domain.model.NotificationKind.WIND_DOWN
import fr.saime.domain.model.NotificationLogEntry
import fr.saime.domain.model.PausePeriod
import fr.saime.domain.model.PlayerState
import fr.saime.domain.model.Settings
import fr.saime.domain.model.SportStepType
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NotificationPlannerTest {

    private fun simulateDay(
        intensity: NotificationIntensity,
        streak: StreakStatus = NO_STREAK,
        date: LocalDate = WEDNESDAY,
    ) = simulate(date) { now, log -> input(now, intensity.applied(), streak = streak, log = log) }

    private fun Settings.quiet(start: String, wake: String = "07:30") = copy(
        wakeTime = LocalTime.parse(wake),
        notifications = notifications.copy(quietStart = LocalTime.parse(start)),
    )

    private fun Settings.bedtime(time: String) = copy(targets = targets.copy(bedtime = LocalTime.parse(time)))

    // region Budget et priorités

    @Test
    fun `budget - une journée où rien n'est fait remplit exactement le budget de l'intensité`() {
        assertEquals(2, simulateDay(GENTLE).kinds.size)
        assertEquals(4, simulateDay(STANDARD).kinds.size)
        assertEquals(6, simulateDay(INTENSE).kinds.size)
    }

    @Test
    fun `budget - une de plus quand la série est en danger`() {
        assertEquals(3, simulateDay(GENTLE, STREAK_OF_12).kinds.size)
        assertEquals(5, simulateDay(STANDARD, STREAK_OF_12).kinds.size)
        assertEquals(7, simulateDay(INTENSE, STREAK_OF_12, SUNDAY).kinds.size)
    }

    @Test
    fun `budget - jamais dépassé, même le dimanche où le bilan s'ajoute`() {
        for (intensity in NotificationIntensity.entries) {
            assertEquals(intensity.dailyBudget, simulateDay(intensity, date = SUNDAY).kinds.size)
        }
    }

    @Test
    fun `priorité - la place de la série et celle du coucher sont gardées dès le matin`() {
        assertEquals(listOf(STREAK_SAVER, WIND_DOWN), simulateDay(GENTLE).kinds)
        assertEquals(listOf(MORNING_BRIEF, ANCHOR_SPORT, STREAK_SAVER, WIND_DOWN), simulateDay(STANDARD).kinds)
        assertEquals(
            listOf(MORNING_BRIEF, BEHIND_WATER, ANCHOR_SPORT, ANCHOR_READING, STREAK_SAVER, WIND_DOWN),
            simulateDay(INTENSE).kinds,
        )
    }

    @Test
    fun `priorité - avec deux places à 20 h 45, la lecture cède, puis la série et le coucher passent`() {
        val log = listOf(MORNING_BRIEF, ANCHOR_SPORT).map { sent(it, instant(WEDNESDAY, "17:30")) }
        val evening = simulate(WEDNESDAY, log = log) { now, journal -> input(now, log = journal) }
        assertEquals(listOf(STREAK_SAVER, WIND_DOWN), evening.kinds.drop(log.size))
    }

    @Test
    fun `priorité - la toute dernière place va à la série plutôt qu'au coucher`() {
        val log = listOf(MORNING_BRIEF, ANCHOR_SPORT, BEHIND_WATER).map { sent(it, instant(WEDNESDAY, "17:30")) }
        val evening = simulate(WEDNESDAY, log = log) { now, journal -> input(now, log = journal) }
        assertEquals(listOf(STREAK_SAVER), evening.kinds.drop(log.size))
    }

    @Test
    fun `priorité - une place gardée pour rien est rendue`() {
        // Journée déjà validée : STREAK_SAVER n'a pas lieu d'être, le brief prend sa place.
        val validated = day(waterMl = 2_000, sessions = 1)
        val kinds = simulate(WEDNESDAY) { now, log -> input(now, GENTLE.applied(), validated, log = log) }.kinds
        assertEquals(listOf(MORNING_BRIEF, WIND_DOWN), kinds)
    }

    @Test
    fun `budget - avoir sauvé la série ne supprime pas le rappel du coucher`() {
        val result = simulate(WEDNESDAY) { now, log ->
            val saved = now >= instant(WEDNESDAY, "21:30")
            input(
                now,
                today = if (saved) day(waterMl = 2_000, chapters = 1) else day(),
                streak = if (saved) StreakStatus(13, atRisk = false, freezesInStock = 0) else STREAK_OF_12,
                log = log,
            )
        }
        assertEquals(listOf(MORNING_BRIEF, ANCHOR_SPORT, ANCHOR_READING, STREAK_SAVER, WIND_DOWN), result.kinds)
    }

    @Test
    fun `deux créneaux rattrapés en retard ne partent pas l'un sur l'autre`() {
        val now = instant(WEDNESDAY, "21:15")
        val first = NotificationPlanner.plan(input(now, INTENSE.applied()))
        assertEquals(STREAK_SAVER, first.notification?.kind)
        assertEquals(now + Duration.ofMinutes(15), first.nextCheckAt)

        val log = listOf(sent(STREAK_SAVER, now))
        assertNull(NotificationPlanner.plan(input(now.plusSeconds(60), INTENSE.applied(), log = log)).notification)
        val next = NotificationPlanner.plan(input(first.nextCheckAt!!, INTENSE.applied(), log = log))
        assertEquals(ANCHOR_READING, next.notification?.kind)
    }

    @Test
    fun `un type désactivé ne part jamais et ne garde pas de place`() {
        val settings = READY.copy(notifications = READY.notifications.copy(disabledKinds = setOf(STREAK_SAVER, BEHIND_WATER)))
        val kinds = simulate(WEDNESDAY) { now, log -> input(now, settings, log = log) }.kinds
        assertEquals(listOf(MORNING_BRIEF, ANCHOR_SPORT, ANCHOR_READING, WIND_DOWN), kinds)
    }

    // endregion
    // region Silence et horaires

    @Test
    fun `silence - rien entre 22 h 30 et 7 h 30, sur deux semaines`() {
        val result = simulate(WEDNESDAY, days = 14) { now, log -> input(now, INTENSE.applied(), streak = STREAK_OF_12, log = log) }
        assertTrue(result.sent.isNotEmpty())
        result.sent.forEach {
            val time = it.sentAt.local().toLocalTime()
            assertTrue(time >= LocalTime.of(7, 30) && time < LocalTime.of(22, 30), "${it.kind} à $time")
        }
    }

    @Test
    fun `silence - les bornes, avant et après minuit`() {
        fun quiet(time: String, settings: Settings) =
            NotificationSchedule(input(instant(WEDNESDAY, time), settings)).isQuiet(instant(WEDNESDAY, time))
        assertFalse(quiet("22:29", READY))
        assertTrue(quiet("22:30", READY))
        assertTrue(quiet("07:29", READY))
        assertFalse(quiet("07:30", READY))
        val late = READY.quiet(start = "00:30")
        assertFalse(quiet("23:59", late))
        assertFalse(quiet("00:29", late))
        assertTrue(quiet("00:30", late))
    }

    @Test
    fun `coucher - 45 min avant l'heure visée`() {
        assertEquals(LocalTime.of(22, 15), simulateDay(STANDARD).timeOf(WIND_DOWN))
        val early = READY.bedtime("22:00")
        val result = simulate(WEDNESDAY) { now, log -> input(now, early, log = log) }
        assertEquals(LocalTime.of(21, 15), result.timeOf(WIND_DOWN))
    }

    @Test
    fun `coucher - juste avant le silence si l'heure y tombe de peu, jamais sinon`() {
        val soon = simulate(WEDNESDAY) { now, log -> input(now, READY.bedtime("23:30"), log = log) }
        assertEquals(LocalTime.of(22, 20), soon.timeOf(WIND_DOWN))
        val late = simulate(WEDNESDAY) { now, log -> input(now, READY.bedtime("01:00"), log = log) }
        assertFalse(WIND_DOWN in late.kinds)
    }

    @Test
    fun `coucher - pas de rappel si l'objectif est désactivé`() {
        val settings = READY.copy(enabledGoals = GoalId.entries.toSet() - GoalId.BEDTIME)
        val kinds = simulate(WEDNESDAY) { now, log -> input(now, settings, log = log) }.kinds
        assertFalse(WIND_DOWN in kinds)
    }

    @Test
    fun `série en danger - avancée si le silence commence avant 21 h`() {
        val result = simulate(WEDNESDAY) { now, log -> input(now, READY.quiet("20:30"), log = log) }
        assertEquals(LocalTime.of(20, 20), result.timeOf(STREAK_SAVER))
    }

    @Test
    fun `brief - au premier déverrouillage, ou 45 min après le lever`() {
        assertEquals(LocalTime.of(8, 15), simulateDay(STANDARD).timeOf(MORNING_BRIEF))
        val unlock = instant(WEDNESDAY, "07:42")
        val result = simulate(WEDNESDAY) { now, log -> input(now, log = log, firstUnlockAt = unlock.takeIf { it <= now }) }
        assertEquals(LocalTime.of(7, 42), result.timeOf(MORNING_BRIEF))
    }

    @Test
    fun `bilan - le dimanche vers 19 h seulement`() {
        val result = simulate(WEDNESDAY, days = 7) { now, log -> input(now, INTENSE.applied(), log = log) }
        val recap = result.sent.single { it.kind == WEEKLY_RECAP }.sentAt.local()
        assertEquals(SUNDAY, recap.toLocalDate())
        assertTrue(recap.toLocalTime() in LocalTime.of(18, 50)..LocalTime.of(19, 10))
    }

    @Test
    fun `décalage - le même pour une date donnée, dans les 10 min, et variable d'un jour à l'autre`() {
        for (kind in listOf(BEHIND_WATER, BEHIND_STEPS, STREAK_SAVER, WEEKLY_RECAP, FRESH_START)) {
            val offsets = (0L until 365).map { jitterMinutes(kind, WEDNESDAY.plusDays(it)) }
            assertEquals(offsets, (0L until 365).map { jitterMinutes(kind, WEDNESDAY.plusDays(it)) })
            assertTrue(offsets.all { abs(it) <= 10 })
            assertEquals(21, offsets.distinct().size)
        }
    }

    @Test
    fun `décalage - appliqué au créneau, quelle que soit l'heure de l'appel`() {
        val expected = LocalTime.of(21, 0).plusMinutes(jitterMinutes(STREAK_SAVER, WEDNESDAY).toLong())
        for (time in listOf("08:00", "14:00", "20:00")) {
            val slots = NotificationSchedule(input(instant(WEDNESDAY, time))).slots(WEDNESDAY)
            assertEquals(expected, slots.single { it.kind == STREAK_SAVER }.start.local().toLocalTime())
        }
        assertEquals(expected, simulateDay(STANDARD).timeOf(STREAK_SAVER))
    }

    // endregion
    // region Rappels d'habitude et de retard

    @Test
    fun `aucun rappel pour un objectif atteint`() {
        val done = day(waterMl = 2_000, chapters = 1, steps = 10_000, sessions = 1)
        val kinds = simulate(WEDNESDAY) { now, log -> input(now, INTENSE.applied(), done, log = log) }.kinds
        assertEquals(listOf(MORNING_BRIEF, WIND_DOWN), kinds)
    }

    @Test
    fun `chaque rappel disparaît quand son objectif est atteint`() {
        fun relevant(kind: NotificationKind, today: DaySummary) =
            NotificationPlanner.isRelevant(kind, input(instant(WEDNESDAY, "18:00"), today = today))
        assertTrue(relevant(ANCHOR_READING, day()))
        assertFalse(relevant(ANCHOR_READING, day(chapters = 1)))
        assertTrue(relevant(ANCHOR_SPORT, day()))
        assertFalse(relevant(ANCHOR_SPORT, day(sessions = 1)))
        assertFalse(relevant(ANCHOR_SPORT, day(dueStep = SportStepType.REST)))
        assertTrue(relevant(BEHIND_WATER, day(waterMl = 750)))
        assertFalse(relevant(BEHIND_WATER, day(waterMl = 1_000)))
        assertTrue(relevant(BEHIND_STEPS, day(steps = 4_999)))
        assertFalse(relevant(BEHIND_STEPS, day(steps = 5_000)))
    }

    @Test
    fun `pas - aucun reproche tant que la montre n'a rien envoyé`() =
        assertFalse(NotificationPlanner.isRelevant(BEHIND_STEPS, input(instant(WEDNESDAY, "17:15"), today = day(steps = null))))

    @Test
    fun `retard - les pas seulement si l'eau n'est pas partie`() {
        // Sept places pour six rappels : c'est bien la règle qui retient les pas, pas le budget.
        val both = simulateDay(INTENSE, STREAK_OF_12).kinds
        assertTrue(BEHIND_WATER in both && BEHIND_STEPS !in both)
        val hydrated = day(waterMl = 1_250)
        val steps = simulate(WEDNESDAY) { now, log -> input(now, INTENSE.applied(), hydrated, log = log) }
        assertTrue(BEHIND_STEPS in steps.kinds && BEHIND_WATER !in steps.kinds)
        assertTrue(steps.timeOf(BEHIND_STEPS) in LocalTime.of(16, 50)..LocalTime.of(17, 10))
    }

    private fun entry(goal: GoalId, date: LocalDate, time: String, on: LocalDate = date) =
        Entry(goal = goal, date = date, at = instant(on, time), value = 1.0, source = EntrySource.MANUAL)

    private fun anchorTime(kind: NotificationKind, entries: List<Entry>): LocalTime =
        NotificationSchedule(input(instant(WEDNESDAY, "12:00"), recentEntries = entries))
            .slots(WEDNESDAY).single { it.kind == kind }.start.local().toLocalTime()

    @Test
    fun `ancrage - lecture vers 22 h depuis 7 jours, rappel à 21 h 30`() {
        val times = listOf("21:50", "22:05", "22:00", "21:55", "22:10", "22:00", "13:00")
        val entries = times.mapIndexed { i, time -> entry(GoalId.READING, WEDNESDAY.minusDays(i + 1L), time) }
        assertEquals(LocalTime.of(21, 30), anchorTime(ANCHOR_READING, entries))
        val result = simulate(WEDNESDAY) { now, log -> input(now, INTENSE.applied(), log = log, recentEntries = entries) }
        assertEquals(LocalTime.of(21, 30), result.timeOf(ANCHOR_READING))
    }

    @Test
    fun `ancrage - sans historique, 20 h 45 pour la lecture et 17 h 30 pour le sport`() {
        assertEquals(LocalTime.of(20, 45), simulateDay(INTENSE).timeOf(ANCHOR_READING))
        assertEquals(LocalTime.of(17, 30), simulateDay(INTENSE).timeOf(ANCHOR_SPORT))
    }

    @Test
    fun `ancrage - un autre objectif, un jour trop ancien ou une saisie rattrapée ne comptent pas`() {
        val entries = (1L..3).map { entry(GoalId.SPORT, WEDNESDAY.minusDays(it), "12:00") } +
            (8L..12).map { entry(GoalId.READING, WEDNESDAY.minusDays(it), "12:00") } +
            (1L..5).map { entry(GoalId.READING, WEDNESDAY.minusDays(it), "09:00", on = WEDNESDAY.minusDays(it - 1)) }
        assertEquals(LocalTime.of(20, 45), anchorTime(ANCHOR_READING, entries))
        assertEquals(LocalTime.of(11, 30), anchorTime(ANCHOR_SPORT, entries))
    }

    @Test
    fun `ancrage - moins de trois jours ne font pas une habitude, et seule la première entrée du jour compte`() {
        val twoDays = (1L..2).map { entry(GoalId.READING, WEDNESDAY.minusDays(it), "13:00") }
        assertEquals(LocalTime.of(20, 45), anchorTime(ANCHOR_READING, twoDays))
        assertEquals(LocalTime.of(20, 45), anchorTime(ANCHOR_READING, twoDays + entry(GoalId.READING, WEDNESDAY, "11:00")))
        val twice = (1L..4).flatMap {
            val date = WEDNESDAY.minusDays(it)
            listOf(entry(GoalId.READING, date, "20:00"), entry(GoalId.READING, date, "22:00"))
        }
        assertEquals(LocalTime.of(19, 30), anchorTime(ANCHOR_READING, twice))
    }

    // endregion
    // region Série en danger

    private fun saver(
        today: DaySummary,
        streak: StreakStatus = STREAK_OF_12,
        time: String = "21:15",
    ): PlannedNotification? = NotificationPlanner.plan(input(instant(WEDNESDAY, time), today = today, streak = streak))
        .notification?.takeIf { it.kind == STREAK_SAVER }

    @Test
    fun `série en danger - à 3 sur 5, cite 2 verres et 1 chapitre, avec leurs boutons`() {
        val today = day(waterMl = 1_500)
        assertEquals(3, today.metCount)
        val planner = input(instant(WEDNESDAY, "21:15"), today = today, streak = STREAK_OF_12)
        val notification = assertNotNull(NotificationPlanner.plan(planner).notification)
        assertEquals(STREAK_SAVER, notification.kind)
        assertEquals(listOf(NotificationAction.ADD_GLASS, NotificationAction.ADD_CHAPTER), notification.actions)
        assertEquals(NotificationChannelId.STREAK, notification.channel)

        // Quelle que soit la variante tirée.
        val variants = NotificationComposer(planner).candidates(STREAK_SAVER)
        assertTrue(variants.size >= 8)
        variants.forEach {
            val text = assertNotNull(NotificationPlanner.compose(STREAK_SAVER, planner, it.id)).text
            assertTrue("2 verres" in text && "1 chapitre" in text, text)
        }
    }

    @Test
    fun `série en danger - le chemin va du moins coûteux au plus coûteux`() {
        fun path(today: DaySummary, minutes: Long = 180) =
            rescuePath(today, READY, minutes, minutesToBedtime = minutes)?.map { it.goal to it.amount }
        assertEquals(listOf(GoalId.READING to 1, GoalId.WATER to 8), path(day()))
        assertEquals(listOf(GoalId.STEPS to 500, GoalId.READING to 1), path(day(steps = 9_500)))
        assertEquals(listOf(GoalId.WATER to 1), path(day(waterMl = 1_900, sessions = 1)))
        assertEquals(
            listOf(GoalId.WATER to 2, GoalId.READING to 1, GoalId.SPORT to 1),
            path(day(waterMl = 1_500, bedtimeMinutes = 800)),
        )
        assertNull(path(day(waterMl = 2_000, chapters = 1)), "journée déjà validée")
        assertNull(path(day(waterMl = 1_500), minutes = 20), "plus assez de temps avant minuit")
    }

    /** Un vrai soir : le coucher est à venir. */
    private fun tonight(waterMl: Int = 0, chapters: Int = 0, sessions: Int = 0, settings: Settings = READY) =
        day(waterMl = waterMl, chapters = chapters, sessions = sessions, bedtimeMinutes = null, settings = settings)

    @Test
    fun `série en danger - le coucher du soir se propose, après les gestes courts et avant une séance`() {
        fun path(time: String, today: DaySummary, settings: Settings = READY) =
            input(instant(WEDNESDAY, time), settings, today).rescuePath()?.map { it.goal }

        // Nuit, écran, lecture et sport : il manque un objectif, et l'eau est loin.
        val oneShort = tonight(chapters = 1, sessions = 1)
        assertEquals(listOf(GoalId.BEDTIME), path("21:15", oneShort))
        assertEquals(listOf(GoalId.WATER), path("21:15", tonight(waterMl = 1_500, chapters = 1, sessions = 1)))
        assertEquals(listOf(GoalId.BEDTIME), path("21:15", tonight(waterMl = 2_000, chapters = 1)))
        assertEquals(listOf(GoalId.READING, GoalId.BEDTIME), path("21:15", tonight(waterMl = 2_000)))
    }

    @Test
    fun `série en danger - passé l'heure limite du coucher, un autre chemin prend sa place`() {
        val oneShort = tonight(chapters = 1, sessions = 1)
        fun path(time: String, settings: Settings = READY) =
            input(instant(WEDNESDAY, time), settings, oneShort).rescuePath()?.map { it.goal }

        assertEquals(listOf(GoalId.BEDTIME), path("23:15"))
        // Huit verres en 44 min.
        assertEquals(listOf(GoalId.WATER), path("23:16"))
        assertNull(path("23:40"))

        val afterMidnight = READY.copy(targets = READY.targets.copy(bedtime = LocalTime.of(0, 30)))
        assertEquals(listOf(GoalId.BEDTIME), path("23:59", afterMidnight))
    }

    @Test
    fun `série en danger - ce qui accompagne le coucher doit tenir avant lui`() {
        fun path(time: String) =
            input(instant(WEDNESDAY, time), today = tonight(waterMl = 2_000)).rescuePath()?.map { it.goal }
        assertEquals(listOf(GoalId.READING, GoalId.BEDTIME), path("22:55"))
        // Un chapitre ne tient plus avant 23 h 15, et une séance en plus ne tient pas avant minuit.
        assertNull(path("23:05"))
    }

    @Test
    fun `série en danger - quand le coucher suffit, le texte donne l'heure limite et non minuit`() {
        val planner = input(instant(WEDNESDAY, "21:15"), today = tonight(chapters = 1, sessions = 1), streak = STREAK_OF_12)
        val variants = NotificationComposer(planner).candidates(STREAK_SAVER)
        assertTrue(variants.size >= 8, "${variants.size}")
        variants.forEach {
            val saver = assertNotNull(NotificationPlanner.compose(STREAK_SAVER, planner, it.id))
            assertTrue("23\u00A0h\u00A015" in saver.text, saver.text)
            assertTrue("minuit" !in saver.title + saver.text, saver.text)
            assertEquals(emptyList(), saver.actions)
        }
    }

    @Test
    fun `le rappel du coucher concerne celui de la journée en cours`() {
        val evening = input(instant(WEDNESDAY, "22:16"), today = tonight())
        assertTrue(NotificationPlanner.isRelevant(NotificationKind.WIND_DOWN, evening))
        val texts = NotificationComposer(evening).candidates(NotificationKind.WIND_DOWN)
        assertTrue(texts.size >= 8)
        assertTrue(texts.none { "compte pour demain" in it.title })
    }

    @Test
    fun `série en danger - une nuit trop courte, un coucher tardif ou une donnée absente ne se rattrapent pas`() {
        // Nuit de 5 h, coucher raté, limite d'écran dépassée : 4 objectifs possibles au mieux.
        val lost = day(waterMl = 1_750, sleepMinutes = 300, bedtimeMinutes = 800, screenMinutes = 40)
        assertNull(rescuePath(lost, READY, minutesLeft = 900, minutesToBedtime = 900))
        val unknown = day(waterMl = 1_750, steps = null, sleepMinutes = null, bedtimeMinutes = 800)
        assertNull(rescuePath(unknown, READY, minutesLeft = 900, minutesToBedtime = 900))
        assertNull(saver(lost))
    }

    @Test
    fun `série en danger - impossible à valider mais un gel en stock, la variante du gel`() {
        val lost = day(sleepMinutes = 300, bedtimeMinutes = 800, screenMinutes = 40)
        val covered = input(instant(WEDNESDAY, "21:15"), today = lost, streak = STREAK_OF_12.copy(freezesInStock = 1))
        assertEquals(STREAK_SAVER, NotificationPlanner.plan(covered).notification?.kind)
        val variants = NotificationComposer(covered).candidates(STREAK_SAVER)
        assertTrue(variants.isNotEmpty())
        variants.forEach {
            val notification = assertNotNull(NotificationPlanner.compose(STREAK_SAVER, covered, it.id))
            assertTrue("gel protège ta série" in "${notification.title} ${notification.text}", notification.text)
            assertTrue(notification.actions.isEmpty())
        }
        assertNull(saver(lost, NO_STREAK.copy(freezesInStock = 1)), "pas de série à protéger")
    }

    @Test
    fun `série en danger - sans série, le texte parle de la journée et pas d'une série`() {
        val planner = input(instant(WEDNESDAY, "21:15"), today = day(waterMl = 1_500))
        val variants = NotificationComposer(planner).candidates(STREAK_SAVER)
        assertTrue(variants.size >= 4)
        assertTrue(variants.none { "série" in it.title + it.body })
    }

    @Test
    fun `série en danger - rien si la journée est validée`() = assertNull(saver(day(waterMl = 2_000, chapters = 1)))

    // endregion
    // region Retrait

    private val opened = instant(WEDNESDAY, "20:00")

    private fun ignored(days: Int) = simulate(WEDNESDAY.plusDays(1), days) { now, log ->
        input(now, streak = STREAK_OF_12, player = PlayerState(lastOpenedAt = opened), log = log)
    }

    @Test
    fun `retrait - à partir du troisième jour, une seule notification par jour`() {
        val byDay = ignored(days = 6).sent.groupBy({ it.sentAt.local().toLocalDate() }, { it.kind })
        for (day in 1L..2) assertTrue(byDay.getValue(WEDNESDAY.plusDays(day)).size > 1)
        for (day in 3L..6) assertEquals(listOf(STREAK_SAVER), byDay[WEDNESDAY.plusDays(day)])
    }

    @Test
    fun `retrait - adieu une seule fois au septième jour, puis silence jusqu'au lundi 9 h`() {
        val after = ignored(days = 21).sent.map { it.kind to it.sentAt.local() }
            .filter { (_, at) -> at.toLocalDate() >= WEDNESDAY.plusDays(7) }
        assertEquals(listOf(FAREWELL, FRESH_START, FRESH_START), after.map { it.first })
        assertEquals(WEDNESDAY.plusDays(7), after[0].second.toLocalDate())
        val (_, monday) = after[1]
        assertEquals(LocalDate.of(2027, 1, 4), monday.toLocalDate())
        assertTrue(monday.toLocalTime() in LocalTime.of(8, 50)..LocalTime.of(9, 10))
        assertEquals(LocalDate.of(2027, 1, 11), after[2].second.toLocalDate())
    }

    @Test
    fun `retrait - un second abandon a droit à son propre adieu`() {
        val previous = sent(FAREWELL, instant(WEDNESDAY.minusDays(20), "08:15"))
        val now = instant(WEDNESDAY.plusDays(7), "08:15")
        val planner = input(now, player = PlayerState(lastOpenedAt = opened), log = listOf(previous))
        assertEquals(FAREWELL, NotificationPlanner.plan(planner).notification?.kind)
    }

    @Test
    fun `retrait - ouvrir l'application remet tout à zéro`() {
        val farewell = sent(FAREWELL, instant(WEDNESDAY.plusDays(7), "08:15"))
        val back = WEDNESDAY.plusDays(9)
        val result = simulate(back, log = listOf(farewell)) { now, log ->
            input(now, player = PlayerState(lastOpenedAt = instant(back, "07:00")), log = log)
        }
        assertEquals(listOf(MORNING_BRIEF, ANCHOR_SPORT, STREAK_SAVER, WIND_DOWN), result.kinds)
    }

    @Test
    fun `retrait - ouvrir une notification compte comme une interaction`() {
        val now = instant(WEDNESDAY.plusDays(8), "08:15")
        val player = PlayerState(lastOpenedAt = opened)
        val entry = sent(STREAK_SAVER, instant(WEDNESDAY.plusDays(6), "21:00"))
        assertEquals(FAREWELL, NotificationPlanner.plan(input(now, player = player, log = listOf(entry))).notification?.kind)
        val tapped = entry.copy(openedAt = instant(WEDNESDAY.plusDays(6), "21:05"))
        assertEquals(MORNING_BRIEF, NotificationPlanner.plan(input(now, player = player, log = listOf(tapped))).notification?.kind)
    }

    @Test
    fun `retrait - la prochaine échéance saute jusqu'au lundi`() {
        val farewell = sent(FAREWELL, instant(WEDNESDAY.plusDays(7), "08:15"))
        val now = instant(WEDNESDAY.plusDays(7), "12:00")
        val plan = NotificationPlanner.plan(input(now, player = PlayerState(lastOpenedAt = opened), log = listOf(farewell)))
        assertNull(plan.notification)
        assertEquals(LocalDate.of(2027, 1, 4), plan.nextCheckAt?.local()?.toLocalDate())
    }

    // endregion
    // region Pause, accueil et échéances

    @Test
    fun `pause - silence complet, reprise le lendemain sans passer par le retrait`() {
        val settings = READY.copy(pause = PausePeriod(WEDNESDAY, WEDNESDAY.plusDays(9)))
        val player = PlayerState(lastOpenedAt = instant(WEDNESDAY, "08:00"))
        val result = simulate(WEDNESDAY, days = 11) { now, log -> input(now, settings, player = player, log = log) }
        assertEquals(setOf(WEDNESDAY.plusDays(10)), result.sent.map { it.sentAt.local().toLocalDate() }.toSet())
        assertEquals(MORNING_BRIEF, result.kinds.first())

        val endless = input(instant(WEDNESDAY, "12:00"), READY.copy(pause = PausePeriod(WEDNESDAY)))
        assertEquals(NotificationPlan(null, null), NotificationPlanner.plan(endless))
    }

    @Test
    fun `rien avant la fin de l'accueil`() =
        assertEquals(NotificationPlan(null, null), NotificationPlanner.plan(input(instant(WEDNESDAY, "21:15"), Settings())))

    @Test
    fun `échéance - se réveiller aux seules heures demandées envoie les mêmes notifications qu'à chaque minute`() {
        for (intensity in NotificationIntensity.entries) {
            val state = { now: Instant, log: List<NotificationLogEntry> ->
                input(now, intensity.applied(), streak = STREAK_OF_12, log = log)
            }
            val everyMinute = simulate(WEDNESDAY, days = 7, inputAt = state)
            val alarms = simulateAlarms(WEDNESDAY, days = 7, inputAt = state)
            assertEquals(everyMinute.sent, alarms.sent)
        }
    }

    @Test
    fun `échéance - après la dernière notification du soir, le brief du lendemain`() {
        val log = listOf(sent(WIND_DOWN, instant(WEDNESDAY, "22:15")), sent(STREAK_SAVER, instant(WEDNESDAY, "21:00")))
        val plan = NotificationPlanner.plan(input(instant(WEDNESDAY, "22:16"), log = log))
        assertEquals(instant(WEDNESDAY.plusDays(1), "08:15"), plan.nextCheckAt)
    }

    @Test
    fun `mêmes entrées, même plan`() {
        val planner = input(instant(WEDNESDAY, "21:15"), streak = STREAK_OF_12)
        assertEquals(NotificationPlanner.plan(planner), NotificationPlanner.plan(planner))
    }

    @Test
    fun `journée type - suit l'intensité et les types désactivés`() {
        fun typical(settings: Settings) =
            NotificationPlanner.typicalDay(input(instant(WEDNESDAY, "12:00"), settings)).map { it.kind }
        assertEquals(listOf(STREAK_SAVER, WIND_DOWN), typical(GENTLE.applied()))
        assertEquals(listOf(MORNING_BRIEF, ANCHOR_SPORT, STREAK_SAVER, WIND_DOWN), typical(STANDARD.applied()))
        val noReading = READY.copy(notifications = READY.notifications.copy(disabledKinds = setOf(ANCHOR_READING), intensity = INTENSE))
        assertFalse(ANCHOR_READING in typical(noReading))
    }

    // endregion
}
