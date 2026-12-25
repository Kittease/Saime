package fr.saime.app.data.health

import androidx.health.connect.client.records.SleepSessionRecord
import fr.saime.app.data.health.FakeHealthConnect.Companion.instant
import fr.saime.domain.engine.day.DayEvaluator
import fr.saime.domain.model.Entry
import fr.saime.domain.model.EntrySource
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalStatus
import fr.saime.domain.model.Settings
import fr.saime.domain.model.SportStepType
import fr.saime.domain.repo.InMemoryEntryRepository
import fr.saime.domain.source.SourceResult
import fr.saime.domain.time.FixedClock
import java.time.LocalDate
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.junit.Test

class SleepSourceTest {
    private val health = FakeHealthConnect()
    private val entries = InMemoryEntryRepository()
    private val source = SleepSource(health.connect, entries, FixedClock("2026-12-25T12:00"))

    private val today = LocalDate.of(2026, 12, 25)
    private val yesterday = today.minusDays(1)

    private suspend fun refresh() = source.refresh(listOf(yesterday, today))

    private suspend fun value(goal: GoalId, date: LocalDate = today): Double? =
        entries.getDay(date).singleOrNull { it.goal == goal }?.value

    private suspend fun statuses(): Set<GoalStatus> =
        DayEvaluator.evaluate(Settings(), entries.getDay(today), SportStepType.REST, closed = false)
            .goals.filter { it.goal == GoalId.SLEEP_DURATION || it.goal == GoalId.BEDTIME }
            .mapTo(mutableSetOf()) { it.status }

    @Test
    fun `la nuit du 24 au 25 donne la durée et le coucher du 25`() = runTest {
        health.addSleep("2026-12-24T22:50", "2026-12-25T06:40")

        assertEquals(SourceResult.Success(2), refresh())

        val duration = Entry(
            goal = GoalId.SLEEP_DURATION,
            date = today,
            at = instant("2026-12-25T06:40"),
            value = 470.0,
            source = EntrySource.HEALTH_CONNECT,
            key = "night",
            meta = mapOf("start" to "2026-12-24T21:50:00Z", "end" to "2026-12-25T05:40:00Z"),
        )
        val bedtime = Entry(
            goal = GoalId.BEDTIME,
            date = today,
            at = instant("2026-12-24T22:50"),
            value = 650.0,
            source = EntrySource.HEALTH_CONNECT,
            key = "night",
        )
        assertEquals(setOf(duration, bedtime), entries.getRange(yesterday..today).map { it.copy(id = 0) }.toSet())
        assertEquals(setOf(GoalStatus.MET), statuses())
    }

    @Test
    fun `les phases d'éveil ne comptent pas comme du sommeil`() = runTest {
        val awakeStages = listOf(
            SleepSessionRecord.STAGE_TYPE_AWAKE,
            SleepSessionRecord.STAGE_TYPE_AWAKE_IN_BED,
            SleepSessionRecord.STAGE_TYPE_OUT_OF_BED,
        )
        for (stage in awakeStages) {
            health.sleep.clear()
            health.addSleep(
                "2026-12-24T23:00",
                "2026-12-25T07:00",
                "2026-12-25T02:00" to "2026-12-25T02:15",
                "2026-12-25T05:00" to "2026-12-25T05:10",
                awakeStage = stage,
            )

            refresh()

            assertEquals(455.0, value(GoalId.SLEEP_DURATION), "phase $stage")
            assertEquals(660.0, value(GoalId.BEDTIME), "phase $stage")
        }
    }

    @Test
    fun `deux sessions séparées de 20 min font une seule nuit`() = runTest {
        health.addSleep("2026-12-24T22:30", "2026-12-24T23:50")
        health.addSleep("2026-12-25T00:10", "2026-12-25T06:30")

        assertEquals(SourceResult.Success(2), refresh())

        assertEquals(460.0, value(GoalId.SLEEP_DURATION))
        assertEquals(630.0, value(GoalId.BEDTIME))
    }

    @Test
    fun `une sieste de 14 h est ignorée`() = runTest {
        health.addSleep("2026-12-25T14:00", "2026-12-25T15:30")
        assertEquals(SourceResult.Success(0), refresh())
        assertEquals(setOf(GoalStatus.UNKNOWN, GoalStatus.PENDING), statuses())

        health.addSleep("2026-12-24T23:00", "2026-12-25T07:00")
        refresh()
        assertEquals(480.0, value(GoalId.SLEEP_DURATION))
    }

    @Test
    fun `un coucher après minuit compte pour le jour du réveil`() = runTest {
        health.addSleep("2026-12-25T00:30", "2026-12-25T08:00")

        refresh()

        assertEquals(750.0, value(GoalId.BEDTIME))
        assertEquals(450.0, value(GoalId.SLEEP_DURATION))
    }

    @Test
    fun `sans session, rien n'est écrit et les objectifs restent inconnus`() = runTest {
        assertEquals(SourceResult.Success(0), refresh())

        assertEquals(emptyList(), entries.getRange(yesterday..today))
        assertEquals(setOf(GoalStatus.UNKNOWN, GoalStatus.PENDING), statuses())
    }

    @Test
    fun `chaque jour demandé a sa nuit, et elle seule`() = runTest {
        health.addSleep("2026-12-22T23:00", "2026-12-23T06:00")
        health.addSleep("2026-12-23T23:00", "2026-12-24T07:00")
        health.addSleep("2026-12-24T23:00", "2026-12-25T08:00")

        assertEquals(SourceResult.Success(4), refresh())

        assertEquals(null, value(GoalId.SLEEP_DURATION, today.minusDays(2)))
        assertEquals(480.0, value(GoalId.SLEEP_DURATION, yesterday))
        assertEquals(540.0, value(GoalId.SLEEP_DURATION))
    }

    @Test
    fun `les nuits d'une autre application sont ignorées`() = runTest {
        health.addSleep("2026-12-24T23:00", "2026-12-25T07:00", app = FakeHealthConnect.PHONE)

        assertEquals(SourceResult.Success(0), refresh())
    }

    @Test
    fun `une nuit complétée ou effacée plus tard est remplacée, sans toucher à une saisie`() = runTest {
        val manual = Entry(0, GoalId.BEDTIME, today, instant("2026-12-25T09:00"), 600.0, EntrySource.MANUAL, "night")
        entries.put(manual)
        suspend fun fromWatch() = entries.getDay(today).filter { it.source == EntrySource.HEALTH_CONNECT }

        health.addSleep("2026-12-24T23:00", "2026-12-25T03:00")
        refresh()
        health.addSleep("2026-12-25T03:20", "2026-12-25T07:00")
        refresh()
        assertEquals(setOf(660.0, 460.0), fromWatch().map { it.value }.toSet())

        health.sleep.clear()
        refresh()
        assertEquals(emptyList(), fromWatch())
        assertEquals(600.0, value(GoalId.BEDTIME))
    }

    @Test
    fun `sans autorisation, la source est indisponible et n'écrit rien`() = runTest {
        assertTrue(source.isAvailable())

        health.granted -= HealthReadPermission.SLEEP
        health.failure = SecurityException("READ_SLEEP")

        assertFalse(source.isAvailable())
        assertEquals(SourceResult.Unavailable, refresh())
        assertEquals(setOf(GoalStatus.UNKNOWN, GoalStatus.PENDING), statuses())
    }

    @Test
    fun `un échec de lecture est signalé sans rien effacer`() = runTest {
        health.addSleep("2026-12-24T23:00", "2026-12-25T07:00")
        refresh()
        health.failure = IllegalStateException("quota dépassé")

        assertContains(assertIs<SourceResult.Failure>(refresh()).message, "quota dépassé")
        assertEquals(480.0, value(GoalId.SLEEP_DURATION))
    }

    @Test
    fun `aucun jour demandé, aucune lecture`() = runTest {
        assertEquals(SourceResult.Success(0), source.refresh(emptyList()))
        assertEquals(0, health.reads)
    }
}
