package fr.saime.app.data.db

import android.app.Application
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cash.turbine.test
import fr.saime.domain.model.DayOutcome
import fr.saime.domain.model.DaySummary
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalProgress
import fr.saime.domain.model.GoalStatus
import fr.saime.domain.model.NotificationKind
import fr.saime.domain.model.NotificationLogEntry
import fr.saime.domain.model.ProgressDetail
import fr.saime.domain.model.SportStepType
import fr.saime.domain.model.Suggestion
import fr.saime.domain.model.SuggestionStatus
import java.time.Instant
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Journées, suggestions et journal des notifications. */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class RoomRepositoriesTest {
    @get:Rule
    val room = DatabaseRule()

    private val days by lazy { RoomDayRepository(room.database.dayDao()) }
    private val suggestions by lazy { RoomSuggestionRepository(room.database.suggestionDao()) }
    private val log by lazy { RoomNotificationLogRepository(room.database.notificationLogDao()) }

    private val day = LocalDate.of(2026, 12, 25)
    private val noon = Instant.parse("2026-12-25T11:00:00.000001Z")
    private val run = Suggestion("hc-1", day, noon, 32, SportStepType.CARDIO, "course")

    /** Les objectifs ne sont pas dans l'ordre de l'énumération : leur ordre doit être conservé. */
    private fun summary(date: LocalDate, closed: Boolean = true, xp: Int = 65) = DaySummary(
        date = date,
        goals = listOf(
            GoalProgress(GoalId.WATER, GoalStatus.MET, 2_000.0, 2_000.0, 1f, halfDone = true),
            GoalProgress(
                GoalId.SPORT,
                GoalStatus.PENDING,
                0.1,
                1.0,
                ratio = 0.1f,
                halfDone = false,
                detail = mapOf(ProgressDetail.DUE_STEP to "CARDIO"),
            ),
            GoalProgress(GoalId.STEPS, GoalStatus.UNKNOWN, 0.0, 10_000.0, 0f, halfDone = false),
        ),
        metCount = 1,
        activeCount = 3,
        threshold = 2,
        closed = closed,
        paused = !closed,
        outcome = if (closed) DayOutcome.REPAIRED else DayOutcome.IN_PROGRESS,
        xp = xp,
    )

    @Test
    fun `une journée se relit à l'identique, par jour et par période`() = runTest {
        val written = listOf(summary(day.minusDays(1)), summary(day, closed = false))
        days.save(written.reversed())

        assertEquals(written, days.getRange(day.minusDays(7)..day))
        assertEquals(written, days.observeRange(day.minusDays(7)..day).first())
        assertEquals(written.last(), days.getDay(day))
        assertNull(days.getDay(day.plusDays(1)))
        assertNull(days.observeDay(day.plusDays(1)).first())
    }

    @Test
    fun `une journée réécrite remplace la précédente, objectifs compris`() = runTest {
        val rewritten = summary(day, xp = 40).copy(goals = summary(day).goals.take(1))

        days.observeDay(day).test {
            assertNull(awaitItem())
            days.save(listOf(summary(day)))
            assertEquals(summary(day), awaitItem())
            days.save(listOf(summary(day.minusDays(1)), rewritten))
            assertEquals(rewritten, awaitItem())
            expectNoEvents()
        }
        assertEquals(summary(day.minusDays(1)), days.getDay(day.minusDays(1)))
    }

    @Test
    fun `lastClosedDate ignore la journée en cours`() = runTest {
        assertNull(days.lastClosedDate())

        days.save(listOf(summary(day, closed = false), summary(day.minusDays(1)), summary(day.minusDays(2))))

        assertEquals(day.minusDays(1), days.lastClosedDate())
    }

    @Test
    fun `une suggestion se relit, se traite une seule fois et ne revient pas`() = runTest {
        suggestions.observePending(since = day).test {
            assertEquals(emptyList(), awaitItem())
            assertTrue(suggestions.addIfNew(run))
            assertEquals(listOf(run), awaitItem())

            assertTrue(suggestions.resolve(run.id, SuggestionStatus.DISMISSED))
            assertEquals(emptyList(), awaitItem())

            assertFalse(suggestions.resolve(run.id, SuggestionStatus.ACCEPTED))
            assertFalse(suggestions.addIfNew(run))
            assertFalse(suggestions.resolve("inconnue", SuggestionStatus.ACCEPTED))
            expectNoEvents()
        }
        assertEquals(run.copy(status = SuggestionStatus.DISMISSED), suggestions.get(run.id))
        assertNull(suggestions.get("inconnue"))
    }

    @Test
    fun `les suggestions en attente sont triées et limitées à la période`() = runTest {
        val later = run.copy(id = "hc-2", startedAt = noon.plusSeconds(60), activity = null)
        val old = run.copy(id = "hc-3", date = day.minusDays(2))
        listOf(later, run, old).forEach { suggestions.addIfNew(it) }

        assertEquals(listOf(run, later), suggestions.observePending(since = day.minusDays(1)).first())
    }

    @Test
    fun `le journal se relit par date et garde la première ouverture et la première action`() = runTest {
        val old = NotificationLogEntry(kind = NotificationKind.WIND_DOWN, variant = "a", sentAt = noon.minusSeconds(60))
        val recent = NotificationLogEntry(kind = NotificationKind.STREAK_SAVER, variant = "b", sentAt = noon)
        val id = log.add(recent)
        val oldId = log.add(old)

        log.markOpened(id, noon.plusSeconds(10))
        log.markOpened(id, noon.plusSeconds(99))
        log.markActed(id, noon.plusSeconds(20))
        log.markActed(id, noon.plusSeconds(99))

        val read = recent.copy(id = id, openedAt = noon.plusSeconds(10), actedAt = noon.plusSeconds(20))
        assertEquals(listOf(read), log.getSince(noon))
        assertEquals(listOf(old.copy(id = oldId), read), log.observeSince(Instant.MIN).first())
    }

    @Test
    fun `le flux du journal émet à chaque ajout`() = runTest {
        log.observeSince(noon).test {
            assertEquals(emptyList(), awaitItem())
            val id = log.add(NotificationLogEntry(kind = NotificationKind.FAREWELL, variant = "a", sentAt = noon))
            assertEquals(listOf(id), awaitItem().map { it.id })
        }
    }
}
