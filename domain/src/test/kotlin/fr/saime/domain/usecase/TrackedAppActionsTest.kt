package fr.saime.domain.usecase

import fr.saime.domain.model.Entry
import fr.saime.domain.model.EntrySource
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalStatus
import fr.saime.domain.model.TrackedApp
import fr.saime.domain.repo.InMemoryDayRepository
import fr.saime.domain.repo.InMemoryEntryRepository
import fr.saime.domain.repo.InMemoryPlayerRepository
import fr.saime.domain.repo.InMemorySettingsRepository
import fr.saime.domain.time.FixedClock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.test.runTest

class TrackedAppActionsTest {
    private val clock = FixedClock("2026-12-25T12:00")
    private val settings = InMemorySettingsRepository()
    private val entries = InMemoryEntryRepository()
    private val player = InMemoryPlayerRepository()
    private val refreshDay =
        RefreshDay(clock, settings, entries, InMemoryDayRepository(), player, emptySet(), emptySet())
    private val actions = TrackedAppActions(settings, UserGesture(clock, player, refreshDay))

    private val insta = TrackedApp("com.instagram.android", "Instagram", limitMinutes = 15)
    private val youtube = TrackedApp("com.google.android.youtube", "YouTube", limitMinutes = 30)

    private fun ActionResult.screenTime() =
        assertIs<ActionResult.Applied>(this).refresh.today.goals.find { it.goal == GoalId.SCREEN_TIME }

    private suspend fun measure(app: TrackedApp, minutes: Double) {
        entries.put(
            Entry(0, GoalId.SCREEN_TIME, clock.today(), clock.now(), minutes, EntrySource.USAGE_STATS, app.packageName),
        )
    }

    @Test
    fun `ajouter puis retirer une application`() = runTest {
        actions.track(youtube)
        assertEquals(listOf(insta, youtube), settings.get().trackedApps)

        actions.untrack(youtube.packageName)
        assertEquals(listOf(insta), settings.get().trackedApps)
        assertIs<ActionResult.Unchanged>(actions.untrack(youtube.packageName))
    }

    @Test
    fun `relever la limite remet l'objectif en bonne voie, sans changer l'ordre`() = runTest {
        measure(insta, 20.0)
        measure(youtube, 0.0)
        assertEquals(GoalStatus.MISSED, actions.track(youtube).screenTime()?.status)

        val raised = insta.copy(limitMinutes = 30)
        assertEquals(GoalStatus.ON_TRACK, actions.track(raised).screenTime()?.status)
        assertEquals(listOf(raised, youtube), settings.get().trackedApps)
        assertIs<ActionResult.Unchanged>(actions.track(raised))
    }

    @Test
    fun `sans application suivie, l'objectif ne compte plus`() = runTest {
        assertEquals(null, actions.untrack(insta.packageName).screenTime())
    }

    @Test
    fun `une limite hors bornes est ramenée à la plus proche`() = runTest {
        actions.track(insta.copy(limitMinutes = 0))
        assertEquals(5, settings.get().trackedApps.single().limitMinutes)
        actions.track(insta.copy(limitMinutes = 1_000))
        assertEquals(240, settings.get().trackedApps.single().limitMinutes)
    }
}
