package fr.saime.app.ui.today

import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import fr.saime.app.data.health.SleepSource
import fr.saime.app.data.usage.UsageSource
import fr.saime.app.sync.DaySync
import fr.saime.app.sync.TodayStateHolder
import fr.saime.app.ui.settings.goals.GoalsEditor
import fr.saime.domain.engine.day.DayStage
import fr.saime.domain.engine.day.QuickAction
import fr.saime.domain.engine.recap.WeeklyPlans
import fr.saime.domain.model.Chest
import fr.saime.domain.model.ChosenPlan
import fr.saime.domain.model.Entry
import fr.saime.domain.model.EntrySource
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.SportStepType
import fr.saime.domain.model.Suggestion
import fr.saime.domain.repo.InMemoryDayRepository
import fr.saime.domain.repo.InMemoryEntryRepository
import fr.saime.domain.repo.InMemoryPlayerRepository
import fr.saime.domain.repo.InMemorySettingsRepository
import fr.saime.domain.repo.InMemorySuggestionRepository
import fr.saime.domain.source.AutoSource
import fr.saime.domain.source.SourceResult
import fr.saime.domain.time.FixedClock
import fr.saime.domain.usecase.GoalSettingsActions
import fr.saime.domain.usecase.ReadingActions
import fr.saime.domain.usecase.RefreshDay
import fr.saime.domain.usecase.RewardActions
import fr.saime.domain.usecase.SportActions
import fr.saime.domain.usecase.UserGesture
import fr.saime.domain.usecase.WaterActions
import io.mockk.mockk
import java.time.LocalDate
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Test

/** Le modèle de vue sur les vrais cas d'usage, avec des dépôts en mémoire. */
@OptIn(ExperimentalCoroutinesApi::class)
class TodayViewModelTest {

    private val clock = FixedClock("2026-12-25T10:00")
    private val today = clock.today()
    private val settings = InMemorySettingsRepository()
    private val entries = InMemoryEntryRepository()
    private val days = InMemoryDayRepository()
    private val player = InMemoryPlayerRepository()
    private val suggestions = InMemorySuggestionRepository()
    private val refreshDay = RefreshDay(clock, settings, entries, days, player, setOf(UsageStub(), SleepStub()), emptySet())
    private val gesture = UserGesture(clock, player, refreshDay)

    private var usageGranted = true

    private inner class UsageStub : AutoSource {
        override val id = UsageSource.ID
        override suspend fun isAvailable() = usageGranted
        override suspend fun refresh(days: List<LocalDate>) = SourceResult.Success(written = 0)
    }

    private var sleepGranted = true

    private inner class SleepStub : AutoSource {
        override val id = SleepSource.ID
        override suspend fun isAvailable() = sleepGranted
        override suspend fun refresh(days: List<LocalDate>) = SourceResult.Success(written = 0)
    }

    private fun viewModel() = TodayViewModel(
        todayState = TodayStateHolder(refreshDay),
        settings = settings,
        suggestions = suggestions,
        water = WaterActions(clock, settings, entries, gesture),
        reading = ReadingActions(clock, settings, entries, gesture),
        sport = SportActions(clock, settings, entries, days, player, suggestions, refreshDay, gesture),
        rewards = RewardActions(clock, player, refreshDay, gesture),
        daySync = DaySync(refreshDay),
        usageAccess = mockk(),
        goalsEditor = GoalsEditor(GoalSettingsActions(clock, settings, refreshDay, gesture)),
    )

    @BeforeTest
    fun setMain() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun resetMain() = Dispatchers.resetMain()

    private suspend fun ReceiveTurbine<TodayUiState?>.awaitState(matches: (TodayUiState) -> Boolean): TodayUiState {
        while (true) awaitItem()?.takeIf(matches)?.let { return it }
    }

    private fun TodayUiState.value(goal: GoalId) = day.today.goals.single { it.goal == goal }.value

    @Test
    fun `rien a afficher avant le premier rafraichissement`() = runTest {
        viewModel().uiState.test {
            assertNull(awaitItem())
            refreshDay()
            val state = awaitState { true }
            assertEquals(7, state.board.remaining.size + state.board.achieved.size)
            assertEquals(DayStage.IN_PROGRESS, state.board.stage)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `l'acces aux statistiques d'usage retire se voit, puis se retrouve`() = runTest {
        refreshDay()
        viewModel().uiState.test {
            assertEquals(false, awaitState { true }.usageAccessLost)
            usageGranted = false
            refreshDay()
            awaitState { it.usageAccessLost }
            usageGranted = true
            refreshDay()
            awaitState { !it.usageAccessLost }
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `sans Santé Connect, seules les nuits encore attendues sont signalées`() = runTest {
        refreshDay()
        viewModel().uiState.test {
            assertEquals(emptySet(), awaitState { true }.healthAccessLost)
            sleepGranted = false
            refreshDay()
            assertEquals(
                setOf(GoalId.SLEEP_DURATION, GoalId.BEDTIME),
                awaitState { it.healthAccessLost.isNotEmpty() }.healthAccessLost,
            )
            // Une nuit saisie à la main n'attend plus rien.
            entries.put(Entry(0, GoalId.SLEEP_DURATION, today, clock.now(), 480.0, EntrySource.MANUAL))
            refreshDay()
            assertEquals(setOf(GoalId.BEDTIME), awaitState { it.healthAccessLost.size == 1 }.healthAccessLost)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `huit verres deplacent la carte chez les objectifs atteints`() = runTest {
        refreshDay()
        val viewModel = viewModel()
        viewModel.uiState.test {
            viewModel.onQuickAction(QuickAction.ADD_GLASS)
            val first = awaitState { it.value(GoalId.WATER) == 250.0 }
            assertTrue(first.board.remaining.any { it.goal == GoalId.WATER })
            repeat(7) { viewModel.onQuickAction(QuickAction.ADD_GLASS) }
            val last = awaitState { it.value(GoalId.WATER) == 2_000.0 }
            assertTrue(last.board.achieved.any { it.goal == GoalId.WATER })
            assertEquals(first.day.today.metCount + 1, last.day.today.metCount)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `une suggestion d'hier ou d'aujourd'hui s'affiche puis disparait une fois acceptee`() = runTest {
        listOf(0L, 1L, 2L).forEach { age ->
            suggestions.addIfNew(
                Suggestion("s$age", today.minusDays(age), clock.now(), durationMinutes = 32, SportStepType.CARDIO),
            )
        }
        refreshDay()
        val viewModel = viewModel()
        viewModel.uiState.test {
            assertEquals(setOf("s0", "s1"), awaitState { true }.suggestions.map { it.id }.toSet())
            viewModel.acceptSuggestion("s0")
            val state = awaitState { it.value(GoalId.SPORT) == 1.0 && it.suggestions.size == 1 }
            assertEquals("s1", state.suggestions.single().id)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `un coffre ouvert montre son contenu jusqu'a ce qu'on le ferme`() = runTest {
        val earnedOn = today.minusDays(1)
        player.update { it.copy(chests = listOf(Chest(earnedOn))) }
        refreshDay()
        val viewModel = viewModel()
        viewModel.uiState.test {
            assertEquals(earnedOn, awaitState { true }.board.chestsToOpen.single().earnedOn)
            viewModel.openChest(earnedOn)
            val opened = awaitState { it.openedChests.isNotEmpty() }
            assertNotNull(opened.openedChests.single().reward)
            assertEquals(emptyList(), opened.board.chestsToOpen)
            viewModel.closeChest(earnedOn)
            awaitState { it.openedChests.isEmpty() && it.board.chestsToOpen.isEmpty() }
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `le plan choisi dans le bilan se rappelle le lundi, pas le mardi`() = runTest {
        val plan = WeeklyPlans.forGoal(GoalId.WATER).first()
        player.update { it.copy(weeklyPlans = listOf(ChosenPlan(LocalDate.of(2026, 12, 21), plan.id))) }
        clock.set("2026-12-28T08:00")
        refreshDay()
        viewModel().uiState.test {
            assertEquals(plan, awaitState { true }.plan)
            clock.set("2026-12-29T08:00")
            refreshDay()
            assertNull(awaitState { it.day.today.date == clock.today() }.plan)
            cancelAndIgnoreRemainingEvents()
        }
    }
}
