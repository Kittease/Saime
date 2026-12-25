package fr.saime.app.data.usage

import android.app.Application
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.saime.domain.model.Entry
import fr.saime.domain.model.EntryMeta
import fr.saime.domain.model.EntrySource
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalStatus
import fr.saime.domain.model.Settings
import fr.saime.domain.model.TrackedApp
import fr.saime.domain.repo.InMemoryDayRepository
import fr.saime.domain.repo.InMemoryEntryRepository
import fr.saime.domain.repo.InMemoryPlayerRepository
import fr.saime.domain.repo.InMemorySettingsRepository
import fr.saime.domain.source.SourceResult
import fr.saime.domain.time.FixedClock
import fr.saime.domain.usecase.RefreshDay
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class UsageSourceTest {
    private val today = LocalDate.of(2026, 12, 25)
    private val yesterday = today.minusDays(1)

    private val clock = FixedClock("2026-12-25T18:00")
    private val log = FakeUsageEventLog()
    private val entries = InMemoryEntryRepository()
    private val settings = InMemorySettingsRepository(
        Settings(
            startDate = today,
            trackedApps = listOf(TrackedApp(INSTA, "Instagram", 15), TrackedApp(CHROME, "Chrome", 30)),
        ),
    )
    private val source = UsageSource(UsageAccess(context()), log, settings, entries, clock)

    @Before
    fun grant() = context().setUsageAccess(granted = true)

    private suspend fun minutes(day: LocalDate): Map<String?, Double> =
        entries.getDay(day).associate { it.key to it.value }

    @Test
    fun `une entrée par application suivie et par jour, 0 minute comprise`() = runTest {
        log.events = listOf(
            screenLeft("2026-12-23T12:00"),
            resumed("2026-12-24T23:55"),
            paused("2026-12-25T00:02"),
        )

        assertEquals(SourceResult.Success(written = 4), source.refresh(listOf(yesterday, today)))

        assertEquals(mapOf<String?, Double>(INSTA to 5.0, CHROME to 0.0), minutes(yesterday))
        assertEquals(mapOf<String?, Double>(INSTA to 2.0, CHROME to 0.0), minutes(today))
        val entry = entries.getDay(today).first { it.key == INSTA }
        assertEquals(
            Entry(entry.id, GoalId.SCREEN_TIME, today, clock.now(), 2.0, EntrySource.USAGE_STATS, INSTA, mapOf(EntryMeta.LABEL to "Instagram")),
            entry,
        )
    }

    @Test
    fun `une nouvelle lecture remplace la précédente`() = runTest {
        log.events = listOf(resumed("2026-12-25T17:55"))
        source.refresh(listOf(today))
        clock.set("2026-12-25T18:10")
        source.refresh(listOf(today))

        assertEquals(15.0, minutes(today)[INSTA])
        assertEquals(2, entries.getDay(today).size)
    }

    @Test
    fun `sans l'accès, la source est indisponible et n'écrit rien`() = runTest {
        context().setUsageAccess(granted = false)

        assertEquals(false, source.isAvailable())
        assertEquals(SourceResult.Unavailable, source.refresh(listOf(today)))
        assertTrue(entries.getDay(today).isEmpty())
    }

    @Test
    fun `un accès retiré pendant la lecture n'écrit pas un faux 0`() = runTest {
        log.onRead = { context().setUsageAccess(granted = false) }

        assertEquals(SourceResult.Unavailable, source.refresh(listOf(today)))
        assertTrue(entries.getDay(today).isEmpty())
    }

    @Test
    fun `un journal illisible est un échec, pas un 0`() = runTest {
        log.events = null

        assertIs<SourceResult.Failure>(source.refresh(listOf(today)))
        assertTrue(entries.getDay(today).isEmpty())
    }

    @Test
    fun `sans application suivie, rien à lire`() = runTest {
        settings.update { it.copy(trackedApps = emptyList()) }

        assertEquals(SourceResult.Success(written = 0), source.refresh(listOf(today)))
        assertTrue(log.reads.isEmpty())
    }

    @Test
    fun `l'objectif suit la mesure, et reste inconnu sans l'accès`() = runTest {
        val refreshDay = RefreshDay(
            clock, settings, entries, InMemoryDayRepository(), InMemoryPlayerRepository(), setOf(source), emptySet(),
        )
        suspend fun status() = refreshDay().today.goals.single { it.goal == GoalId.SCREEN_TIME }.status

        context().setUsageAccess(granted = false)
        assertEquals(GoalStatus.UNKNOWN, status())

        context().setUsageAccess(granted = true)
        assertEquals(GoalStatus.ON_TRACK, status())

        log.events = listOf(resumed("2026-12-25T17:00"), paused("2026-12-25T17:16"))
        assertEquals(GoalStatus.MISSED, status())
    }
}
