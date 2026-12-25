package fr.saime.domain.repo

import app.cash.turbine.test
import fr.saime.domain.model.Celebration
import fr.saime.domain.model.DayOutcome
import fr.saime.domain.model.DaySummary
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.NotificationKind
import fr.saime.domain.model.NotificationLogEntry
import fr.saime.domain.model.PlayerState
import fr.saime.domain.model.SportStepType
import fr.saime.domain.model.Suggestion
import fr.saime.domain.model.SuggestionStatus
import java.time.Instant
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext

class InMemoryRepositoriesTest {
    private val day = LocalDate.of(2026, 12, 25)
    private val noon = Instant.parse("2026-12-25T11:00:00Z")

    private fun summary(date: LocalDate, closed: Boolean = true, xp: Int = 0) = DaySummary(
        date = date,
        goals = emptyList(),
        metCount = 0,
        activeCount = 0,
        threshold = 0,
        closed = closed,
        paused = false,
        outcome = if (closed) DayOutcome.MISSED else DayOutcome.IN_PROGRESS,
        xp = xp,
    )

    @Test
    fun `des mises à jour simultanées des réglages ne se perdent pas`() = runTest {
        val repository = InMemorySettingsRepository()

        withContext(Dispatchers.Default) {
            repeat(100) { launch { repository.update { it.copy(glassSizeMl = it.glassSizeMl + 1) } } }
        }

        assertEquals(350, repository.get().glassSizeMl)
    }

    @Test
    fun `une journée réécrite remplace la précédente et les périodes sont chronologiques`() = runTest {
        val repository = InMemoryDayRepository()

        repository.save(listOf(summary(day), summary(day.minusDays(1))))
        repository.save(listOf(summary(day, xp = 40)))

        assertEquals(
            listOf(summary(day.minusDays(1)), summary(day, xp = 40)),
            repository.getRange(day.minusDays(7)..day),
        )
        assertEquals(40, repository.observeDay(day).first()?.xp)
        assertNull(repository.getDay(day.plusDays(1)))
    }

    @Test
    fun `lastClosedDate ignore la journée en cours`() = runTest {
        val repository = InMemoryDayRepository()
        assertNull(repository.lastClosedDate())

        repository.save(listOf(summary(day, closed = false), summary(day.minusDays(1)), summary(day.minusDays(2))))

        assertEquals(day.minusDays(1), repository.lastClosedDate())
    }

    @Test
    fun `une célébration n'est mise en file qu'une fois, même après avoir été vue`() = runTest {
        val repository = InMemoryPlayerRepository()
        val water = Celebration.GoalMet(day, GoalId.WATER)
        val validated = Celebration.DayValidated(day, streak = 3)

        assertEquals(listOf(water), repository.enqueueCelebrations(listOf(water, water)))
        assertEquals(listOf(validated), repository.enqueueCelebrations(listOf(water, validated)))
        assertEquals(listOf(water, validated), repository.get().pendingCelebrations)

        repository.markCelebrationSeen(water.key)

        assertEquals(emptyList(), repository.enqueueCelebrations(listOf(water)))
        assertEquals(listOf(validated), repository.get().pendingCelebrations)
    }

    @Test
    fun `update ne touche pas à la file des célébrations`() = runTest {
        val repository = InMemoryPlayerRepository()
        repository.enqueueCelebrations(listOf(Celebration.DayPerfect(day)))

        val updated = repository.update { PlayerState(sportPosition = 2) }

        assertEquals(PlayerState(sportPosition = 2, pendingCelebrations = listOf(Celebration.DayPerfect(day))), updated)
        assertEquals(updated, repository.get())
    }

    @Test
    fun `une suggestion se traite une seule fois et ne revient pas`() = runTest {
        val repository = InMemorySuggestionRepository()
        val run = Suggestion("hc-1", day, noon, 32, SportStepType.CARDIO, "course")

        repository.observePending(since = day).test {
            assertEquals(emptyList(), awaitItem())
            assertTrue(repository.addIfNew(run))
            assertEquals(listOf(run), awaitItem())

            assertTrue(repository.resolve(run.id, SuggestionStatus.DISMISSED))
            assertEquals(emptyList(), awaitItem())

            assertFalse(repository.resolve(run.id, SuggestionStatus.ACCEPTED))
            assertFalse(repository.addIfNew(run))
            assertFalse(repository.resolve("inconnue", SuggestionStatus.ACCEPTED))
            expectNoEvents()
        }
        assertEquals(SuggestionStatus.DISMISSED, repository.get(run.id)?.status)
    }

    @Test
    fun `une suggestion trop ancienne n'est plus proposée`() = runTest {
        val repository = InMemorySuggestionRepository()
        repository.addIfNew(Suggestion("hc-1", day.minusDays(2), noon, 32, SportStepType.CARDIO))

        assertEquals(emptyList(), repository.observePending(since = day.minusDays(1)).first())
    }

    @Test
    fun `le journal garde la première ouverture et la première action`() = runTest {
        val repository = InMemoryNotificationLogRepository()
        val old = NotificationLogEntry(kind = NotificationKind.WIND_DOWN, variant = "a", sentAt = noon.minusSeconds(60))
        val recent = NotificationLogEntry(kind = NotificationKind.STREAK_SAVER, variant = "b", sentAt = noon)
        repository.add(old)
        val id = repository.add(recent)

        repository.markOpened(id, noon.plusSeconds(10))
        repository.markOpened(id, noon.plusSeconds(99))
        repository.markActed(id, noon.plusSeconds(20))

        assertEquals(
            listOf(recent.copy(id = id, openedAt = noon.plusSeconds(10), actedAt = noon.plusSeconds(20))),
            repository.getSince(noon),
        )
        assertEquals(2, repository.getSince(noon.minusSeconds(60)).size)
    }
}
