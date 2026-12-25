package fr.saime.domain.usecase

import fr.saime.domain.engine.streak.StreakEngine
import fr.saime.domain.model.BadgeId
import fr.saime.domain.model.Celebration
import fr.saime.domain.model.Chest
import fr.saime.domain.model.ChestReward
import fr.saime.domain.model.DayOutcome
import fr.saime.domain.model.DaySummary
import fr.saime.domain.model.Entry
import fr.saime.domain.model.EntryKeys
import fr.saime.domain.model.EntryMeta
import fr.saime.domain.model.EntrySource
import fr.saime.domain.model.FreezeEvent
import fr.saime.domain.model.FreezeEventKind
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalStatus
import fr.saime.domain.model.PausePeriod
import fr.saime.domain.model.PlayerState
import fr.saime.domain.model.ProgressDetail
import fr.saime.domain.model.Settings
import fr.saime.domain.model.SportCheckpoint
import fr.saime.domain.model.SportStepType
import fr.saime.domain.model.TrackedApp
import fr.saime.domain.model.XpBonus
import fr.saime.domain.model.XpBonusReason
import fr.saime.domain.repo.DayRepository
import fr.saime.domain.repo.InMemoryDayRepository
import fr.saime.domain.repo.InMemoryEntryRepository
import fr.saime.domain.repo.InMemoryPlayerRepository
import fr.saime.domain.repo.InMemorySettingsRepository
import fr.saime.domain.repo.PlayerRepository
import fr.saime.domain.source.AutoSource
import fr.saime.domain.source.DayListener
import fr.saime.domain.source.SourceResult
import fr.saime.domain.time.FixedClock
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

private const val INSTAGRAM = "com.instagram.android"

@OptIn(ExperimentalCoroutinesApi::class)
class RefreshDayTest {
    /** Un jeudi. */
    private val day1 = LocalDate.of(2026, 12, 24)
    private val day2 = day1.plusDays(1)
    private val day3 = day1.plusDays(2)
    private val day4 = day1.plusDays(3)

    private val clock = FixedClock(day1.atTime(12, 0))
    private val settings = InMemorySettingsRepository(Settings(startDate = day1))
    private val entries = InMemoryEntryRepository()
    private val days = InMemoryDayRepository()
    private val player = InMemoryPlayerRepository()
    private val refresh = refreshDay()

    private fun refreshDay(
        sources: Set<AutoSource> = emptySet(),
        listeners: Set<DayListener> = emptySet(),
        days: DayRepository = this.days,
    ) = RefreshDay(clock, settings, entries, days, player, sources, listeners)

    private suspend fun refreshOn(date: LocalDate, hour: Int = 12): RefreshResult {
        clock.set(date.atTime(hour, 0))
        return refresh()
    }

    private fun entry(
        goal: GoalId,
        date: LocalDate,
        value: Double,
        source: EntrySource = EntrySource.MANUAL,
        key: String? = null,
        meta: Map<String, String> = emptyMap(),
    ) = Entry(
        goal = goal, date = date, at = date.atTime(10, 0).atZone(FixedClock.PARIS).toInstant(),
        value = value, source = source, key = key, meta = meta,
    )

    private suspend fun steps(date: LocalDate, count: Int) {
        entries.put(entry(GoalId.STEPS, date, count.toDouble(), EntrySource.HEALTH_CONNECT, EntryKeys.DAY))
    }

    private suspend fun screen(date: LocalDate, minutes: Int) {
        entries.put(entry(GoalId.SCREEN_TIME, date, minutes.toDouble(), EntrySource.USAGE_STATS, INSTAGRAM))
    }

    private suspend fun session(date: LocalDate, type: SportStepType): Long =
        entries.put(entry(GoalId.SPORT, date, 30.0, meta = mapOf(EntryMeta.TYPE to type.name)))

    /** Le coucher de la journée du [date], rangé avec sa nuit : au lendemain. */
    private suspend fun bedtime(date: LocalDate, minutes: Int) {
        val night = date.plusDays(1)
        entries.put(entry(GoalId.BEDTIME, night, minutes.toDouble(), EntrySource.HEALTH_CONNECT, EntryKeys.NIGHT))
    }

    private suspend fun meet(date: LocalDate, vararg goals: GoalId) = goals.forEach { goal ->
        when (goal) {
            GoalId.STEPS -> steps(date, 11_000)
            GoalId.SCREEN_TIME -> screen(date, 5)
            GoalId.READING -> entries.put(entry(goal, date, 1.0))
            GoalId.SPORT -> SportStepType.entries.forEach { session(date, it) }
            GoalId.SLEEP_DURATION ->
                entries.put(entry(goal, date, 480.0, EntrySource.HEALTH_CONNECT, EntryKeys.NIGHT))
            GoalId.BEDTIME -> bedtime(date, 640)
            GoalId.WATER -> entries.put(entry(goal, date, 2_000.0))
        }
    }

    /** De quoi valider la journée le jour même : le coucher, lui, n'est connu que le lendemain. */
    private val fiveGoals =
        arrayOf(GoalId.STEPS, GoalId.READING, GoalId.SPORT, GoalId.SLEEP_DURATION, GoalId.WATER)
    private val allGoals = GoalId.entries.toTypedArray()

    private fun DaySummary.status(goal: GoalId) = goals.single { it.goal == goal }.status

    private suspend fun outcomes() = days.getRange(day1..day1.plusDays(60)).map { it.outcome }

    private suspend fun pending() = player.get().pendingCelebrations

    private inline fun <reified T : Celebration> List<Celebration>.only() = filterIsInstance<T>()

    /** Vide la file, comme l'écran des célébrations. */
    private suspend fun seeAll() = pending().forEach { player.markCelebrationSeen(it.key) }

    // --- Deux appels de suite

    @Test
    fun `deux appels sans nouvelle donnée donnent le même état et aucune célébration en double`() = runTest {
        meet(day1, *allGoals)
        refreshOn(day1)
        val first = refreshOn(day2)
        val firstDays = days.getRange(day1..day2)

        val second = refresh()

        assertEquals(first.copy(newCelebrations = emptyList(), badges = second.badges), second)
        assertEquals(emptyList(), second.badges.new)
        assertEquals(firstDays, days.getRange(day1..day2))
        assertEquals(first.player, player.get())
        assertEquals(pending().map { it.key }.distinct(), pending().map { it.key })
    }

    @Test
    fun `une célébration vue ne revient pas`() = runTest {
        meet(day1, *fiveGoals)
        refresh()
        seeAll()

        assertEquals(emptyList(), refresh().newCelebrations)
        assertEquals(emptyList(), pending())
    }

    @Test
    fun `rien n'est réécrit quand rien n'a changé`() = runTest {
        var writes = 0
        val counting = object : DayRepository by days {
            override suspend fun save(days: List<DaySummary>) {
                writes++
                this@RefreshDayTest.days.save(days)
            }
        }
        val refresh = refreshDay(days = counting)

        refresh()
        refresh()

        assertEquals(1, writes)
    }

    // --- Clôture

    @Test
    fun `une nuit trop courte est ratée le matin même, et son XP partiel arrive à la clôture`() = runTest {
        entries.put(entry(GoalId.SLEEP_DURATION, day1, 360.0, EntrySource.HEALTH_CONNECT, EntryKeys.NIGHT))

        val morning = refreshOn(day1, hour = 8)
        assertEquals(GoalStatus.MISSED, morning.today.status(GoalId.SLEEP_DURATION))
        assertEquals(0, morning.today.xp)

        refreshOn(day2, hour = 8)
        val closed = days.getRange(day1..day1).single()
        assertEquals(GoalStatus.MISSED, closed.status(GoalId.SLEEP_DURATION))
        assertEquals(5, closed.xp)
    }

    @Test
    fun `à minuit la veille est clôturée une fois, le cycle avance une fois, le temps d'écran devient atteint`() =
        runTest {
            meet(day1, GoalId.SCREEN_TIME, GoalId.WATER)
            session(day1, SportStepType.CARDIO)
            val evening = refreshOn(day1, hour = 23)
            assertEquals(GoalStatus.ON_TRACK, evening.today.status(GoalId.SCREEN_TIME))
            assertEquals(20, evening.totalXp)
            assertEquals(0, evening.player.sportPosition)

            val morning = refreshOn(day2, hour = 0)
            refreshOn(day2, hour = 1)
            refreshOn(day2, hour = 9)

            val closed = days.getDay(day1)!!
            assertTrue(closed.closed)
            assertEquals(GoalStatus.MET, closed.status(GoalId.SCREEN_TIME))
            assertEquals(30, closed.xp)
            assertEquals(30, morning.totalXp)
            assertEquals(DayOutcome.MISSED, closed.outcome)
            assertEquals(1, player.get().sportPosition)
            val sport = morning.today.goals.single { it.goal == GoalId.SPORT }
            assertEquals(SportStepType.STRENGTH.name, sport.detail[ProgressDetail.DUE_STEP])
        }

    @Test
    fun `trois jours sans appel - trois journées clôturées, un gel couvre la première, puis la série tombe`() = runTest {
        val start = day1.minusDays(1)
        settings.update { it.copy(startDate = start) }
        meet(start, *fiveGoals)
        refreshOn(start)

        val back = refreshOn(day4)

        assertEquals(
            listOf(DayOutcome.VALIDATED, DayOutcome.FROZEN, DayOutcome.MISSED, DayOutcome.MISSED, DayOutcome.IN_PROGRESS),
            days.getRange(start..day4).map { it.outcome },
        )
        assertTrue(days.getRange(start..day3).all { it.closed })
        assertEquals(0, back.streak.current)
        assertEquals(1, back.streak.best)
        assertEquals(listOf(Celebration.FreezeUsed(day1, 1)), pending().only<Celebration.FreezeUsed>())
        assertEquals(listOf(Celebration.StreakLost(day2, 1)), pending().only<Celebration.StreakLost>())
    }

    @Test
    fun `après une absence, le cycle de sport avance comme si chaque jour avait été clôturé à temps`() = runTest {
        refreshOn(day1)
        session(day1, SportStepType.CARDIO)
        session(day2, SportStepType.STRENGTH)

        val back = refreshOn(day4)

        // Cardio, renfo, puis repos : un cycle terminé.
        assertEquals(SportCheckpoint(position = 0, cyclesCompleted = 1), back.player.sport)
        assertEquals(GoalStatus.MET, days.getDay(day3)!!.status(GoalId.SPORT))
    }

    @Test
    fun `sans date de début, l'historique commence à la première journée enregistrée`() = runTest {
        settings.update { it.copy(startDate = null) }
        refreshOn(day1)
        refreshOn(day3)

        assertEquals(listOf(day1, day2, day3), days.getRange(day1.minusDays(9)..day4).map { it.date })
    }

    @Test
    fun `une clôture interrompue avant l'écriture des journées n'avance pas le cycle deux fois`() = runTest {
        session(day1, SportStepType.CARDIO)
        refreshOn(day1)
        clock.set(day2.atTime(0, 5))
        val broken = object : DayRepository by days {
            override suspend fun save(days: List<DaySummary>) = throw IOException("disque plein")
        }
        assertFailsWith<IOException> { refreshDay(days = broken)() }

        refresh()

        assertEquals(1, player.get().sportPosition)
        assertTrue(days.getDay(day1)!!.closed)
    }

    @Test
    fun `un voyage vers l'ouest rouvre la journée, sans avancer le cycle deux fois`() = runTest {
        session(day1, SportStepType.CARDIO)
        clock.set(day2.atTime(0, 30))
        refresh()
        assertEquals(1, player.get().sportPosition)

        clock.moveTo(ZoneId.of("America/New_York"))
        val reopened = refresh()
        assertEquals(day1, reopened.today.date)
        assertEquals(false, days.getDay(day1)!!.closed)
        assertEquals(0, player.get().sportPosition)

        clock.set(day2.atTime(1, 0))
        refresh()
        assertEquals(1, player.get().sportPosition)
    }

    // --- Relecture d'hier

    @Test
    fun `les pas d'hier arrivés ce matin valident la veille, rendent le gel et recalculent la série`() = runTest {
        val start = day1.minusDays(1)
        settings.update { it.copy(startDate = start) }
        meet(start, *fiveGoals)
        refreshOn(start)
        meet(day1, GoalId.READING, GoalId.SPORT, GoalId.SLEEP_DURATION, GoalId.WATER)
        bedtime(day1, 800)
        steps(day1, 8_000)

        val before = refreshOn(day2, hour = 7)
        assertEquals(DayOutcome.FROZEN, days.getDay(day1)!!.outcome)
        assertEquals(0, before.streak.freezeStock)
        assertEquals(1, before.streak.current)
        assertEquals(1, pending().only<Celebration.FreezeUsed>().size)

        steps(day1, 11_000)
        val after = refreshOn(day2, hour = 8)

        assertEquals(DayOutcome.VALIDATED, days.getDay(day1)!!.outcome)
        assertEquals(1, after.streak.freezeStock)
        assertEquals(emptyList(), after.player.freezeEvents.filter { it.kind == FreezeEventKind.CONSUMED })
        assertEquals(2, after.streak.current)
        // 4 objectifs et les pas à moitié faits, puis 5 objectifs et la journée validée.
        assertEquals(before.totalXp - 45 + 70, after.totalXp)
        assertEquals(listOf(Celebration.DayValidated(day1, 2)), after.newCelebrations.only<Celebration.DayValidated>())
        assertEquals(emptyList(), pending().only<Celebration.FreezeUsed>())
    }

    @Test
    fun `une séance ajoutée pour hier fait avancer le cycle, la retirer le fait reculer`() = runTest {
        refreshOn(day1)
        assertEquals(0, refreshOn(day2).player.sportPosition)

        val id = session(day1, SportStepType.CARDIO)
        val added = refresh()
        assertEquals(1, added.player.sportPosition)
        assertEquals(1, refresh().player.sportPosition)

        entries.delete(id)
        assertEquals(0, refresh().player.sportPosition)
    }

    @Test
    fun `l'étape choisie par l'utilisateur après la clôture n'est pas écrasée`() = runTest {
        refreshOn(day1)
        refreshOn(day2)
        player.update { it.copy(sportPosition = 2) }

        session(day1, SportStepType.CARDIO)
        refresh()

        assertEquals(2, refresh().player.sportPosition)
    }

    @Test
    fun `changer ses réglages ne modifie pas la veille`() = runTest {
        meet(day1, *fiveGoals)
        meet(day1, GoalId.SCREEN_TIME)
        refreshOn(day1)
        refreshOn(day2)
        val yesterday = days.getDay(day1)

        settings.update {
            it.copy(
                targets = it.targets.copy(steps = 20_000, waterMl = 5_000),
                enabledGoals = it.enabledGoals - GoalId.READING,
                trackedApps = it.trackedApps + TrackedApp("com.tiktok", "TikTok", 5),
                validationThreshold = 6,
            )
        }
        val result = refresh()

        assertEquals(yesterday, days.getDay(day1))
        assertEquals(20_000.0, result.today.goals.single { it.goal == GoalId.STEPS }.target)
        assertEquals(6, result.today.activeCount)
    }

    @Test
    fun `les journées d'avant-hier ne sont plus relues`() = runTest {
        refreshOn(day1)
        refreshOn(day2)
        refreshOn(day3)
        meet(day1, *fiveGoals)

        refresh()

        assertEquals(0, days.getDay(day1)!!.metCount)
    }

    @Test
    fun `la dernière journée clôturée n'est pas relue si elle date d'avant hier`() = runTest {
        refreshOn(day1)
        refreshOn(day2)
        meet(day1, *fiveGoals)

        refreshOn(day4)

        assertEquals(0, days.getDay(day1)!!.metCount)
    }

    // --- Pause et sport désactivé

    @Test
    fun `en pause, ni la série ni le cycle de sport ne bougent`() = runTest {
        val start = day1.minusDays(1)
        settings.update { it.copy(startDate = start) }
        meet(start, *fiveGoals)
        refreshOn(start)
        settings.update { it.copy(pause = PausePeriod(day1)) }
        session(day1, SportStepType.STRENGTH)
        // La veille de la pause a avancé le cycle jusqu'au renfo.
        assertEquals(1, refreshOn(day1).player.sportPosition)

        val paused = refreshOn(day2)
        assertEquals(DayOutcome.PAUSED, days.getDay(day1)!!.outcome)
        assertEquals(1, paused.streak.current)
        assertEquals(1, paused.player.sportPosition)

        // Arrêter la pause aujourd'hui ne la retire pas à hier.
        settings.update { it.copy(pause = null) }
        val resumed = refresh()
        assertEquals(DayOutcome.PAUSED, days.getDay(day1)!!.outcome)
        assertEquals(1, resumed.streak.current)
        assertEquals(false, resumed.today.paused)
    }

    @Test
    fun `l'objectif Sport désactivé n'avance pas le cycle, même un jour de repos`() = runTest {
        settings.update { it.copy(enabledGoals = it.enabledGoals - GoalId.SPORT) }
        player.update { it.copy(sportPosition = 2) }
        refreshOn(day1)

        assertEquals(SportCheckpoint(position = 2), refreshOn(day3).player.sport)
    }

    @Test
    fun `une journée réussie en pause ne fête que ses objectifs`() = runTest {
        settings.update { it.copy(pause = PausePeriod(day1)) }
        meet(day1, *allGoals)

        val celebrations = refresh().newCelebrations

        // Ni le temps d'écran ni le coucher, pas encore joués.
        assertEquals(5, celebrations.only<Celebration.GoalMet>().size)
        assertEquals(emptyList(), celebrations.only<Celebration.DayValidated>())
        assertEquals(emptyList(), celebrations.only<Celebration.DayPerfect>())
    }

    @Test
    fun `le dixième cycle terminé donne son badge dès la clôture`() = runTest {
        player.update { it.copy(sportPosition = 2, sportCyclesCompleted = 9) }
        refreshOn(day1)

        assertEquals(listOf(Celebration.BadgeEarned(day2, BadgeId.ATHLETE)), refreshOn(day2).newCelebrations)
    }

    // --- Célébrations

    @Test
    fun `la cinquième validation met en file la journée validée`() = runTest {
        meet(day1, GoalId.STEPS, GoalId.READING, GoalId.SLEEP_DURATION, GoalId.SPORT)
        refresh()
        assertEquals(emptyList(), pending().only<Celebration.DayValidated>())

        meet(day1, GoalId.WATER)
        val result = refresh()

        assertEquals(
            listOf(Celebration.GoalMet(day1, GoalId.WATER), Celebration.DayValidated(day1, streak = 1)),
            result.newCelebrations,
        )
    }

    @Test
    fun `sans objectif coucher, une journée parfaite met le coffre en file le lendemain, pas le jour même`() = runTest {
        settings.update { it.copy(enabledGoals = it.enabledGoals - GoalId.BEDTIME) }
        meet(day1, *allGoals)
        val sameDay = refreshOn(day1)
        assertEquals(1, pending().only<Celebration.DayPerfect>().size)
        assertEquals(emptyList(), pending().only<Celebration.ChestAvailable>())
        assertEquals(emptyList(), sameDay.player.chests)

        val nextDay = refreshOn(day2)

        assertEquals(listOf(Celebration.ChestAvailable(day1)), nextDay.newCelebrations.only<Celebration.ChestAvailable>())
        assertEquals(listOf(Chest(day1)), nextDay.player.chests)
    }

    @Test
    fun `un coffre ouvert et son contenu survivent aux rafraîchissements`() = runTest {
        meet(day1, *allGoals)
        refreshOn(day1)
        refreshOn(day2)
        val opened = Chest(day1, openedOn = day2, reward = ChestReward.Freeze)
        val fromChest = FreezeEvent(day2, FreezeEventKind.CHEST)
        player.update { it.copy(chests = listOf(opened), freezeEvents = it.freezeEvents + fromChest) }

        val result = refresh()

        assertEquals(listOf(opened), result.player.chests)
        assertTrue(fromChest in result.player.freezeEvents)
        assertEquals(2, result.streak.freezeStock)
        assertEquals(result.player, refresh().player)
    }

    @Test
    fun `une veille corrigée qui n'est plus parfaite perd son coffre fermé`() = runTest {
        meet(day1, *allGoals)
        refreshOn(day1)
        refreshOn(day2)

        entries.deleteLatest(GoalId.READING, day1)
        val result = refresh()

        assertEquals(emptyList(), result.player.chests)
        assertEquals(emptyList(), pending().only<Celebration.ChestAvailable>())
    }

    @Test
    fun `des journées importées ne font pas refêter les victoires d'hier ni un coffre déjà ouvert`() = runTest {
        meet(day1, *allGoals)
        refreshOn(day1)
        refreshOn(day2)
        val opened = Chest(day1, openedOn = day2, reward = ChestReward.Xp(20))
        val imported = InMemoryPlayerRepository(
            player.get().copy(chests = listOf(opened), lastClosure = null, pendingCelebrations = emptyList()),
        )

        val result = RefreshDay(clock, settings, entries, days, imported, emptySet(), emptySet())()

        assertEquals(listOf(Celebration.LevelUp(day2, 2)), result.newCelebrations)
    }

    @Test
    fun `un jour de repos est atteint sans être fêté`() = runTest {
        player.update { it.copy(sportPosition = 2) }

        val result = refresh()

        assertEquals(GoalStatus.MET, result.today.status(GoalId.SPORT))
        assertEquals(emptyList(), result.newCelebrations)
    }

    @Test
    fun `le temps d'écran n'est fêté qu'une fois la journée finie`() = runTest {
        meet(day1, GoalId.SCREEN_TIME)
        assertEquals(emptyList(), refreshOn(day1).newCelebrations)

        assertEquals(listOf(Celebration.GoalMet(day1, GoalId.SCREEN_TIME)), refreshOn(day2).newCelebrations)
    }

    @Test
    fun `sept jours de suite - paliers, badges, gel gagné et niveaux, chacun une seule fois`() = runTest {
        repeat(8) {
            val date = day1.plusDays(it.toLong())
            meet(date, *fiveGoals)
            refreshOn(date)
            refreshOn(date, hour = 20)
        }

        val day7 = day1.plusDays(6)
        assertEquals(
            listOf(Celebration.StreakMilestone(day3, 3), Celebration.StreakMilestone(day7, 7)),
            pending().only<Celebration.StreakMilestone>(),
        )
        assertEquals(listOf(Celebration.FreezeEarned(day7)), pending().only<Celebration.FreezeEarned>())
        assertEquals(
            setOf(BadgeId.STREAK_3, BadgeId.STREAK_7, BadgeId.WELL_HYDRATED, BadgeId.WALKER, BadgeId.MARMOT),
            pending().only<Celebration.BadgeEarned>().map { it.badge }.toSet(),
        )
        assertEquals(5, pending().only<Celebration.BadgeEarned>().size)
        // 8 × 70 = 560 XP : niveau 2 à 100, niveau 3 à 383.
        assertEquals(listOf(2, 3), pending().only<Celebration.LevelUp>().map { it.level })
        assertEquals(8, pending().only<Celebration.DayValidated>().size)
    }

    @Test
    fun `une veille validée après coup ne fait pas fêter deux fois le même palier ni le même gel`() = runTest {
        val dates = List(8) { day1.plusDays(it.toLong()) }
        for (date in dates.take(6)) {
            meet(date, *fiveGoals)
            refreshOn(date)
        }
        // Septième jour gelé, faute de pas ; le huitième porte la série à 7.
        meet(dates[6], GoalId.READING, GoalId.SPORT, GoalId.SLEEP_DURATION, GoalId.WATER)
        bedtime(dates[6], 800)
        refreshOn(dates[6])
        meet(dates[7], *fiveGoals)
        assertEquals(7, refreshOn(dates[7]).streak.current)
        seeAll()

        steps(dates[6], 11_000)
        val late = refresh()

        assertEquals(8, late.streak.current)
        assertEquals(emptyList(), late.newCelebrations.only<Celebration.StreakMilestone>())
        assertEquals(emptyList(), late.newCelebrations.only<Celebration.FreezeEarned>())
    }

    @Test
    fun `réparer sa série la fête et retire l'annonce de la série perdue`() = runTest {
        val dates = List(5) { day1.plusDays(it.toLong()) }
        for (date in dates.take(2)) {
            meet(date, *fiveGoals)
            refreshOn(date)
        }
        // Un gel couvre le troisième jour, la série tombe le quatrième.
        val broken = refreshOn(dates[4])
        assertEquals(Celebration.StreakLost(dates[3], 2), broken.newCelebrations.only<Celebration.StreakLost>().single())

        meet(dates[4], *fiveGoals)
        meet(dates[4], GoalId.SCREEN_TIME)
        val repaired = refresh()

        assertEquals(
            listOf(Celebration.StreakRepaired(dates[4], 2)),
            repaired.newCelebrations.only<Celebration.StreakRepaired>(),
        )
        assertEquals(DayOutcome.REPAIRED, days.getDay(dates[3])!!.outcome)
        assertEquals(3, repaired.streak.current)
        assertEquals(emptyList(), pending().only<Celebration.StreakLost>())
    }

    @Test
    fun `un bonus d'XP peut faire passer un niveau`() = runTest {
        refresh()
        player.update { it.copy(xpBonuses = listOf(XpBonus(day1, 120, XpBonusReason.CHEST))) }

        val result = refresh()

        assertEquals(120, result.totalXp)
        assertEquals(2, result.level.level)
        assertEquals(listOf(Celebration.LevelUp(day1, 2)), result.newCelebrations)
    }

    @Test
    fun `le lendemain d'une journée ratée rapporte le double`() = runTest {
        refreshOn(day1)
        meet(day2, GoalId.WATER, GoalId.READING)

        assertEquals(40, refreshOn(day2).today.xp)
    }

    // --- Sources et abonnés

    private inner class FakeSource(
        override val id: String,
        private val available: Boolean = true,
        private val read: suspend (List<LocalDate>) -> SourceResult,
    ) : AutoSource {
        val asked = mutableListOf<List<LocalDate>>()
        override suspend fun isAvailable() = available
        override suspend fun refresh(days: List<LocalDate>): SourceResult {
            asked += days
            return read(days)
        }
    }

    @Test
    fun `une source en échec est signalée, les autres comptent et les abonnés sont appelés`() = runTest {
        val failure = SourceResult.Failure("hors service")
        val stepsSource = FakeSource("steps") {
            steps(day1, 11_000)
            SourceResult.Success(1)
        }
        val heard = mutableListOf<Pair<DaySummary, PlayerState>>()
        val refresh = refreshDay(
            sources = setOf(
                FakeSource("returns") { failure },
                FakeSource("throws") { throw IOException("boum") },
                FakeSource("times out inside") { withTimeout(10) { awaitCancellation() } },
                FakeSource("hangs") { awaitCancellation() },
                FakeSource("denied", available = false) { error("ne doit pas être lue") },
                stepsSource,
            ),
            listeners = setOf(
                DayListener { _, _ -> error("abonné en panne") },
                DayListener { today, player -> heard += today to player },
            ),
        )

        val result = refresh()

        assertEquals(failure, result.sources["returns"])
        assertIs<IOException>(assertIs<SourceResult.Failure>(result.sources["throws"]).cause)
        assertIs<SourceResult.Failure>(result.sources["times out inside"])
        assertIs<SourceResult.Failure>(result.sources["hangs"])
        assertEquals(SourceResult.Unavailable, result.sources["denied"])
        assertEquals(SourceResult.Success(1), result.sources["steps"])
        assertEquals(GoalStatus.MET, result.today.status(GoalId.STEPS))
        assertEquals(listOf(result.today to player.get()), heard)
        assertEquals(listOf("abonné en panne"), result.listenerFailures.map { it.message })
    }

    @Test
    fun `les sources relisent hier et aujourd'hui, et les journées restées ouvertes`() = runTest {
        val source = FakeSource("steps") { SourceResult.Success(0) }
        val refresh = refreshDay(sources = setOf(source))

        refresh()
        clock.set(day4.atTime(12, 0))
        refresh()
        refresh()

        assertEquals(
            listOf(listOf(day1.minusDays(1), day1), listOf(day1, day2, day3, day4), listOf(day3, day4)),
            source.asked,
        )
    }

    // --- Appels simultanés

    @Test
    fun `dix appels en même temps ne produisent ni doublon ni état incohérent`() = runTest {
        meet(day1, *allGoals)
        refreshOn(day1)
        clock.set(day2.atTime(0, 1))
        meet(day2, *fiveGoals)
        var running = 0
        var overlaps = 0
        val source = FakeSource("slow") {
            if (++running > 1) overlaps++
            delay(5)
            running--
            SourceResult.Success(0)
        }
        val refresh = refreshDay(sources = setOf(source))

        val results = withContext(Dispatchers.Default) { List(10) { async { refresh() } }.awaitAll() }

        assertEquals(10, source.asked.size)
        assertEquals(0, overlaps)
        assertEquals(1, results.map { it.today }.distinct().size)
        assertEquals(1, results.map { it.player }.distinct().size)
        val queued = results.flatMap { it.newCelebrations }.map { it.key }
        assertEquals(queued.distinct(), queued)
        assertEquals(listOf(DayOutcome.PERFECT, DayOutcome.IN_PROGRESS), outcomes())
        assertEquals(2, results.first().streak.current)
        val state = player.get()
        assertEquals(1, state.sportPosition)
        assertEquals(listOf(Chest(day1)), state.chests)
        assertEquals(state.badges.map { it.badge }.distinct(), state.badges.map { it.badge })
        assertEquals(StreakEngine.replay(days.getRange(day1..day1), days.getDay(day2)!!).freezeEvents, state.freezeEvents)
    }

    @Test
    fun `sans rafraîchissement, celui en cours finit d'abord et le suivant attend`() = runTest {
        val steps = mutableListOf<String>()
        val reading = CompletableDeferred<Unit>()
        val slow = object : AutoSource {
            override val id = "lente"
            override suspend fun isAvailable() = true
            override suspend fun refresh(days: List<LocalDate>): SourceResult {
                steps += "lecture"
                reading.await()
                return SourceResult.Success(0)
            }
        }
        val refresh = refreshDay(sources = setOf(slow))
        launch { refresh() }
        runCurrent()
        launch { refresh.withoutRefresh { steps += "début"; delay(1_000); steps += "fin" } }
        runCurrent()
        launch { refresh() }
        runCurrent()
        assertEquals(listOf("lecture"), steps)

        reading.complete(Unit)
        advanceUntilIdle()

        assertEquals(listOf("lecture", "début", "fin", "lecture"), steps)
    }

    @Test
    fun `un coffre ouvert pendant le calcul n'est pas perdu`() = runTest {
        meet(day1, *allGoals)
        refreshOn(day1)
        refreshOn(day2)
        val opened = Chest(day1, openedOn = day2, reward = ChestReward.Freeze)
        val fromChest = FreezeEvent(day2, FreezeEventKind.CHEST)
        // L'écriture des célébrations suit la lecture de l'état : le coffre s'ouvre entre les deux.
        val racing = object : PlayerRepository by player {
            override suspend fun enqueueCelebrations(celebrations: List<Celebration>): List<Celebration> {
                player.update { it.copy(chests = listOf(opened), freezeEvents = it.freezeEvents + fromChest, sportPosition = 2) }
                return player.enqueueCelebrations(celebrations)
            }
        }

        val result = RefreshDay(clock, settings, entries, days, racing, emptySet(), emptySet())()

        assertEquals(listOf(opened), result.player.chests)
        assertTrue(fromChest in result.player.freezeEvents)
        assertEquals(2, result.player.sportPosition)
    }
}
