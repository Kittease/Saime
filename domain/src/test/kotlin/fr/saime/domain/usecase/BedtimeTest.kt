package fr.saime.domain.usecase

import fr.saime.domain.engine.mascot.MascotSituation
import fr.saime.domain.model.BadgeId
import fr.saime.domain.model.Celebration
import fr.saime.domain.model.Chest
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
import fr.saime.domain.model.Settings
import fr.saime.domain.model.SportStepType
import fr.saime.domain.repo.InMemoryDayRepository
import fr.saime.domain.repo.InMemoryEntryRepository
import fr.saime.domain.repo.InMemoryPlayerRepository
import fr.saime.domain.repo.InMemorySettingsRepository
import fr.saime.domain.time.FixedClock
import fr.saime.domain.time.bedtimeToMinutes
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

/**
 * Le coucher de J est l'heure de début de la nuit qui finit le matin de J+1 (conception §2.2), et le verdict de J l'attend
 * (§3.3). [eve] est J, [morning] est J+1.
 */
class BedtimeTest {
    private val eve = LocalDate.of(2026, 12, 24)
    private val morning = eve.plusDays(1)
    private val start = eve.minusDays(3)

    private val clock = FixedClock(start.atTime(12, 0))
    private val settings = InMemorySettingsRepository(Settings(startDate = start))
    private val entries = InMemoryEntryRepository()
    private val days = InMemoryDayRepository()
    private val player = InMemoryPlayerRepository()
    private val refresh = RefreshDay(clock, settings, entries, days, player, emptySet(), emptySet())
    private val nights = NightActions(clock, entries, UserGesture(clock, player, refresh))

    private suspend fun refreshAt(date: LocalDate, time: String): RefreshResult {
        clock.set(date.atTime(LocalTime.parse(time)))
        return refresh()
    }

    private suspend fun measure(goal: GoalId, date: LocalDate, value: Double, key: String, meta: Map<String, String> = emptyMap()) {
        val at = date.atTime(12, 0).atZone(FixedClock.PARIS).toInstant()
        entries.put(Entry(0, goal, date, at, value, EntrySource.HEALTH_CONNECT, key, meta))
    }

    /** La nuit que la montre envoie : elle est rangée au jour du réveil. */
    private suspend fun night(wakeDay: LocalDate, bedtime: String, wake: String) {
        val asleep = LocalTime.parse(bedtime)
        val from = if (asleep >= LocalTime.NOON) wakeDay.minusDays(1) else wakeDay
        val minutes = Duration.between(from.atTime(asleep), wakeDay.atTime(LocalTime.parse(wake))).toMinutes()
        measure(GoalId.SLEEP_DURATION, wakeDay, minutes.toDouble(), EntryKeys.NIGHT)
        measure(GoalId.BEDTIME, wakeDay, bedtimeToMinutes(asleep).toDouble(), EntryKeys.NIGHT)
    }

    private suspend fun meet(date: LocalDate, vararg goals: GoalId) = goals.forEach { goal ->
        when (goal) {
            GoalId.STEPS -> measure(goal, date, 11_000.0, EntryKeys.DAY)
            GoalId.SCREEN_TIME -> measure(goal, date, 5.0, "com.instagram.android")
            GoalId.READING -> measure(goal, date, 1.0, "read")
            GoalId.WATER -> measure(goal, date, 2_000.0, "water")
            GoalId.SPORT -> SportStepType.entries.forEach {
                measure(goal, date, 30.0, it.name, mapOf(EntryMeta.TYPE to it.name))
            }
            GoalId.SLEEP_DURATION, GoalId.BEDTIME -> error("voir night()")
        }
    }

    private suspend fun fiveWithoutNight(date: LocalDate) =
        meet(date, GoalId.STEPS, GoalId.SCREEN_TIME, GoalId.READING, GoalId.WATER, GoalId.SPORT)

    /** Trois journées validées, puis J à 4 sur 5 : son coucher décidera. Vu à 23 h, puis juste après minuit. */
    private suspend fun oneShortAtMidnight(): RefreshResult {
        for (date in listOf(start, start.plusDays(1), start.plusDays(2))) {
            fiveWithoutNight(date)
            refreshAt(date, "20:00")
        }
        meet(eve, GoalId.STEPS, GoalId.READING, GoalId.WATER, GoalId.SPORT)
        refreshAt(eve, "23:00")
        seeAll()
        return refreshAt(morning, "00:05")
    }

    private suspend fun seeAll() = player.get().pendingCelebrations.forEach { player.markCelebrationSeen(it.key) }

    private suspend fun day(date: LocalDate): DaySummary = days.getDay(date)!!
    private fun DaySummary.status(goal: GoalId) = goals.single { it.goal == goal }.status
    private fun DaySummary.value(goal: GoalId) = goals.single { it.goal == goal }.value
    private suspend fun bedtimeOf(date: LocalDate) = day(date).status(GoalId.BEDTIME)
    private val RefreshResult.consumed get() = player.freezeEvents.filter { it.kind == FreezeEventKind.CONSUMED }
    private inline fun <reified T : Celebration> RefreshResult.queued() = player.pendingCelebrations.filterIsInstance<T>()

    private suspend fun assertUndecided(result: RefreshResult) {
        assertTrue(day(eve).closed)
        assertEquals(GoalStatus.UNKNOWN, bedtimeOf(eve))
        assertEquals(DayOutcome.IN_PROGRESS, day(eve).outcome)
        assertEquals(eve, result.streak.pendingDay)
        assertEquals(3, result.streak.current)
        assertEquals(1, result.streak.freezeStock)
        assertEquals(emptyList(), result.consumed)
        assertEquals(emptyList(), result.queued<Celebration.StreakLost>())
        assertEquals(emptyList(), result.queued<Celebration.FreezeUsed>())
        assertFalse(result.streak.today.comeback)
        assertTrue(result.mascot.situation != MascotSituation.AFTER_BREAK)
    }

    // --- La règle

    @Test
    fun `une nuit de 2 h 45 à 8 h 20 - 5 h 35 pour aujourd'hui, un coucher raté pour hier`() = runTest {
        refreshAt(eve, "22:00")
        night(morning, "02:45", "08:20")

        val today = refreshAt(morning, "09:00").today

        assertEquals(335.0, today.value(GoalId.SLEEP_DURATION))
        assertEquals(GoalStatus.PENDING, today.status(GoalId.BEDTIME))
        assertEquals(885.0, day(eve).value(GoalId.BEDTIME))
        assertEquals(GoalStatus.MISSED, bedtimeOf(eve))
    }

    @Test
    fun `l'état du jour porte aussi le coucher d'hier, attendu puis connu`() = runTest {
        assertNull(refreshAt(start, "22:00").lastBedtime)
        assertEquals(GoalStatus.UNKNOWN, refreshAt(start.plusDays(1), "00:05").lastBedtime?.status)
        night(start.plusDays(1), "02:45", "08:20")
        val known = refreshAt(start.plusDays(1), "09:00").lastBedtime
        assertEquals(GoalStatus.MISSED to 885.0, known?.run { status to value })
    }

    @Test
    fun `le coucher se compare sur la soirée de la journée, avant comme après minuit`() = runTest {
        suspend fun verdict(bedtime: String, target: String): GoalStatus {
            settings.update { it.copy(targets = it.targets.copy(bedtime = LocalTime.parse(target))) }
            player.update { it.copy(lastClosure = null) }
            days.save(days.getRange(start..morning).map { it.copy(closed = false) })
            night(morning, bedtime, "08:30")
            refreshAt(morning, "09:00")
            return bedtimeOf(eve)
        }

        assertEquals(GoalStatus.MET, verdict("22:50", target = "23:00"))
        assertEquals(GoalStatus.MET, verdict("23:15", target = "23:00"))
        assertEquals(GoalStatus.MISSED, verdict("23:16", target = "23:00"))
        assertEquals(GoalStatus.MISSED, verdict("00:05", target = "23:00"))
        assertEquals(GoalStatus.MET, verdict("00:05", target = "23:50"))
        assertEquals(GoalStatus.MET, verdict("00:20", target = "00:30"))
        assertEquals(GoalStatus.MET, verdict("23:40", target = "00:30"))
        assertEquals(GoalStatus.MISSED, verdict("00:46", target = "00:30"))
    }

    @Test
    fun `pendant la journée, le coucher est à venir - ni raté, ni compté, ni parfaite avant l'heure`() = runTest {
        fiveWithoutNight(eve)
        night(eve, "22:00", "07:00")

        for (time in listOf("08:00", "23:00", "23:59")) {
            val today = refreshAt(eve, time).today
            assertEquals(GoalStatus.PENDING, today.status(GoalId.BEDTIME), time)
            assertEquals(6, today.metCount, time)
        }
        assertEquals(emptyList(), player.get().pendingCelebrations.filterIsInstance<Celebration.DayPerfect>())
    }

    // --- Le verdict attend la nuit

    @Test
    fun `à un objectif du seuil, un coucher à l'heure valide la veille sans qu'aucune perte ait été annoncée`() = runTest {
        val midnight = oneShortAtMidnight()
        assertUndecided(midnight)
        val waiting = refreshAt(morning, "07:00")
        assertUndecided(waiting)

        night(morning, "22:50", "07:30")
        val received = refreshAt(morning, "08:00")

        assertEquals(DayOutcome.VALIDATED, day(eve).outcome)
        assertNull(received.streak.pendingDay)
        assertEquals(4, received.streak.current)
        assertEquals(1, received.streak.freezeStock)
        assertEquals(emptyList(), received.consumed)
        assertEquals(listOf(Celebration.DayValidated(eve, streak = 4)), received.queued<Celebration.DayValidated>())
        assertTrue(Celebration.GoalMet(eve, GoalId.BEDTIME) in received.newCelebrations)
        // Le coucher et la journée validée : 10 + 20, plus la durée de la nuit pour aujourd'hui.
        assertEquals(waiting.totalXp + 40, received.totalXp)
        assertEquals(emptyList(), refreshAt(morning, "08:05").newCelebrations)
    }

    @Test
    fun `même soirée, coucher tardif - le gel n'est consommé qu'à la réception de la nuit`() = runTest {
        val before = oneShortAtMidnight()
        assertUndecided(before)

        night(morning, "02:45", "08:20")
        val received = refreshAt(morning, "09:00")

        assertEquals(DayOutcome.FROZEN, day(eve).outcome)
        assertEquals(3, received.streak.current)
        assertEquals(0, received.streak.freezeStock)
        assertEquals(listOf(FreezeEvent(eve, FreezeEventKind.CONSUMED)), received.consumed)
        assertEquals(listOf(Celebration.FreezeUsed(eve, 3)), received.queued<Celebration.FreezeUsed>())
        assertTrue(received.totalXp >= before.totalXp)
    }

    @Test
    fun `sans gel en stock, la série n'est perdue qu'à la réception de la nuit`() = runTest {
        // Une journée blanche au milieu consomme le gel de départ.
        fiveWithoutNight(start)
        refreshAt(start, "20:00")
        fiveWithoutNight(start.plusDays(2))
        refreshAt(start.plusDays(2), "20:00")
        meet(eve, GoalId.STEPS, GoalId.READING, GoalId.WATER, GoalId.SPORT)
        refreshAt(eve, "23:00")
        val waiting = refreshAt(morning, "00:05")
        assertEquals(0, waiting.streak.freezeStock)
        assertEquals(2, waiting.streak.current)
        assertEquals(emptyList(), waiting.queued<Celebration.StreakLost>())

        night(morning, "00:05", "08:00")
        val received = refreshAt(morning, "09:00")

        assertEquals(DayOutcome.MISSED, day(eve).outcome)
        assertEquals(0, received.streak.current)
        assertEquals(listOf(Celebration.StreakLost(eve, 2)), received.queued<Celebration.StreakLost>())
        assertTrue(received.streak.today.comeback)
    }

    @Test
    fun `à deux objectifs du seuil, le coucher n'y changerait rien - la veille est jugée dès minuit`() = runTest {
        fiveWithoutNight(eve.minusDays(1))
        refreshAt(eve.minusDays(1), "20:00")
        meet(eve, GoalId.STEPS, GoalId.READING, GoalId.WATER)
        refreshAt(eve, "23:00")

        val midnight = refreshAt(morning, "00:05")

        assertEquals(DayOutcome.FROZEN, day(eve).outcome)
        assertNull(midnight.streak.pendingDay)
        assertEquals(1, midnight.queued<Celebration.FreezeUsed>().size)
    }

    @Test
    fun `nuit jamais reçue - le coucher est raté à la clôture du lendemain, et la perte annoncée alors`() = runTest {
        oneShortAtMidnight()
        assertUndecided(refreshAt(morning, "23:50"))

        val after = refreshAt(morning.plusDays(1), "00:05")

        assertEquals(GoalStatus.MISSED, bedtimeOf(eve))
        assertEquals(DayOutcome.FROZEN, day(eve).outcome)
        assertEquals(listOf(eve), after.queued<Celebration.FreezeUsed>().map { it.date })
        // Le lendemain, vide, a perdu la série à son tour.
        assertEquals(DayOutcome.MISSED, day(morning).outcome)
    }

    @Test
    fun `nuit reçue deux jours plus tard - sa durée compte encore, plus son coucher`() = runTest {
        oneShortAtMidnight()
        val dayAfter = morning.plusDays(1)
        refreshAt(dayAfter, "00:05")
        val judged = day(eve)

        night(morning, "22:50", "07:30")
        refreshAt(dayAfter, "09:00")

        assertEquals(judged, day(eve))
        assertEquals(GoalStatus.MET, day(morning).status(GoalId.SLEEP_DURATION))
    }

    @Test
    fun `nuit trouvée au premier rafraîchissement après une absence - la veille est validée et fêtée`() = runTest {
        oneShortAtMidnight()
        night(morning, "22:50", "07:30")

        val back = refreshAt(morning.plusDays(3), "10:00")

        assertEquals(DayOutcome.VALIDATED, day(eve).outcome)
        assertEquals(listOf(Celebration.DayValidated(eve, 4)), back.queued<Celebration.DayValidated>())
        assertEquals(listOf(DayOutcome.FROZEN, DayOutcome.MISSED), listOf(day(morning), day(morning.plusDays(1))).map { it.outcome })
    }

    @Test
    fun `aujourd'hui validée avant la nuit d'hier - la série et sa fête attendent, l'XP non`() = runTest {
        oneShortAtMidnight()
        val before = refreshAt(morning, "12:00")
        fiveWithoutNight(morning)

        val validated = refreshAt(morning, "18:00")
        assertUndecided(validated)
        assertEquals(emptyList(), validated.queued<Celebration.DayValidated>())
        assertTrue(validated.totalXp > before.totalXp)

        night(morning, "22:50", "07:30")
        val received = refreshAt(morning, "19:00")
        assertEquals(5, received.streak.current)
        assertEquals(
            listOf(Celebration.DayValidated(eve, 4), Celebration.DayValidated(morning, 5)),
            received.queued<Celebration.DayValidated>(),
        )
    }

    @Test
    fun `un palier et un gel franchis par la veille se fêtent, même si la série avance de deux jours d'un coup`() = runTest {
        // Série de 6 avant J : le palier de 7 est celui de J, puis aujourd'hui porte la série à 8.
        settings.update { it.copy(startDate = eve.minusDays(6)) }
        for (ago in 6L downTo 1L) {
            fiveWithoutNight(eve.minusDays(ago))
            refreshAt(eve.minusDays(ago), "20:00")
        }
        meet(eve, GoalId.STEPS, GoalId.READING, GoalId.WATER, GoalId.SPORT)
        refreshAt(eve, "23:00")
        seeAll()
        fiveWithoutNight(morning)
        val waiting = refreshAt(morning, "18:00")
        assertEquals(6, waiting.streak.current)
        assertEquals(6, waiting.streak.best)
        assertEquals(emptyList(), waiting.queued<Celebration.StreakMilestone>())
        assertEquals(emptyList(), waiting.queued<Celebration.FreezeEarned>())
        assertTrue(BadgeId.STREAK_7 !in waiting.badges.earned.map { it.badge })

        night(morning, "22:50", "07:30")
        val received = refreshAt(morning, "19:00")

        assertEquals(8, received.streak.current)
        assertEquals(2, received.streak.freezeStock)
        assertEquals(listOf(Celebration.StreakMilestone(eve, 7)), received.queued<Celebration.StreakMilestone>())
        assertEquals(listOf(Celebration.FreezeEarned(eve)), received.queued<Celebration.FreezeEarned>())
        assertTrue(BadgeId.STREAK_7 in received.badges.earned.map { it.badge })
    }

    // --- Journée parfaite

    @Test
    fun `une journée parfaite s'acquiert le lendemain matin - un coffre et une célébration, une seule fois`() = runTest {
        fiveWithoutNight(eve)
        night(eve, "22:00", "07:00")
        refreshAt(eve, "22:00")
        val midnight = refreshAt(morning, "00:05")
        assertEquals(DayOutcome.VALIDATED, day(eve).outcome)
        assertEquals(emptyList(), midnight.player.chests)
        assertEquals(emptyList(), midnight.queued<Celebration.DayPerfect>())

        night(morning, "22:50", "07:30")
        val received = refreshAt(morning, "08:00")

        assertEquals(DayOutcome.PERFECT, day(eve).outcome)
        assertEquals(listOf(Chest(eve)), received.player.chests)
        assertEquals(listOf(Celebration.DayPerfect(eve)), received.newCelebrations.filterIsInstance<Celebration.DayPerfect>())
        assertEquals(listOf(Celebration.ChestAvailable(eve)), received.newCelebrations.filterIsInstance<Celebration.ChestAvailable>())
        // La journée validée a été fêtée la veille.
        assertEquals(emptyList(), received.newCelebrations.filterIsInstance<Celebration.DayValidated>())
        seeAll()

        for (time in listOf("08:05", "20:00")) assertEquals(emptyList(), refreshAt(morning, time).newCelebrations, time)
        val dayAfter = refreshAt(morning.plusDays(1), "00:05")
        assertEquals(listOf(Chest(eve)), dayAfter.player.chests)
        assertEquals(emptyList(), dayAfter.newCelebrations.filterIsInstance<Celebration.DayPerfect>())
    }

    // --- Cas limites

    @Test
    fun `premier jour - la nuit d'avant donne sa durée, son coucher n'a pas de journée`() = runTest {
        night(start, "22:00", "07:00")

        val first = refreshAt(start, "09:00")

        assertEquals(GoalStatus.MET, first.today.status(GoalId.SLEEP_DURATION))
        assertEquals(GoalStatus.PENDING, first.today.status(GoalId.BEDTIME))
        assertEquals(listOf(start), days.getRange(start.minusDays(5)..start).map { it.date })
        assertEquals(10, first.totalXp)
    }

    @Test
    fun `une nuit saisie à la main tranche le verdict d'hier, et se corrige toute la journée`() = runTest {
        oneShortAtMidnight()
        clock.set(morning.atTime(9, 0))

        nights.saveNight(sleepMinutes = 500, bedtime = LocalTime.of(22, 50))
        assertEquals(DayOutcome.VALIDATED, day(eve).outcome)

        nights.saveNight(sleepMinutes = 300, bedtime = LocalTime.of(1, 0))
        assertEquals(DayOutcome.FROZEN, day(eve).outcome)

        nights.clearCorrection()
        assertEquals(DayOutcome.IN_PROGRESS, day(eve).outcome)
        assertEquals(GoalStatus.UNKNOWN, bedtimeOf(eve))
    }

    @Test
    fun `une journée en pause n'attend rien pour la série, mais son coucher rapporte son XP`() = runTest {
        settings.update { it.copy(pause = PausePeriod(eve, until = eve)) }
        meet(eve, GoalId.STEPS, GoalId.READING, GoalId.WATER, GoalId.SPORT)
        refreshAt(eve, "23:00")
        val midnight = refreshAt(morning, "00:05")
        assertEquals(DayOutcome.PAUSED, day(eve).outcome)
        assertNull(midnight.streak.pendingDay)
        val before = day(eve).xp

        night(morning, "22:50", "07:30")
        refreshAt(morning, "08:00")

        assertEquals(DayOutcome.PAUSED, day(eve).outcome)
        assertTrue(day(eve).xp > before)
    }

    @Test
    fun `désactiver le coucher ou changer l'heure visée le lendemain ne touche pas à la veille`() = runTest {
        oneShortAtMidnight()
        settings.update {
            it.copy(enabledGoals = it.enabledGoals - GoalId.BEDTIME, targets = it.targets.copy(bedtime = LocalTime.of(21, 0)))
        }
        night(morning, "22:50", "07:30")

        val received = refreshAt(morning, "08:00")

        assertEquals(DayOutcome.VALIDATED, day(eve).outcome)
        assertTrue(received.today.goals.none { it.goal == GoalId.BEDTIME })
    }

    @Test
    fun `activer le coucher en cours de journée le fait compter dès ce soir`() = runTest {
        settings.update { it.copy(enabledGoals = it.enabledGoals - GoalId.BEDTIME) }
        refreshAt(eve.minusDays(1), "20:00")
        refreshAt(eve, "10:00")
        settings.update { it.copy(enabledGoals = it.enabledGoals + GoalId.BEDTIME) }
        assertEquals(GoalStatus.PENDING, refreshAt(eve, "15:00").today.status(GoalId.BEDTIME))

        night(morning, "22:50", "07:30")
        refreshAt(morning, "08:00")

        assertEquals(GoalStatus.MET, bedtimeOf(eve))
        assertTrue(day(eve.minusDays(1)).goals.none { it.goal == GoalId.BEDTIME })
    }

    @Test
    fun `la série du coucher et Couche-tôt comptent les couchers de chaque journée`() = runTest {
        for (offset in 0L..5L) {
            val date = start.plusDays(offset)
            // La nuit d'avant le premier jour ne compte pas.
            night(date, "22:30", "07:00")
            refreshAt(date, "09:00")
        }
        val fifth = start.plusDays(4)
        assertEquals(5, refresh().streak.goals.getValue(GoalId.BEDTIME).current)
        assertEquals(fifth, player.get().badges.single { it.badge == BadgeId.EARLY_BIRD }.date)

        // Un coucher pas encore connu ne casse pas la série de l'objectif.
        val waiting = refreshAt(start.plusDays(6), "00:05").streak.goals.getValue(GoalId.BEDTIME)
        assertEquals(5, waiting.current)
        assertEquals(1f, waiting.successRate)
    }

    @Test
    fun `l'XP ne baisse à aucun moment de l'attente`() = runTest {
        var last = oneShortAtMidnight().totalXp
        suspend fun check(date: LocalDate, time: String) {
            val now = refreshAt(date, time).totalXp
            assertTrue(now >= last, "$date $time : $last puis $now")
            last = now
        }
        check(morning, "07:00")
        fiveWithoutNight(morning)
        check(morning, "18:00")
        night(morning, "02:45", "08:20")
        check(morning, "19:00")
        check(morning.plusDays(1), "00:05")
        check(morning.plusDays(2), "00:05")
    }

    @Test
    fun `données déjà au nouveau format - rien n'est compensé`() = runTest {
        refreshAt(start, "12:00")
        val state: PlayerState = player.get()
        assertEquals(start, state.bedtimeShiftedOn)
        assertEquals(emptyList(), state.xpBonuses)
        assertEquals(listOf(FreezeEventKind.INITIAL), state.freezeEvents.map { it.kind })
    }
}
