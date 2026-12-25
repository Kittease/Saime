package fr.saime.domain.engine.day

import fr.saime.domain.model.Entry
import fr.saime.domain.model.EntryKeys
import fr.saime.domain.model.EntryMeta
import fr.saime.domain.model.EntrySource
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalProgress
import fr.saime.domain.model.GoalStatus
import fr.saime.domain.model.ProgressDetail
import fr.saime.domain.model.Settings
import fr.saime.domain.model.SportStepType
import fr.saime.domain.model.TrackedApp
import fr.saime.domain.time.FixedClock
import fr.saime.domain.time.bedtimeToMinutes
import java.time.Instant
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DayEvaluatorTest {
    private val clock = FixedClock("2026-12-25T21:00")
    private val instagram = TrackedApp("com.instagram.android", "Instagram", limitMinutes = 15)
    private val youtube = TrackedApp("com.google.android.youtube", "YouTube", limitMinutes = 60)
    private val twoApps = Settings(trackedApps = listOf(instagram, youtube))

    // region Pas

    @Test
    fun `pas - en attente à 9 999, atteint à 10 000`() {
        assertEquals(GoalStatus.PENDING, goal(GoalId.STEPS, steps(9_999)).status)
        assertEquals(GoalStatus.MET, goal(GoalId.STEPS, steps(10_000)).status)
    }

    @Test
    fun `pas - à moitié fait à partir de 5 000`() {
        assertFalse(goal(GoalId.STEPS, steps(4_999)).halfDone)
        assertTrue(goal(GoalId.STEPS, steps(5_000)).halfDone)
    }

    @Test
    fun `pas - la valeur, la cible et la part accomplie sont celles du total du jour`() {
        val progress = goal(GoalId.STEPS, steps(2_500))
        assertEquals(2_500.0, progress.value)
        assertEquals(10_000.0, progress.target)
        assertEquals(0.25f, progress.ratio)
    }

    @Test
    fun `pas - la part accomplie est bornée à 1`() =
        assertEquals(1f, goal(GoalId.STEPS, steps(25_000)).ratio)

    @Test
    fun `pas - sans donnée Health Connect, l'objectif reste inconnu, sans valeur de repli`() {
        val progress = goal(GoalId.STEPS)
        assertEquals(GoalStatus.UNKNOWN, progress.status)
        assertEquals(0f, progress.ratio)
        assertFalse(progress.halfDone)
    }

    @Test
    fun `pas - la cible est réglable`() {
        val settings = Settings().let { it.copy(targets = it.targets.copy(steps = 8_000)) }
        assertEquals(GoalStatus.MET, goal(GoalId.STEPS, steps(8_000), settings = settings).status)
    }

    // endregion
    // region Temps d'écran

    @Test
    fun `temps d'écran - en bonne voie tant que toutes les applications sont sous leur limite`() {
        val progress = goal(GoalId.SCREEN_TIME, screen(instagram, 14), screen(youtube, 20), settings = twoApps)
        assertEquals(GoalStatus.ON_TRACK, progress.status)
    }

    @Test
    fun `temps d'écran - raté tout de suite dès qu'une seule application dépasse sa limite`() {
        val progress = goal(GoalId.SCREEN_TIME, screen(instagram, 16), screen(youtube, 0), settings = twoApps)
        assertEquals(GoalStatus.MISSED, progress.status)
        assertEquals(1f, progress.ratio)
    }

    @Test
    fun `temps d'écran - la limite exacte n'est pas un dépassement`() {
        assertEquals(GoalStatus.ON_TRACK, goal(GoalId.SCREEN_TIME, screen(instagram, 15)).status)
        assertEquals(GoalStatus.MISSED, goal(GoalId.SCREEN_TIME, screen(instagram, 15.1)).status)
    }

    @Test
    fun `temps d'écran - la valeur affichée est celle de l'application la plus proche de sa limite`() {
        val progress = goal(GoalId.SCREEN_TIME, screen(instagram, 9), screen(youtube, 30), settings = twoApps)
        assertEquals(instagram.packageName, progress.detail[ProgressDetail.WORST_PACKAGE])
        assertEquals(9.0, progress.value)
        assertEquals(15.0, progress.target)
        assertEquals(0.6f, progress.ratio)
    }

    @Test
    fun `temps d'écran - sans application suivie, l'objectif est inactif`() {
        val day = evaluate(settings = Settings(trackedApps = emptyList()))
        assertNull(day.find(GoalId.SCREEN_TIME))
        assertEquals(6, day.activeCount)
    }

    @Test
    fun `temps d'écran - une application non mesurée laisse l'objectif inconnu`() {
        assertEquals(GoalStatus.UNKNOWN, goal(GoalId.SCREEN_TIME).status)
        val partial = goal(GoalId.SCREEN_TIME, screen(youtube, 10), settings = twoApps)
        assertEquals(GoalStatus.UNKNOWN, partial.status)
        assertFalse(partial.halfDone)
    }

    @Test
    fun `temps d'écran - un dépassement est raté même si une autre application n'est pas mesurée`() =
        assertEquals(
            GoalStatus.MISSED,
            goal(GoalId.SCREEN_TIME, screen(youtube, 61), settings = twoApps).status,
        )

    @Test
    fun `temps d'écran - à moitié fait sous le double de la limite`() {
        assertTrue(goal(GoalId.SCREEN_TIME, screen(instagram, 29)).halfDone)
        assertFalse(goal(GoalId.SCREEN_TIME, screen(instagram, 30)).halfDone)
    }

    @Test
    fun `temps d'écran - une limite à zéro interdit l'application`() {
        val settings = Settings(trackedApps = listOf(instagram.copy(limitMinutes = 0)))
        assertEquals(GoalStatus.ON_TRACK, goal(GoalId.SCREEN_TIME, screen(instagram, 0), settings = settings).status)
        val opened = goal(GoalId.SCREEN_TIME, screen(instagram, 1), settings = settings)
        assertEquals(GoalStatus.MISSED, opened.status)
        assertFalse(opened.halfDone)
    }

    @Test
    fun `temps d'écran - une application qui n'est plus suivie ne compte plus`() =
        assertEquals(
            GoalStatus.ON_TRACK,
            goal(GoalId.SCREEN_TIME, screen(instagram, 5), screen(youtube, 300)).status,
        )

    @Test
    fun `temps d'écran - une valeur de debug remplace la mesure de la même application`() {
        val forced = screen(instagram, 20).copy(source = EntrySource.DEBUG)
        val progress = goal(GoalId.SCREEN_TIME, forced, screen(instagram, 3))
        assertEquals(GoalStatus.MISSED, progress.status)
        assertEquals(20.0, progress.value)
    }

    // endregion
    // region Lecture et hydratation

    @Test
    fun `lecture - les chapitres du jour s'additionnent`() {
        val settings = Settings().let { it.copy(targets = it.targets.copy(readingChapters = 3)) }
        val two = goal(GoalId.READING, chapter(), chapter(), settings = settings)
        assertEquals(GoalStatus.PENDING, two.status)
        assertEquals(2.0, two.value)
        assertEquals(
            GoalStatus.MET,
            goal(GoalId.READING, chapter(), chapter(), chapter(), settings = settings).status,
        )
    }

    @Test
    fun `lecture - en attente sans chapitre, atteint dès le premier`() {
        assertEquals(GoalStatus.PENDING, goal(GoalId.READING).status)
        assertEquals(GoalStatus.MET, goal(GoalId.READING, chapter()).status)
    }

    @Test
    fun `hydratation - les verres du jour s'additionnent, 1 750 mL en attente, 2 000 mL atteint`() {
        val seven = goal(GoalId.WATER, *glasses(7))
        assertEquals(1_750.0, seven.value)
        assertEquals(GoalStatus.PENDING, seven.status)
        val eight = goal(GoalId.WATER, *glasses(8))
        assertEquals(2_000.0, eight.value)
        assertEquals(GoalStatus.MET, eight.status)
    }

    @Test
    fun `hydratation - annuler le dernier verre remet l'objectif en attente`() {
        val glasses = glasses(8).toList()
        assertEquals(GoalStatus.MET, goal(GoalId.WATER, *glasses.toTypedArray()).status)
        assertEquals(GoalStatus.PENDING, goal(GoalId.WATER, *glasses.dropLast(1).toTypedArray()).status)
    }

    @Test
    fun `hydratation - à moitié fait à partir d'un litre`() {
        assertFalse(goal(GoalId.WATER, *glasses(3)).halfDone)
        assertTrue(goal(GoalId.WATER, *glasses(4)).halfDone)
    }

    // endregion
    // region Sport

    @Test
    fun `sport - une étape de repos est atteinte d'office`() {
        val progress = goal(GoalId.SPORT, dueStep = SportStepType.REST)
        assertEquals(GoalStatus.MET, progress.status)
        assertEquals(1f, progress.ratio)
    }

    @Test
    fun `sport - une séance un jour de repos est un bonus sans effet sur l'objectif`() {
        val progress = goal(GoalId.SPORT, session(SportStepType.CARDIO), dueStep = SportStepType.REST)
        assertEquals(GoalStatus.MET, progress.status)
        assertEquals(1.0, progress.value)
        assertEquals(1f, progress.ratio)
    }

    @Test
    fun `sport - une étape de séance est en attente, puis atteinte dès une séance de n'importe quel type`() {
        for (due in listOf(SportStepType.CARDIO, SportStepType.STRENGTH)) {
            assertEquals(GoalStatus.PENDING, goal(GoalId.SPORT, dueStep = due).status, "$due")
            for (done in listOf(SportStepType.CARDIO, SportStepType.STRENGTH)) {
                assertEquals(GoalStatus.MET, goal(GoalId.SPORT, session(done), dueStep = due).status, "$due, $done")
            }
        }
    }

    @Test
    fun `sport - une séance de durée inconnue compte`() =
        assertEquals(GoalStatus.MET, goal(GoalId.SPORT, session(SportStepType.CARDIO, minutes = 0)).status)

    @Test
    fun `sport - le détail nomme l'étape due`() = SportStepType.entries.forEach { due ->
        assertEquals(due.name, goal(GoalId.SPORT, dueStep = due).detail[ProgressDetail.DUE_STEP])
    }

    // endregion
    // region Sommeil et coucher

    @Test
    fun `sommeil - sans donnée, l'objectif est inconnu`() =
        assertEquals(GoalStatus.UNKNOWN, goal(GoalId.SLEEP_DURATION).status)

    @Test
    fun `sommeil - raté dès le matin à 449 min, atteint à 450 min`() {
        val short = goal(GoalId.SLEEP_DURATION, sleep(449))
        assertEquals(GoalStatus.MISSED, short.status)
        assertTrue(short.halfDone)
        assertTrue(short.nightTooShort)
        assertEquals(GoalStatus.MISSED, goal(GoalId.SLEEP_DURATION, sleep(449), closed = true).status)
        assertEquals(GoalStatus.MET, goal(GoalId.SLEEP_DURATION, sleep(450)).status)
    }

    @Test
    fun `sommeil - 6 h pour une cible de 7 h 30 sont ratées tout de suite, d'où que vienne la mesure`() {
        for (source in listOf(EntrySource.HEALTH_CONNECT, EntrySource.MANUAL, EntrySource.DEBUG)) {
            val progress = goal(GoalId.SLEEP_DURATION, sleep(360, source))
            assertEquals(GoalStatus.MISSED, progress.status, "$source")
            assertEquals(0.8f, progress.ratio, "$source")
        }
    }

    @Test
    fun `sommeil - une nuit jamais reçue est ratée à la clôture, sans être trop courte`() {
        assertFalse(goal(GoalId.SLEEP_DURATION).nightTooShort)
        assertFalse(goal(GoalId.SLEEP_DURATION, closed = true).nightTooShort)
        assertFalse(goal(GoalId.SLEEP_DURATION, sleep(450)).nightTooShort)
        assertFalse(goal(GoalId.BEDTIME, bedtime("23:16")).nightTooShort)
    }

    @Test
    fun `sommeil - une saisie manuelle l'emporte sur la montre, même plus ancienne`() {
        val manual = sleep(460, EntrySource.MANUAL, at = clock.now().minusSeconds(3_600))
        for (entries in listOf(listOf(manual, sleep(300)), listOf(sleep(300), manual))) {
            val progress = goal(GoalId.SLEEP_DURATION, *entries.toTypedArray())
            assertEquals(460.0, progress.value)
            assertEquals(GoalStatus.MET, progress.status)
        }
    }

    @Test
    fun `coucher - une saisie manuelle l'emporte sur la montre`() {
        val manual = bedtime("23:40").copy(source = EntrySource.MANUAL)
        assertEquals(GoalStatus.MISSED, goal(GoalId.BEDTIME, manual, bedtime("22:00")).status)
    }

    @Test
    fun `priorité des sources - debug, puis manuel, puis automatique`() {
        val auto = steps(1_000)
        val manual = steps(2_000).copy(source = EntrySource.MANUAL)
        val debug = steps(3_000).copy(source = EntrySource.DEBUG)
        assertEquals(1_000.0, goal(GoalId.STEPS, auto).value)
        assertEquals(2_000.0, goal(GoalId.STEPS, manual, auto).value)
        assertEquals(3_000.0, goal(GoalId.STEPS, debug, manual, auto).value)
    }

    @Test
    fun `coucher - réussi jusqu'à l'heure cible plus la tolérance`() {
        val expected = mapOf(
            "21:45" to GoalStatus.MET,
            "23:00" to GoalStatus.MET,
            "23:15" to GoalStatus.MET,
            "23:16" to GoalStatus.MISSED,
            "00:30" to GoalStatus.MISSED,
        )
        expected.forEach { (time, status) -> assertEquals(status, goal(GoalId.BEDTIME, bedtime(time)).status, time) }
    }

    @Test
    fun `coucher - une cible après minuit se compare dans le bon ordre`() {
        val settings = Settings().let { it.copy(targets = it.targets.copy(bedtime = LocalTime.of(0, 15))) }
        assertEquals(GoalStatus.MET, goal(GoalId.BEDTIME, bedtime("23:50"), settings = settings).status)
        assertEquals(GoalStatus.MET, goal(GoalId.BEDTIME, bedtime("00:30"), settings = settings).status)
        assertEquals(GoalStatus.MISSED, goal(GoalId.BEDTIME, bedtime("00:31"), settings = settings).status)
    }

    @Test
    fun `coucher - la part de marge consommée est celle de la tolérance`() {
        assertEquals(0f, goal(GoalId.BEDTIME, bedtime("22:30")).ratio)
        assertEquals(0.4f, goal(GoalId.BEDTIME, bedtime("23:06")).ratio)
        assertEquals(1f, goal(GoalId.BEDTIME, bedtime("23:15")).ratio)
        assertEquals(1f, goal(GoalId.BEDTIME, bedtime("02:00")).ratio)
    }

    @Test
    fun `coucher - sans tolérance, l'heure cible est la limite`() {
        val strict = Settings(bedtimeToleranceMinutes = 0)
        val onTime = goal(GoalId.BEDTIME, bedtime("23:00"), settings = strict)
        assertEquals(GoalStatus.MET, onTime.status)
        assertEquals(0f, onTime.ratio)
        val late = goal(GoalId.BEDTIME, bedtime("23:01"), settings = strict)
        assertEquals(GoalStatus.MISSED, late.status)
        assertEquals(1f, late.ratio)
    }

    @Test
    fun `coucher - un coucher raté n'est jamais à moitié fait`() {
        assertFalse(goal(GoalId.BEDTIME, bedtime("23:16")).halfDone)
        assertTrue(goal(GoalId.BEDTIME, bedtime("22:00")).halfDone)
    }

    @Test
    fun `coucher - pendant la journée il est à venir, jamais raté d'avance`() {
        val tonight = goal(GoalId.BEDTIME)
        assertEquals(GoalStatus.PENDING, tonight.status)
        assertFalse(tonight.measured)
        assertEquals(660.0, tonight.target)
    }

    @Test
    fun `coucher - une tolérance qui passe minuit`() {
        val settings = Settings().let { it.copy(targets = it.targets.copy(bedtime = LocalTime.of(23, 50))) }
        assertEquals(GoalStatus.MET, goal(GoalId.BEDTIME, bedtime("00:05"), settings = settings).status)
        assertEquals(GoalStatus.MISSED, goal(GoalId.BEDTIME, bedtime("00:06"), settings = settings).status)
    }

    @Test
    fun `coucher - celui de la journée se lit dans la nuit du lendemain, la durée dans celle du matin`() {
        val date = clock.today()
        val lastNight = listOf(sleep(480), bedtime("22:00")).map { it.copy(date = date) }
        val tonight = listOf(sleep(335), bedtime("02:45")).map { it.copy(date = date.plusDays(1)) }

        val counted = (lastNight + tonight).groupBy { it.date }.entriesFor(date)

        assertEquals(listOf(lastNight[0], tonight[1]), counted)
    }

    // endregion
    // region Journée

    @Test
    fun `journée - les objectifs atteints et en bonne voie comptent, pas les autres`() {
        val day = evaluate(steps(10_000), screen(instagram, 5), bedtime("23:30"))
        val statuses = day.goals.associate { it.goal to it.status }
        assertEquals(
            mapOf(
                GoalId.STEPS to GoalStatus.MET,
                GoalId.SCREEN_TIME to GoalStatus.ON_TRACK,
                GoalId.READING to GoalStatus.PENDING,
                GoalId.SPORT to GoalStatus.PENDING,
                GoalId.SLEEP_DURATION to GoalStatus.UNKNOWN,
                GoalId.BEDTIME to GoalStatus.MISSED,
                GoalId.WATER to GoalStatus.PENDING,
            ),
            statuses,
        )
        assertEquals(2, day.metCount)
        assertEquals(7, day.activeCount)
        assertFalse(day.validated)
    }

    @Test
    fun `journée - validée à 5 objectifs sur 7, parfaite à 7`() {
        val four = listOf(steps(10_000), screen(instagram, 5), chapter(), sleep(450))
        val five = four + bedtime("22:50")
        val seven = five + session(SportStepType.CARDIO) + glasses(8)

        assertFalse(evaluate(*four.toTypedArray()).validated)
        with(evaluate(*five.toTypedArray())) {
            assertTrue(validated)
            assertFalse(perfect)
        }
        with(evaluate(*seven.toTypedArray())) {
            assertEquals(7, metCount)
            assertTrue(validated)
            assertTrue(perfect)
        }
    }

    @Test
    fun `journée - un objectif désactivé n'apparaît pas et ne compte pas`() {
        val day = evaluate(chapter(), settings = Settings(enabledGoals = GoalId.entries.toSet() - GoalId.READING))
        assertNull(day.find(GoalId.READING))
        assertEquals(6, day.activeCount)
        assertEquals(0, day.metCount)
    }

    @Test
    fun `journée - le seuil est plafonné au nombre d'objectifs actifs`() {
        val settings = Settings(enabledGoals = setOf(GoalId.WATER, GoalId.READING, GoalId.STEPS))
        assertEquals(3, evaluate(settings = settings).threshold)
        assertEquals(5, evaluate().threshold)
        val done = evaluate(chapter(), steps(10_000), *glasses(8), settings = settings)
        assertTrue(done.validated)
        assertTrue(done.perfect)
    }

    @Test
    fun `journée - le temps d'écran sans application suivie ne compte pas dans le plafond du seuil`() {
        val settings = Settings(
            enabledGoals = setOf(GoalId.SCREEN_TIME, GoalId.READING),
            trackedApps = emptyList(),
        )
        assertEquals(1, evaluate(settings = settings).threshold)
    }

    @Test
    fun `journée - sans objectif actif, ni validée ni parfaite`() {
        val day = evaluate(settings = Settings(enabledGoals = emptySet()))
        assertEquals(0, day.activeCount)
        assertFalse(day.validated)
        assertFalse(day.perfect)
    }

    @Test
    fun `journée - les objectifs gardent un ordre stable`() {
        val settings = Settings(enabledGoals = GoalId.entries.reversed().toSet())
        assertEquals(GoalId.entries, evaluate(settings = settings).goals.map { it.goal })
    }

    // endregion
    // region Clôture

    @Test
    fun `clôture - ce qui était en attente est raté`() {
        for (goal in listOf(GoalId.READING, GoalId.SPORT, GoalId.WATER)) {
            assertEquals(GoalStatus.PENDING, goal(goal).status, "$goal")
            assertEquals(GoalStatus.MISSED, goal(goal, closed = true).status, "$goal")
        }
        assertEquals(GoalStatus.MISSED, goal(GoalId.STEPS, steps(9_999), closed = true).status)
    }

    @Test
    fun `clôture - une donnée jamais reçue est ratée`() {
        for (goal in listOf(GoalId.STEPS, GoalId.SCREEN_TIME, GoalId.SLEEP_DURATION)) {
            assertEquals(GoalStatus.UNKNOWN, goal(goal).status, "$goal")
            assertEquals(GoalStatus.MISSED, goal(goal, closed = true).status, "$goal")
        }
    }

    @Test
    fun `clôture - seul le coucher peut encore attendre sa nuit`() {
        val awaited = DayEvaluator.evaluate(Settings(), emptyList(), SportStepType.CARDIO, closed = true, bedtimeAwaited = true)
        assertEquals(listOf(GoalId.BEDTIME), awaited.goals.filter { it.status == GoalStatus.UNKNOWN }.map { it.goal })
        assertEquals(GoalStatus.MISSED, goal(GoalId.BEDTIME, closed = true).status)
    }

    @Test
    fun `clôture - le temps d'écran en bonne voie devient atteint`() =
        assertEquals(GoalStatus.MET, goal(GoalId.SCREEN_TIME, screen(instagram, 5), closed = true).status)

    @Test
    fun `clôture - un objectif atteint ou déjà raté ne change pas`() {
        assertEquals(GoalStatus.MET, goal(GoalId.READING, chapter(), closed = true).status)
        assertEquals(GoalStatus.MISSED, goal(GoalId.SCREEN_TIME, screen(instagram, 16), closed = true).status)
        assertEquals(GoalStatus.MISSED, goal(GoalId.BEDTIME, bedtime("23:16"), closed = true).status)
    }

    @Test
    fun `clôture - un objectif raté à moitié fait le reste`() {
        val progress = goal(GoalId.STEPS, steps(6_000), closed = true)
        assertEquals(GoalStatus.MISSED, progress.status)
        assertTrue(progress.halfDone)
    }

    // endregion

    private fun evaluate(
        vararg entries: Entry,
        settings: Settings = Settings(),
        dueStep: SportStepType = SportStepType.CARDIO,
        closed: Boolean = false,
    ): DayEvaluation = DayEvaluator.evaluate(settings, entries.toList(), dueStep, closed)

    private fun goal(
        goal: GoalId,
        vararg entries: Entry,
        settings: Settings = Settings(),
        dueStep: SportStepType = SportStepType.CARDIO,
        closed: Boolean = false,
    ): GoalProgress = checkNotNull(evaluate(*entries, settings = settings, dueStep = dueStep, closed = closed).find(goal))

    private fun DayEvaluation.find(goal: GoalId): GoalProgress? = goals.find { it.goal == goal }

    private fun entry(
        goal: GoalId,
        value: Number,
        source: EntrySource,
        key: String? = null,
        meta: Map<String, String> = emptyMap(),
        at: Instant = clock.now(),
    ) = Entry(
        goal = goal,
        date = clock.today(),
        at = at,
        value = value.toDouble(),
        source = source,
        key = key,
        meta = meta,
    )

    private fun steps(count: Int) = entry(GoalId.STEPS, count, EntrySource.HEALTH_CONNECT, EntryKeys.DAY)

    private fun screen(app: TrackedApp, minutes: Number) =
        entry(GoalId.SCREEN_TIME, minutes, EntrySource.USAGE_STATS, app.packageName)

    private fun chapter() = entry(GoalId.READING, 1, EntrySource.MANUAL)

    private fun glasses(count: Int) = Array(count) { entry(GoalId.WATER, 250, EntrySource.MANUAL) }

    private fun session(type: SportStepType, minutes: Int = 30) =
        entry(GoalId.SPORT, minutes, EntrySource.MANUAL, meta = mapOf(EntryMeta.TYPE to type.name))

    private fun sleep(
        minutes: Int,
        source: EntrySource = EntrySource.HEALTH_CONNECT,
        at: Instant = clock.now(),
    ) = entry(GoalId.SLEEP_DURATION, minutes, source, EntryKeys.NIGHT, at = at)

    private fun bedtime(time: String) = entry(
        GoalId.BEDTIME,
        bedtimeToMinutes(LocalTime.parse(time)),
        EntrySource.HEALTH_CONNECT,
        EntryKeys.NIGHT,
    )
}
