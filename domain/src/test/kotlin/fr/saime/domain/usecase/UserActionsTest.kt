package fr.saime.domain.usecase

import fr.saime.domain.engine.mascot.MascotSituation
import fr.saime.domain.engine.sport.CycleEdit
import fr.saime.domain.engine.xp.ChestEngine
import fr.saime.domain.model.Celebration
import fr.saime.domain.model.Chest
import fr.saime.domain.model.ChestReward
import fr.saime.domain.model.DaySummary
import fr.saime.domain.model.Entry
import fr.saime.domain.model.EntryKeys
import fr.saime.domain.model.EntryMeta
import fr.saime.domain.model.EntrySource
import fr.saime.domain.model.FreezeEvent
import fr.saime.domain.model.FreezeEventKind
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalProgress
import fr.saime.domain.model.GoalStatus
import fr.saime.domain.model.MascotMood
import fr.saime.domain.model.ProgressDetail
import fr.saime.domain.model.Settings
import fr.saime.domain.model.SportCycle
import fr.saime.domain.model.SportStepType
import fr.saime.domain.model.Suggestion
import fr.saime.domain.model.SuggestionStatus
import fr.saime.domain.model.XpBonus
import fr.saime.domain.model.XpBonusReason
import fr.saime.domain.repo.InMemoryDayRepository
import fr.saime.domain.repo.InMemoryEntryRepository
import fr.saime.domain.repo.InMemoryPlayerRepository
import fr.saime.domain.repo.InMemorySettingsRepository
import fr.saime.domain.repo.InMemorySuggestionRepository
import fr.saime.domain.repo.PlayerRepository
import fr.saime.domain.source.DayListener
import fr.saime.domain.time.FixedClock
import java.time.LocalDate
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield

class UserActionsTest {
    private val today = LocalDate.of(2026, 12, 25)
    private val yesterday = today.minusDays(1)
    private val dayBefore = today.minusDays(2)

    private val clock = FixedClock(today.atTime(12, 0))
    private val settings = InMemorySettingsRepository(Settings(startDate = today.minusDays(10)))
    private val entries = InMemoryEntryRepository()
    private val days = InMemoryDayRepository()
    private val player = InMemoryPlayerRepository()
    private val suggestions = InMemorySuggestionRepository()
    private val listeners = mutableSetOf<DayListener>()
    private val refreshDay = RefreshDay(clock, settings, entries, days, player, emptySet(), listeners)
    private val gesture = UserGesture(clock, player, refreshDay)

    private val water = WaterActions(clock, settings, entries, gesture)
    private val reading = ReadingActions(clock, settings, entries, gesture)
    private val sport = SportActions(clock, settings, entries, days, player, suggestions, refreshDay, gesture)
    private val night = NightActions(clock, entries, gesture)
    private val rewards = RewardActions(clock, player, refreshDay, gesture)

    private val ActionResult.applied get() = assertIs<ActionResult.Applied>(this).refresh
    private fun DaySummary.goal(goal: GoalId): GoalProgress = goals.single { it.goal == goal }
    private fun ActionResult.goal(goal: GoalId) = applied.today.goal(goal)

    private suspend fun allEntries() = entries.getRange(dayBefore.minusDays(30)..today)

    // --- Eau

    @Test
    fun `huit verres atteignent l'hydratation, annuler le dernier la remet en attente`() = runTest {
        repeat(7) { assertEquals(GoalStatus.PENDING, water.addGlass().goal(GoalId.WATER).status) }
        assertEquals(GoalStatus.MET, water.addGlass().goal(GoalId.WATER).status)

        val undone = water.undoLastGlass().goal(GoalId.WATER)

        assertEquals(GoalStatus.PENDING, undone.status)
        assertEquals(1_750.0, undone.value)
    }

    @Test
    fun `annuler sans verre ne change rien`() = runTest {
        water.addGlass(yesterday)
        refreshDay()

        assertIs<ActionResult.Unchanged>(water.undoLastGlass())

        assertEquals(1, allEntries().size)
    }

    @Test
    fun `le verre a la taille réglée`() = runTest {
        settings.update { it.copy(glassSizeMl = 330) }

        assertEquals(330.0, water.addGlass().goal(GoalId.WATER).value)
    }

    // --- Jours modifiables

    @Test
    fun `une saisie d'avant-hier est refusée et rien ne change`() = runTest {
        val old = entries.put(
            Entry(
                goal = GoalId.SPORT, date = dayBefore, at = clock.now(), value = 30.0,
                source = EntrySource.MANUAL, meta = mapOf(EntryMeta.TYPE to SportStepType.CARDIO.name),
            ),
        )
        suggestions.addIfNew(suggestion(date = dayBefore))
        val before = allEntries()

        val attempts = listOf(
            water.addGlass(dayBefore),
            water.undoLastGlass(dayBefore),
            reading.addChapter(dayBefore),
            reading.removeLastChapter(dayBefore),
            sport.addSession(SportStepType.CARDIO, date = dayBefore),
            sport.removeSession(old),
            sport.acceptSuggestion("hc-1"),
            sport.completeDueSession(dayBefore),
            night.saveNight(sleepMinutes = 480, date = dayBefore),
            night.clearCorrection(dayBefore),
        )

        assertEquals(attempts.map { ActionResult.Refused(Refusal.DAY_LOCKED) }, attempts)
        assertEquals(before, allEntries())
        assertEquals(SuggestionStatus.PENDING, suggestions.get("hc-1")?.status)
    }

    @Test
    fun `une saisie pour demain est refusée`() = runTest {
        assertEquals(ActionResult.Refused(Refusal.DAY_IN_FUTURE), water.addGlass(today.plusDays(1)))
        assertEquals(emptyList(), entries.getDay(today.plusDays(1)))
    }

    @Test
    fun `une saisie pour hier corrige la veille déjà clôturée`() = runTest {
        refreshDay()

        repeat(8) { water.addGlass(yesterday) }

        assertEquals(GoalStatus.MET, days.getDay(yesterday)?.goal(GoalId.WATER)?.status)
        assertEquals(0.0, days.getDay(today)?.goal(GoalId.WATER)?.value)
    }

    // --- Lecture

    @Test
    fun `un chapitre s'ajoute avec le livre en cours et se retire`() = runTest {
        reading.setCurrentBook("  Dune ")
        assertEquals("Dune", settings.get().currentBook)

        assertEquals(GoalStatus.MET, reading.addChapter().goal(GoalId.READING).status)
        assertEquals(mapOf(EntryMeta.BOOK to "Dune"), entries.getDay(today).single().meta)

        assertEquals(GoalStatus.PENDING, reading.removeLastChapter().goal(GoalId.READING).status)
        assertIs<ActionResult.Unchanged>(reading.removeLastChapter())
    }

    @Test
    fun `sans livre en cours, le chapitre n'en cite aucun`() = runTest {
        reading.setCurrentBook("Dune")
        reading.setCurrentBook(" ")
        reading.addChapter()

        assertEquals(emptyMap(), entries.getDay(today).single().meta)
    }

    // --- Sport

    @Test
    fun `séance faite enregistre l'étape due, une seule fois`() = runTest {
        player.update { it.copy(sportPosition = 1) }
        // La veille manque : sa clôture ne fait pas avancer le cycle, le renfo reste dû.
        val done = sport.completeDueSession()

        assertEquals(GoalStatus.MET, done.goal(GoalId.SPORT).status)
        assertEquals(SportStepType.STRENGTH.name, entries.getDay(today).single().meta[EntryMeta.TYPE])
        assertIs<ActionResult.Unchanged>(sport.completeDueSession())
        assertEquals(1, entries.getDay(today).size)
    }

    @Test
    fun `séance faite après minuit suit l'étape d'aujourd'hui, pas celle d'hier`() = runTest {
        sport.completeDueSession()
        clock.set(today.plusDays(1).atTime(8, 0))

        sport.completeDueSession()

        assertEquals(
            SportStepType.STRENGTH.name,
            entries.getDay(today.plusDays(1)).single().meta[EntryMeta.TYPE],
        )
    }

    @Test
    fun `séance faite pour hier suit l'étape d'hier et fait avancer celle d'aujourd'hui`() = runTest {
        refreshDay()
        assertEquals(0, player.get().sportPosition)

        val done = sport.completeDueSession(yesterday)

        assertEquals(SportStepType.CARDIO.name, entries.getDay(yesterday).single().meta[EntryMeta.TYPE])
        assertEquals(1, done.applied.player.sportPosition)
        assertIs<ActionResult.Unchanged>(sport.completeDueSession(yesterday))
        assertEquals(1, entries.getDay(yesterday).size)
        assertEquals(emptyList(), entries.getDay(today))
    }

    @Test
    fun `séance faite un jour de repos n'enregistre rien`() = runTest {
        refreshDay()
        player.update { it.copy(sportPosition = 2) }

        assertIs<ActionResult.Unchanged>(sport.completeDueSession())
        assertEquals(emptyList(), entries.getDay(today))
    }

    @Test
    fun `une séance d'un autre type n'empêche pas de faire celle qui est due`() = runTest {
        sport.addSession(SportStepType.STRENGTH, durationMinutes = 40)

        assertIs<ActionResult.Applied>(sport.completeDueSession())

        assertEquals(
            listOf(SportStepType.STRENGTH.name, SportStepType.CARDIO.name),
            entries.getDay(today).map { it.meta[EntryMeta.TYPE] },
        )
    }

    @Test
    fun `une séance se supprime, mais pas une autre saisie`() = runTest {
        sport.addSession(SportStepType.CARDIO, durationMinutes = 32)
        water.addGlass()
        val (session, glass) = entries.getDay(today).sortedBy { it.goal }

        assertIs<ActionResult.Unchanged>(sport.removeSession(glass.id))
        assertEquals(GoalStatus.PENDING, sport.removeSession(session.id).goal(GoalId.SPORT).status)
        assertIs<ActionResult.Unchanged>(sport.removeSession(session.id))

        assertEquals(listOf(glass), entries.getDay(today))
    }

    @Test
    fun `un repos ou une durée négative ne s'enregistrent pas`() = runTest {
        assertFailsWith<IllegalArgumentException> { sport.addSession(SportStepType.REST) }
        assertFailsWith<IllegalArgumentException> { sport.addSession(SportStepType.CARDIO, durationMinutes = -1) }
    }

    // --- Suggestions

    private fun suggestion(date: LocalDate = today) = Suggestion(
        id = "hc-1",
        date = date,
        startedAt = date.atTime(7, 30).atZone(FixedClock.PARIS).toInstant(),
        durationMinutes = 32,
        type = SportStepType.STRENGTH,
    )

    // --- Cycle de sport

    private fun ActionResult.dueStep() = goal(GoalId.SPORT).detail[ProgressDetail.DUE_STEP]

    @Test
    fun `le cycle modifié s'applique dès aujourd'hui et garde l'étape due`() = runTest {
        assertEquals("CARDIO", sport.editCycle(CycleEdit.Add(SportStepType.STRENGTH)).dueStep())
        assertEquals("CARDIO", sport.editCycle(CycleEdit.Move(from = 3, to = 0)).dueStep())

        assertEquals(
            listOf(SportStepType.STRENGTH, SportStepType.CARDIO, SportStepType.STRENGTH, SportStepType.REST),
            settings.get().sportCycle.steps,
        )
        assertEquals(1, player.get().sportPosition)
    }

    @Test
    fun `reprendre à une étape la rend due aujourd'hui, et le reste après un rafraîchissement`() = runTest {
        refreshDay()

        assertEquals("STRENGTH", sport.editCycle(CycleEdit.ResumeAt(1)).dueStep())

        refreshDay()
        assertEquals(1, player.get().sportPosition)
        assertEquals("REST", sport.editCycle(CycleEdit.ResumeAt(2)).dueStep())
    }

    @Test
    fun `retirer la dernière étape restante est sans effet`() = runTest {
        sport.editCycle(CycleEdit.Remove(2))
        sport.editCycle(CycleEdit.Remove(1))

        assertIs<ActionResult.Unchanged>(sport.editCycle(CycleEdit.Remove(0)))

        assertEquals(SportCycle(listOf(SportStepType.CARDIO)), settings.get().sportCycle)
    }

    @Test
    fun `changer le cycle après minuit clôture d'abord hier avec l'ancien`() = runTest {
        refreshDay()
        sport.completeDueSession()
        clock.set(today.plusDays(1).atTime(0, 5))

        assertEquals("STRENGTH", sport.editCycle(CycleEdit.Remove(0)).dueStep())

        assertEquals("CARDIO", days.getDay(today)!!.goal(GoalId.SPORT).detail[ProgressDetail.DUE_STEP])
        assertEquals(0, player.get().sportPosition)
    }

    @Test
    fun `retirer l'étape manquée hier puis la faire pour hier ne saute pas la suivante`() = runTest {
        refreshDay()
        // Hier, cardio manqué : il reste dû, jusqu'à ce qu'on le retire du cycle.
        assertEquals("STRENGTH", sport.editCycle(CycleEdit.Remove(0)).dueStep())

        assertEquals("STRENGTH", sport.addSession(SportStepType.CARDIO, date = yesterday).dueStep())
        assertEquals("STRENGTH", refreshDay().today.goal(GoalId.SPORT).detail[ProgressDetail.DUE_STEP])

        val session = entries.getDay(yesterday).single { it.goal == GoalId.SPORT }
        assertEquals("STRENGTH", sport.removeSession(session.id).dueStep())
    }

    @Test
    fun `une séance notée pour hier avance dans le cycle modifié depuis`() = runTest {
        refreshDay()
        // Cardio, renfo, repos devient repos, cardio, renfo, cardio : le cardio dû est le premier.
        sport.editCycle(CycleEdit.Move(from = 2, to = 0))
        assertEquals("CARDIO", sport.editCycle(CycleEdit.Add(SportStepType.CARDIO)).dueStep())

        assertEquals("STRENGTH", sport.addSession(SportStepType.CARDIO, date = yesterday).dueStep())
        assertEquals(2, player.get().sportPosition)

        val session = entries.getDay(yesterday).single { it.goal == GoalId.SPORT }
        assertEquals("CARDIO", sport.removeSession(session.id).dueStep())
        assertEquals(1, player.get().sportPosition)
    }

    @Test
    fun `l'étape où l'on reprend l'emporte sur une séance notée pour hier, qui termine quand même son cycle`() = runTest {
        player.update { it.copy(sportPosition = 1) }
        settings.update { it.copy(sportCycle = SportCycle(listOf(SportStepType.CARDIO, SportStepType.STRENGTH))) }
        refreshDay()
        sport.editCycle(CycleEdit.Add(SportStepType.REST))
        assertEquals("REST", sport.editCycle(CycleEdit.ResumeAt(2)).dueStep())

        assertEquals("REST", sport.addSession(SportStepType.STRENGTH, date = yesterday).dueStep())
        assertEquals(1, player.get().sportCyclesCompleted)
    }

    @Test
    fun `le cycle modifié pendant un rafraîchissement garde son étape`() = runTest {
        refreshDay()
        // L'écriture des célébrations suit la lecture de l'état : le cycle change entre les deux.
        val racing = object : PlayerRepository by player {
            override suspend fun enqueueCelebrations(celebrations: List<Celebration>): List<Celebration> {
                sport.editCycle(CycleEdit.Remove(0))
                return player.enqueueCelebrations(celebrations)
            }
        }
        val type = mapOf(EntryMeta.TYPE to SportStepType.CARDIO.name)
        entries.put(Entry(0, GoalId.SPORT, yesterday, clock.now(), 0.0, EntrySource.MANUAL, meta = type))

        RefreshDay(clock, settings, entries, days, racing, emptySet(), emptySet())()

        assertEquals("STRENGTH", refreshDay().today.goal(GoalId.SPORT).detail[ProgressDetail.DUE_STEP])
    }

    @Test
    fun `des changements simultanés ne s'écrasent pas`() = runTest {
        withContext(Dispatchers.Default) {
            List(10) { async { sport.editCycle(CycleEdit.Add(SportStepType.CARDIO)) } }.awaitAll()
        }

        assertEquals(13, settings.get().sportCycle.steps.size)
    }

    @Test
    fun `accepter une suggestion crée une séance du type proposé, une seule fois`() = runTest {
        suggestions.addIfNew(suggestion())

        assertEquals(GoalStatus.MET, sport.acceptSuggestion("hc-1").goal(GoalId.SPORT).status)
        assertIs<ActionResult.Unchanged>(sport.acceptSuggestion("hc-1"))
        assertIs<ActionResult.Unchanged>(sport.dismissSuggestion("hc-1"))

        val session = entries.getDay(today).single()
        assertEquals("hc-1", session.key)
        assertEquals(32.0, session.value)
        assertEquals(suggestion().startedAt, session.at)
        assertEquals(mapOf(EntryMeta.TYPE to SportStepType.STRENGTH.name), session.meta)
        assertEquals(emptyList(), suggestions.observePending(yesterday).first())
    }

    @Test
    fun `la séance de la montre remplace celle du même type notée à la main`() = runTest {
        suggestions.addIfNew(suggestion())
        sport.addSession(SportStepType.CARDIO, durationMinutes = 20)
        sport.addSession(SportStepType.STRENGTH, durationMinutes = 45)

        assertEquals(2.0, sport.acceptSuggestion("hc-1").goal(GoalId.SPORT).value)

        val sessions = entries.getDay(today).associateBy { it.meta[EntryMeta.TYPE] }
        val strength = sessions.getValue(SportStepType.STRENGTH.name)
        assertEquals("hc-1", strength.key)
        assertEquals(32.0, strength.value)
        assertEquals(suggestion().startedAt, strength.at)
        assertEquals(20.0, sessions.getValue(SportStepType.CARDIO.name).value)
    }

    @Test
    fun `une séance de la montre ne remplace que la saisie la plus proche, jamais une autre séance de la montre`() =
        runTest {
            suggestions.addIfNew(suggestion())
            suggestions.addIfNew(suggestion().copy(id = "hc-2"))
            clock.set(today.atTime(8, 10))
            sport.addSession(SportStepType.STRENGTH, durationMinutes = 1)
            clock.set(today.atTime(19, 0))
            sport.addSession(SportStepType.STRENGTH, durationMinutes = 2)

            sport.acceptSuggestion("hc-1")
            assertEquals(listOf(32.0, 2.0), entries.getDay(today).map { it.value })

            sport.acceptSuggestion("hc-2")
            assertEquals(setOf<String?>("hc-1", "hc-2"), entries.getDay(today).map { it.key }.toSet())

            suggestions.addIfNew(suggestion().copy(id = "hc-3"))
            sport.acceptSuggestion("hc-3")
            assertEquals(3, entries.getDay(today).size)
        }

    @Test
    fun `une séance notée un autre jour n'est pas remplacée`() = runTest {
        suggestions.addIfNew(suggestion(yesterday))
        sport.addSession(SportStepType.STRENGTH, durationMinutes = 45)

        sport.acceptSuggestion("hc-1")

        assertEquals(45.0, entries.getDay(today).single().value)
        assertEquals("hc-1", entries.getDay(yesterday).single().key)
    }

    @Test
    fun `le type choisi l'emporte sur le type proposé, et décide de la saisie remplacée`() = runTest {
        suggestions.addIfNew(suggestion())
        sport.addSession(SportStepType.STRENGTH, durationMinutes = 45)
        sport.completeDueSession()

        sport.acceptSuggestion("hc-1", SportStepType.CARDIO)

        assertEquals(
            mapOf(SportStepType.CARDIO.name to 32.0, SportStepType.STRENGTH.name to 45.0),
            entries.getDay(today).associate { it.meta.getValue(EntryMeta.TYPE) to it.value },
        )
        assertFailsWith<IllegalArgumentException> { sport.acceptSuggestion("hc-1", SportStepType.REST) }
    }

    @Test
    fun `une suggestion acceptée puis supprimée ne revient pas`() = runTest {
        suggestions.addIfNew(suggestion())
        sport.acceptSuggestion("hc-1")

        sport.removeSession(entries.getDay(today).single().id)

        assertEquals(false, suggestions.addIfNew(suggestion()))
        assertIs<ActionResult.Unchanged>(sport.acceptSuggestion("hc-1"))
        assertEquals(emptyList(), entries.getDay(today))
    }

    @Test
    fun `une suggestion écartée n'est plus proposée et ne peut plus être acceptée`() = runTest {
        suggestions.addIfNew(suggestion())

        assertIs<ActionResult.Applied>(sport.dismissSuggestion("hc-1"))

        assertEquals(false, suggestions.addIfNew(suggestion()))
        assertEquals(emptyList(), suggestions.observePending(yesterday).first())
        assertIs<ActionResult.Unchanged>(sport.acceptSuggestion("hc-1"))
        assertEquals(emptyList(), entries.getDay(today))
    }

    // --- Nuit

    private suspend fun watchNight() {
        val at = today.atTime(8, 0).atZone(FixedClock.PARIS).toInstant()
        entries.put(Entry(0, GoalId.SLEEP_DURATION, today, at, 300.0, EntrySource.HEALTH_CONNECT, EntryKeys.NIGHT))
        entries.put(Entry(0, GoalId.BEDTIME, today, at, 800.0, EntrySource.HEALTH_CONNECT, EntryKeys.NIGHT))
    }

    /** Le coucher de cette nuit compte pour hier. */
    private suspend fun lastBedtime() = days.getDay(yesterday)!!.goal(GoalId.BEDTIME)

    @Test
    fun `corriger la nuit d'hier change sa durée, mais pas le coucher d'avant-hier`() = runTest {
        refreshDay()
        val before = days.getDay(dayBefore)

        assertIs<ActionResult.Applied>(night.saveNight(sleepMinutes = 480, bedtime = LocalTime.of(22, 0), date = yesterday))

        assertEquals(GoalStatus.MET, days.getDay(yesterday)!!.goal(GoalId.SLEEP_DURATION).status)
        assertEquals(before, days.getDay(dayBefore))
        assertEquals(
            ActionResult.Refused(Refusal.DAY_LOCKED),
            night.saveNight(bedtime = LocalTime.of(22, 0), date = yesterday),
        )
    }

    @Test
    fun `la nuit saisie l'emporte sur la montre, et l'effacer lui rend la main`() = runTest {
        watchNight()
        assertEquals(300.0, refreshDay().today.goal(GoalId.SLEEP_DURATION).value)

        val saved = night.saveNight(sleepMinutes = 480, bedtime = LocalTime.of(22, 50))
        assertEquals(480.0, saved.goal(GoalId.SLEEP_DURATION).value)
        assertEquals(GoalStatus.MET, saved.goal(GoalId.SLEEP_DURATION).status)
        assertEquals(650.0, lastBedtime().value)
        assertEquals(GoalStatus.MET, lastBedtime().status)
        assertEquals(GoalStatus.PENDING, saved.goal(GoalId.BEDTIME).status)

        // Une synchro de la montre après la saisie ne reprend pas la main.
        watchNight()
        assertEquals(480.0, refreshDay().today.goal(GoalId.SLEEP_DURATION).value)

        val cleared = night.clearCorrection()
        assertEquals(300.0, cleared.goal(GoalId.SLEEP_DURATION).value)
        assertEquals(800.0, lastBedtime().value)
        assertEquals(GoalStatus.MISSED, lastBedtime().status)
        assertIs<ActionResult.Unchanged>(night.clearCorrection())
    }

    @Test
    fun `corriger une nuit trop courte à 7 h 40 la fait passer de ratée à atteinte`() = runTest {
        watchNight()
        assertEquals(GoalStatus.MISSED, refreshDay().today.goal(GoalId.SLEEP_DURATION).status)

        assertEquals(GoalStatus.MET, night.saveNight(sleepMinutes = 460).goal(GoalId.SLEEP_DURATION).status)

        assertEquals(GoalStatus.MISSED, night.clearCorrection().goal(GoalId.SLEEP_DURATION).status)
    }

    @Test
    fun `corriger seulement la durée laisse le coucher de la montre`() = runTest {
        watchNight()
        night.saveNight(sleepMinutes = 400)

        val saved = night.saveNight(sleepMinutes = 420)

        assertEquals(420.0, saved.goal(GoalId.SLEEP_DURATION).value)
        assertEquals(800.0, lastBedtime().value)
        assertEquals(3, entries.getDay(today).size)
    }

    @Test
    fun `début et fin de la nuit sont gardés quand tout est saisi, avant comme après minuit`() = runTest {
        suspend fun bounds() = entries.getDay(today).single { it.goal == GoalId.SLEEP_DURATION }.meta

        night.saveNight(sleepMinutes = 480, bedtime = LocalTime.of(23, 0))
        assertEquals(
            mapOf(EntryMeta.START to "2026-12-24T22:00:00Z", EntryMeta.END to "2026-12-25T06:00:00Z"),
            bounds(),
        )

        night.saveNight(sleepMinutes = 420, bedtime = LocalTime.of(0, 30))
        assertEquals(
            mapOf(EntryMeta.START to "2026-12-24T23:30:00Z", EntryMeta.END to "2026-12-25T06:30:00Z"),
            bounds(),
        )
    }

    // --- Coffres et célébrations

    private suspend fun perfectDay(date: LocalDate) {
        val at = date.atTime(10, 0).atZone(FixedClock.PARIS).toInstant()
        fun auto(goal: GoalId, value: Double, key: String) =
            Entry(0, goal, date, at, value, EntrySource.DEBUG, key)
        entries.putAll(
            listOf(
                auto(GoalId.STEPS, 11_000.0, EntryKeys.DAY),
                auto(GoalId.SCREEN_TIME, 5.0, "com.instagram.android"),
                auto(GoalId.SLEEP_DURATION, 480.0, EntryKeys.NIGHT),
                auto(GoalId.BEDTIME, 640.0, EntryKeys.NIGHT).copy(date = date.plusDays(1)),
                auto(GoalId.READING, 1.0, "r"),
                auto(GoalId.WATER, 2_000.0, "w"),
                auto(GoalId.SPORT, 30.0, "s").copy(meta = mapOf(EntryMeta.TYPE to SportStepType.CARDIO.name)),
            ),
        )
    }

    private fun dateGiving(freezeStockFull: Boolean = false, wanted: (ChestReward) -> Boolean): LocalDate =
        generateSequence(today) { it.minusDays(1) }.first { wanted(ChestEngine.reward(it, freezeStockFull)) }

    @Test
    fun `ouvrir un coffre crédite son contenu une seule fois`() = runTest {
        val earnedOn = dateGiving { it is ChestReward.Xp }
        clock.set(earnedOn.plusDays(1).atTime(9, 0))
        settings.update { it.copy(startDate = earnedOn) }
        perfectDay(earnedOn)
        val before = refreshDay()
        assertTrue(before.player.pendingCelebrations.any { it is Celebration.ChestAvailable })

        val opened = rewards.openChest(earnedOn).applied
        val again = rewards.openChest(earnedOn)

        val reward = assertIs<ChestReward.Xp>(ChestEngine.reward(earnedOn, freezeStockFull = false))
        assertEquals(Chest(earnedOn, earnedOn.plusDays(1), reward), opened.player.chests.single())
        assertEquals(before.totalXp + reward.amount, opened.totalXp)
        assertTrue(opened.player.pendingCelebrations.none { it is Celebration.ChestAvailable })
        assertEquals(opened.totalXp, assertIs<ActionResult.Unchanged>(again).refresh.totalXp)
        assertEquals(
            listOf(XpBonus(earnedOn.plusDays(1), reward.amount, XpBonusReason.CHEST)),
            player.get().xpBonuses,
        )
    }

    @Test
    fun `dix ouvertures simultanées ne créditent qu'une fois`() = runTest {
        val earnedOn = dateGiving { it is ChestReward.Xp }
        clock.set(earnedOn.plusDays(1).atTime(9, 0))
        settings.update { it.copy(startDate = earnedOn) }
        perfectDay(earnedOn)
        refreshDay()

        val results = withContext(Dispatchers.Default) {
            List(10) { async { rewards.openChest(earnedOn) } }.awaitAll()
        }

        assertEquals(1, results.count { it is ActionResult.Applied })
        assertEquals(1, player.get().xpBonuses.size)
    }

    @Test
    fun `un gel trouvé dans un coffre rejoint le stock, ou devient de l'XP s'il est plein`() = runTest {
        val earnedOn = dateGiving { it == ChestReward.Freeze }
        val openedOn = earnedOn.plusDays(1)
        clock.set(openedOn.atTime(9, 0))
        settings.update { it.copy(startDate = earnedOn) }
        perfectDay(earnedOn)
        assertEquals(1, refreshDay().streak.freezeStock)

        val opened = rewards.openChest(earnedOn).applied
        assertEquals(2, opened.streak.freezeStock)
        assertTrue(FreezeEvent(openedOn, FreezeEventKind.CHEST) in opened.player.freezeEvents)

        // Même coffre, mais avec un stock déjà plein.
        player.update { it.copy(chests = listOf(Chest(earnedOn))) }
        val asXp = rewards.openChest(earnedOn).applied
        assertEquals(ChestReward.Xp(ChestEngine.FULL_STOCK_XP), asXp.player.chests.single().reward)
        assertEquals(1, asXp.player.freezeEvents.count { it.kind == FreezeEventKind.CHEST })
    }

    @Test
    fun `un coffre du jour ne s'ouvre pas avant demain, un coffre inconnu n'existe pas`() = runTest {
        assertEquals(ActionResult.Refused(Refusal.CHEST_NOT_AVAILABLE), rewards.openChest(today))
        assertIs<ActionResult.Unchanged>(rewards.openChest(yesterday))
        assertEquals(emptyList(), player.get().xpBonuses)
    }

    @Test
    fun `une célébration vue quitte la file et ne revient pas`() = runTest {
        reading.addChapter()
        val key = player.get().pendingCelebrations.single { it is Celebration.GoalMet }.key

        val seen = rewards.markCelebrationSeen(key).applied

        assertTrue(seen.player.pendingCelebrations.none { it.key == key })
        assertIs<ActionResult.Unchanged>(rewards.markCelebrationSeen(key))
    }

    @Test
    fun `des célébrations montrées ensemble sont vues ensemble`() = runTest {
        val shown = listOf(Celebration.LevelUp(clock.today(), 3), Celebration.LevelUp(clock.today(), 4))
        val waiting = Celebration.FreezeEarned(clock.today())
        player.enqueueCelebrations(shown + waiting)

        val seen = rewards.markCelebrationsSeen(shown.map { it.key }.toSet() + "inconnue").applied

        assertEquals(listOf<Celebration>(waiting), seen.player.pendingCelebrations)
    }

    // --- Ce que tous les gestes ont en commun

    @Test
    fun `chaque geste compte comme une interaction`() = runTest {
        gesture.noteInteraction()
        assertEquals(clock.now(), player.get().lastOpenedAt)

        clock.set("2026-12-25T18:00")
        water.addGlass()
        assertEquals(clock.now(), player.get().lastOpenedAt)

        clock.set("2026-12-25T19:00")
        refreshDay()
        assertEquals(FixedClock("2026-12-25T18:00").now(), player.get().lastOpenedAt)
    }

    @Test
    fun `un geste va au bout même si l'écran qui l'a lancé disparaît`() = runTest {
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        listeners += DayListener { _, _ ->
            entered.complete(Unit)
            release.await()
        }
        val screen = launch { water.addGlass() }
        entered.await()

        screen.cancel()
        yield()
        assertTrue(!screen.isCompleted)
        release.complete(Unit)
        screen.join()

        assertEquals(250.0, days.getDay(today)?.goal(GoalId.WATER)?.value)
    }

    @Test
    fun `le dernier résultat est publié avant que les abonnés soient prévenus`() = runTest {
        assertNull(refreshDay.latest.value)
        val seen = mutableListOf<Double?>()
        listeners += DayListener { _, _ -> seen += refreshDay.latest.value?.today?.goal(GoalId.WATER)?.value }

        water.addGlass()
        water.addGlass()

        assertEquals(listOf<Double?>(250.0, 500.0), seen)
    }

    @Test
    fun `la mascotte suit l'heure et la journée`() = runTest {
        settings.update { it.copy(startDate = today) }
        assertEquals(MascotSituation.SLOW_START, refreshDay().mascot.situation)
        repeat(8) { water.addGlass() }
        reading.addChapter()
        assertEquals(MascotMood.HAPPY, sport.completeDueSession().applied.mascot.mood)

        clock.set("2026-12-25T23:00")
        assertEquals(MascotMood.ASLEEP, refreshDay().mascot.mood)
        assertEquals(MascotMood.ASLEEP, refreshDay.latest.value?.mascot?.mood)
    }
}
