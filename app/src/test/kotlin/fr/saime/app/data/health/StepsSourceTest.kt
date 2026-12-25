package fr.saime.app.data.health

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
import java.time.LocalDate
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.junit.Test

class StepsSourceTest {
    private val health = FakeHealthConnect()
    private val entries = InMemoryEntryRepository()
    private val source = StepsSource(health.connect, entries)

    private val today = LocalDate.of(2026, 12, 25)
    private val yesterday = today.minusDays(1)

    private suspend fun refresh() = source.refresh(listOf(yesterday, today))

    private suspend fun status(date: LocalDate): GoalStatus =
        DayEvaluator.evaluate(Settings(), entries.getDay(date), SportStepType.REST, closed = false)
            .goals.single { it.goal == GoalId.STEPS }.status

    @Test
    fun `le total du jour devient une entrée, avec l'heure de la dernière donnée`() = runTest {
        health.addSteps(1_200, "2026-12-25T09:00", "2026-12-25T09:29")
        health.addSteps(800, "2026-12-25T10:30", "2026-12-25T10:59")

        assertEquals(SourceResult.Success(1), refresh())

        val expected = Entry(
            goal = GoalId.STEPS,
            date = today,
            at = instant("2026-12-25T10:59"),
            value = 2_000.0,
            source = EntrySource.HEALTH_CONNECT,
            key = "day",
            meta = mapOf("lastDataAt" to "2026-12-25T09:59:00Z"),
        )
        assertEquals(listOf(expected), entries.getDay(today).map { it.copy(id = 0) })
        assertEquals(GoalStatus.PENDING, status(today))
    }

    @Test
    fun `une tranche reçue avant sa fin compte en entier, mais date de sa réception`() = runTest {
        health.addSteps(500, "2026-12-25T23:30", "2026-12-25T23:59", receivedAt = "2026-12-25T23:40")

        refresh()

        val entry = entries.getDay(today).single()
        assertEquals(500.0, entry.value)
        assertEquals(instant("2026-12-25T23:40"), entry.at)
    }

    @Test
    fun `une donnée reçue en retard date de sa mesure`() = runTest {
        health.addSteps(500, "2026-12-25T09:00", "2026-12-25T09:29", receivedAt = "2026-12-25T18:00")

        refresh()

        assertEquals(instant("2026-12-25T09:29"), entries.getDay(today).single().at)
    }

    @Test
    fun `les pas comptés par le téléphone sont ignorés`() = runTest {
        health.addSteps(1_000, "2026-12-25T09:00", "2026-12-25T09:29")
        health.addSteps(900, "2026-12-25T09:00", "2026-12-25T11:00", app = FakeHealthConnect.PHONE)
        health.addSteps(700, "2026-12-24T09:00", "2026-12-24T11:00", app = FakeHealthConnect.PHONE)

        assertEquals(SourceResult.Success(1), refresh())

        assertEquals(listOf(1_000.0), entries.getRange(yesterday..today).map { it.value })
    }

    @Test
    fun `chaque jour a son total, et un jour non demandé n'est pas écrit`() = runTest {
        health.addSteps(100, "2026-12-22T12:00", "2026-12-22T12:29")
        health.addSteps(300, "2026-12-23T12:00", "2026-12-23T12:29")
        health.addSteps(11_000, "2026-12-24T23:30", "2026-12-24T23:59")
        health.addSteps(50, "2026-12-25T00:00", "2026-12-25T00:29")

        assertEquals(SourceResult.Success(3), source.refresh(listOf(today.minusDays(3), yesterday, today)))

        assertEquals(
            mapOf(today.minusDays(3) to 100.0, yesterday to 11_000.0, today to 50.0),
            entries.getRange(today.minusDays(5)..today).associate { it.date to it.value },
        )
    }

    @Test
    fun `sans donnée, rien n'est écrit et l'objectif reste inconnu`() = runTest {
        assertEquals(SourceResult.Success(0), refresh())

        assertEquals(emptyList(), entries.getRange(yesterday..today))
        assertEquals(GoalStatus.UNKNOWN, status(today))
    }

    @Test
    fun `relire remplace l'entrée du jour, sans toucher à une saisie`() = runTest {
        val manual = Entry(0, GoalId.STEPS, today, instant("2026-12-25T08:00"), 42.0, EntrySource.MANUAL, "day")
        entries.put(manual)
        health.addSteps(1_000, "2026-12-25T09:00", "2026-12-25T09:29")
        refresh()
        health.addSteps(500, "2026-12-25T10:00", "2026-12-25T10:29")
        refresh()

        assertEquals(listOf(42.0, 1_500.0), entries.getDay(today).map { it.value })
    }

    @Test
    fun `une mesure effacée de Health Connect disparaît aussi`() = runTest {
        health.addSteps(1_000, "2026-12-25T09:00", "2026-12-25T09:29")
        refresh()
        health.steps.clear()

        assertEquals(SourceResult.Success(0), refresh())
        assertEquals(emptyList(), entries.getDay(today))
    }

    @Test
    fun `autorisation refusée, la source est indisponible`() = runTest {
        assertTrue(source.isAvailable())

        health.granted -= HealthReadPermission.STEPS
        assertFalse(source.isAvailable())
    }

    @Test
    fun `sans Health Connect, la source est indisponible`() = runTest {
        for (availability in listOf(HealthAvailability.UNAVAILABLE, HealthAvailability.UPDATE_REQUIRED)) {
            health.availability = availability
            assertFalse(source.isAvailable())
            assertEquals(HealthReadPermission.entries.toSet(), health.connect.access().missing)
        }
    }

    @Test
    fun `lecture refusée par le système, la source est indisponible et la dernière mesure gardée`() = runTest {
        health.addSteps(1_000, "2026-12-25T09:00", "2026-12-25T09:29")
        refresh()
        health.failure = SecurityException("READ_STEPS")

        assertEquals(SourceResult.Unavailable, refresh())
        assertEquals(1_000.0, entries.getDay(today).single().value)
    }

    @Test
    fun `un échec de lecture est signalé sans rien effacer`() = runTest {
        health.addSteps(1_000, "2026-12-25T09:00", "2026-12-25T09:29")
        refresh()
        health.failure = IllegalStateException("quota dépassé")

        assertContains(assertIs<SourceResult.Failure>(refresh()).message, "quota dépassé")
        assertEquals(1_000.0, entries.getDay(today).single().value)
    }

    @Test
    fun `des pas que Santé Connect n'additionne pas sont signalés`() = runTest {
        health.addSteps(1_000, "2026-12-25T09:00", "2026-12-25T09:29")
        health.aggregated = emptySet()

        assertContains(assertIs<SourceResult.Failure>(refresh()).message, "source d'activité")
        assertEquals(emptyList(), entries.getDay(today))
    }

    @Test
    fun `aucun jour demandé, aucune lecture`() = runTest {
        assertEquals(SourceResult.Success(0), source.refresh(emptyList()))
        assertEquals(0, health.reads)
    }
}
