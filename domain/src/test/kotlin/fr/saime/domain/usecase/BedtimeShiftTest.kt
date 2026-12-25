package fr.saime.domain.usecase

import fr.saime.domain.backup.AppData
import fr.saime.domain.backup.Backup
import fr.saime.domain.backup.BackupFormat
import fr.saime.domain.backup.BackupReading
import fr.saime.domain.backup.ReleasedExports
import fr.saime.domain.engine.streak.StreakEngine
import fr.saime.domain.engine.xp.XpEngine
import fr.saime.domain.model.Celebration
import fr.saime.domain.model.Chest
import fr.saime.domain.model.DayOutcome
import fr.saime.domain.model.DaySummary
import fr.saime.domain.model.EntrySource
import fr.saime.domain.model.FreezeEventKind
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalProgress
import fr.saime.domain.model.GoalStatus
import fr.saime.domain.model.XpBonusReason
import fr.saime.domain.repo.DayRepository
import fr.saime.domain.repo.InMemoryDayRepository
import fr.saime.domain.repo.InMemoryEntryRepository
import fr.saime.domain.repo.InMemoryPlayerRepository
import fr.saime.domain.repo.InMemorySettingsRepository
import fr.saime.domain.time.FixedClock
import java.io.IOException
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

/** Des données d'avant le changement de règle : le coucher y comptait pour le jour du réveil. */
class BedtimeShiftTest {
    private val epoch = LocalDate.ofEpochDay(0)

    private fun export(version: String): Backup =
        assertIs<BackupReading.Readable>(BackupFormat.decode(ReleasedExports.read(version))).backup

    private inner class App(val data: AppData, val clock: FixedClock) {
        val days = InMemoryDayRepository()
        val entries = InMemoryEntryRepository()
        val player = InMemoryPlayerRepository(data.player)
        val settings = InMemorySettingsRepository(data.settings)
        val refresh = refresh(days)
        val today: LocalDate = clock.today()

        fun refresh(days: DayRepository) = RefreshDay(clock, settings, entries, days, player, emptySet(), emptySet())

        suspend fun load() = apply {
            days.save(data.days)
            entries.putAll(data.entries)
        }

        suspend fun all() = days.getRange(epoch..today)
    }

    private suspend fun app(version: String, edit: (AppData) -> AppData = { it }): App {
        val backup = export(version)
        return App(edit(backup.data), FixedClock(backup.exportedAt)).load()
    }

    private val AppData.xp get() = XpEngine.totalXp(days, player.xpBonuses)
    private val AppData.freezes get() = StreakEngine.replayRecorded(days, player.freezeEvents).freezeStock

    private fun DaySummary.bedtime(): GoalProgress? = goals.find { it.goal == GoalId.BEDTIME }

    private fun assertNothingLost(before: AppData, after: RefreshResult) {
        assertTrue(after.totalXp >= before.xp, "XP : ${before.xp} puis ${after.totalXp}")
        assertTrue(after.level.level >= XpEngine.levelProgress(before.xp).level)
        assertTrue(after.badges.earned.map { it.badge }.containsAll(before.player.badges.map { it.badge }))
        assertTrue(after.streak.freezeStock >= before.freezes, "gels : ${before.freezes} puis ${after.streak.freezeStock}")
        assertTrue(after.player.chests.map { it.earnedOn }.containsAll(before.player.chests.map { it.earnedOn }))
        assertTrue(after.player.xpBonuses.containsAll(before.player.xpBonuses))
    }

    @Test
    fun `les exports publiés sont rejugés - rien de ce qui est acquis ne baisse`() = runTest {
        for (version in ReleasedExports.versions) {
            val app = app(version)

            val after = app.refresh()

            assertNothingLost(app.data, after)
            assertEquals(app.today, after.player.bedtimeShiftedOn, version)
            assertNotEquals(app.data.days.map { it.bedtime()?.value }, app.all().map { it.bedtime()?.value })
        }
    }

    @Test
    fun `chaque coucher passé est celui de la nuit suivante, le reste ne change pas`() = runTest {
        val app = app("0.2.0")
        app.refresh()

        val nights = app.data.entries.filter { it.goal == GoalId.BEDTIME }.associateBy { it.date }
        val before = app.data.days.associateBy { it.date }
        for (day in app.all().filter { it.closed && it.bedtime() != null }) {
            val next = nights[day.date.plusDays(1)]
            assertEquals(next?.value ?: 0.0, day.bedtime()?.value, "${day.date}")
            val old = before.getValue(day.date)
            assertEquals(old.goals.filter { it.goal != GoalId.BEDTIME }, day.goals.filter { it.goal != GoalId.BEDTIME })
            assertEquals(day.goals.count { it.status == GoalStatus.MET }, day.metCount)
        }
    }

    @Test
    fun `le rejeu n'a lieu qu'une fois, et rien ne baisse les jours suivants`() = runTest {
        val app = app("0.2.0")
        val first = app.refresh()
        val days = app.all()

        val second = app.refresh()
        assertEquals(emptyList(), second.newCelebrations)
        assertEquals(first.player, second.player)
        assertEquals(days, app.all())

        app.clock.set(app.today.plusDays(1).atTime(0, 5))
        val tomorrow = app.refresh()
        assertTrue(tomorrow.totalXp >= first.totalXp)
        assertTrue(tomorrow.player.chests.containsAll(first.player.chests))
        assertEquals(first.player.bedtimeShiftedOn, tomorrow.player.bedtimeShiftedOn)
    }

    /** Le pire cas : aucune nuit enregistrée, donc aucun coucher à retrouver pour la veille. */
    private fun harsh(data: AppData): AppData = data.copy(
        entries = data.entries.filterNot { it.goal == GoalId.BEDTIME && it.source != EntrySource.MANUAL },
    )

    @Test
    fun `même si tous les couchers passés deviennent ratés, XP, badges, coffres et gels restent`() = runTest {
        for (version in ReleasedExports.versions) {
            val app = app(version, ::harsh)

            val after = app.refresh()

            assertTrue(app.data.days.any { it.bedtime()?.status == GoalStatus.MET })
            assertTrue(app.all().none { it.bedtime()?.status == GoalStatus.MET })
            assertNothingLost(app.data, after)
            assertEquals(app.data.xp, after.totalXp, "compensé au plus juste")
            assertEquals(1, after.player.xpBonuses.count { it.reason == XpBonusReason.RULE_CHANGE })

            val again = app.refresh()
            assertEquals(after.totalXp, again.totalXp)
            assertEquals(after.streak.freezeStock, again.streak.freezeStock)
            assertNothingLost(app.data, again)
        }
    }

    @Test
    fun `un gel que le rejeu consomme est rendu`() = runTest {
        // Une première journée solide, puis trois validées de justesse grâce au coucher du matin même.
        val app = app("0.2.0") { data ->
            val from = data.days.last().date.minusDays(4)
            fun day(index: Long): DaySummary {
                val base = data.days.last { it.closed && it.bedtime() != null && !it.paused }
                val met = setOf(GoalId.STEPS, GoalId.READING, GoalId.WATER, GoalId.SPORT, GoalId.BEDTIME) +
                    if (index == 0L) setOf(GoalId.SLEEP_DURATION) else emptySet()
                val goals = base.goals.map {
                    it.copy(status = if (it.goal in met) GoalStatus.MET else GoalStatus.MISSED, halfDone = false)
                }
                return base.copy(
                    date = from.plusDays(index), goals = goals, metCount = met.size, threshold = 5,
                    outcome = DayOutcome.VALIDATED, xp = 20 + 10 * met.size,
                )
            }
            harsh(data).copy(
                settings = data.settings.copy(startDate = from, pause = null),
                days = List(4) { day(it.toLong()) } + data.days.last(),
                player = data.player.copy(freezeEvents = emptyList(), lastClosure = null, pendingCelebrations = emptyList()),
            )
        }
        assertEquals(1, app.data.freezes)

        val after = app.refresh()

        assertEquals(1, after.streak.freezeStock)
        assertEquals(1, after.player.freezeEvents.count { it.kind == FreezeEventKind.RULE_CHANGE })
        assertEquals(after.player.freezeEvents, app.refresh().player.freezeEvents)
        assertNothingLost(app.data, after)
    }

    @Test
    fun `un coffre fermé gagné sous l'ancienne règle reste à ouvrir`() = runTest {
        val app = app("0.2.0", ::harsh)
        val yesterday = app.today.minusDays(1)
        app.player.update { it.copy(chests = it.chests + Chest(yesterday)) }

        repeat(2) { assertTrue(Chest(yesterday) in app.refresh().player.chests) }
    }

    @Test
    fun `aucune perte ancienne n'est annoncée`() = runTest {
        val app = app("0.2.0", ::harsh)

        val new = app.refresh().newCelebrations

        val bad = new.filter { it is Celebration.StreakLost || it is Celebration.FreezeUsed }
        assertTrue(bad.all { it.date == app.today.minusDays(1) }, "$bad")
        assertTrue(new.filterIsInstance<Celebration.DayValidated>().all { it.date >= app.today.minusDays(1) })
    }

    @Test
    fun `interrompu avant l'écriture des journées, le rejeu recommence sans rien perdre`() = runTest {
        val app = app("0.2.0", ::harsh)
        val broken = object : DayRepository by app.days {
            override suspend fun save(days: List<DaySummary>) = throw IOException("disque plein")
        }
        assertFailsWith<IOException> { app.refresh(broken)() }
        assertEquals(null, app.player.get().bedtimeShiftedOn)

        assertNothingLost(app.data, app.refresh())
        assertTrue(app.all().none { it.bedtime()?.status == GoalStatus.MET })
    }
}
