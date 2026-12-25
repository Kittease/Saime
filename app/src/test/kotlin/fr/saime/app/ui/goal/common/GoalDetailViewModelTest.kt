package fr.saime.app.ui.goal.common

import fr.saime.app.data.health.SleepSource
import fr.saime.app.sync.TodayStateHolder
import fr.saime.domain.engine.history.GoalDayResult
import fr.saime.domain.engine.streak.GoalStreak
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.Settings
import fr.saime.domain.repo.InMemoryDayRepository
import fr.saime.domain.repo.InMemoryEntryRepository
import fr.saime.domain.repo.InMemoryPlayerRepository
import fr.saime.domain.repo.InMemorySettingsRepository
import fr.saime.domain.source.AutoSource
import fr.saime.domain.source.SourceResult
import fr.saime.domain.time.FixedClock
import fr.saime.domain.usecase.RefreshDay
import fr.saime.domain.usecase.UserGesture
import fr.saime.domain.usecase.WaterActions
import java.time.LocalDate
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/** Le modèle de vue sur de vraies journées, calculées par `RefreshDay` à partir de verres d'eau. */
@OptIn(ExperimentalCoroutinesApi::class)
class GoalDetailViewModelTest {
    private val today = LocalDate.of(2026, 12, 25)
    private val clock = FixedClock("2026-12-25T10:00")
    private val settings = InMemorySettingsRepository()
    private val entries = InMemoryEntryRepository()
    private val days = InMemoryDayRepository()
    private val player = InMemoryPlayerRepository()
    private val refreshDay =
        RefreshDay(clock, settings, entries, days, player, sources = setOf(SleepStub()), listeners = emptySet())
    private val water = WaterActions(clock, settings, entries, UserGesture(clock, player, refreshDay))

    @BeforeTest
    fun setMain() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun resetMain() = Dispatchers.resetMain()

    private suspend fun installedOn(date: LocalDate) {
        settings.update { Settings(onboardingDone = true, startDate = date) }
    }

    /** Vit la journée [date] avec [glasses] verres, à 10 h. */
    private suspend fun live(date: LocalDate, glasses: Int) {
        clock.set(date.atTime(10, 0))
        refreshDay()
        repeat(glasses) { water.addGlass() }
    }

    private fun TestScope.viewModel(goal: GoalId = GoalId.WATER) =
        GoalDetailViewModel(goal, TodayStateHolder(refreshDay), days).also { model ->
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.state.collect {} }
        }

    private val GoalDetailViewModel.current: GoalDetailState get() = assertNotNull(state.value)

    private var sleepGranted = true

    private inner class SleepStub : AutoSource {
        override val id = SleepSource.ID
        override suspend fun isAvailable() = sleepGranted
        override suspend fun refresh(days: List<LocalDate>) = SourceResult.Success(written = 0)
    }

    @Test
    fun `l'accès au sommeil retiré se voit sur le sommeil et le coucher, puis se retrouve`() = runTest {
        installedOn(today)
        refreshDay()
        val models = listOf(viewModel(GoalId.SLEEP_DURATION), viewModel(GoalId.BEDTIME), viewModel(GoalId.STEPS))
        fun lost() = models.map { it.current.accessLost }
        assertEquals(listOf(false, false, false), lost())

        sleepGranted = false
        refreshDay()
        assertEquals(listOf(true, true, false), lost())

        sleepGranted = true
        refreshDay()
        assertEquals(listOf(false, false, false), lost())
    }

    @Test
    fun `rien avant le premier rafraîchissement`() = runTest {
        installedOn(today)
        val model = viewModel()
        assertNull(model.state.value)
        refreshDay()
        assertEquals(today, model.current.date)
    }

    @Test
    fun `la courbe couvre 7 ou 30 jours qui finissent aujourd'hui`() = runTest {
        installedOn(today)
        refreshDay()
        val model = viewModel()

        assertEquals(LocalDate.of(2026, 12, 19)..today, model.current.chart.days.let { it.first().date..it.last().date })
        assertEquals(7, model.current.chart.days.size)

        model.showRange(ChartRange.MONTH)
        assertEquals(LocalDate.of(2026, 11, 26)..today, model.current.chart.days.let { it.first().date..it.last().date })
        assertEquals(30, model.current.chart.days.size)
    }

    @Test
    fun `les jours d'avant l'installation n'ont pas de donnée`() = runTest {
        installedOn(today.minusDays(2))
        live(today.minusDays(2), glasses = 8)
        live(today.minusDays(1), glasses = 2)
        live(today, glasses = 1)
        val model = viewModel().apply { showRange(ChartRange.MONTH) }

        val expected = List(27) { GoalDayResult.NO_DATA } +
            listOf(GoalDayResult.REACHED, GoalDayResult.MISSED, GoalDayResult.OPEN)
        assertEquals(expected, model.current.chart.days.map { it.result })
        assertEquals(listOf(2_000.0, 500.0, 250.0), model.current.chart.days.mapNotNull { it.value })
        assertEquals(GoalStreak(current = 0, best = 1, successRate = 0.5f), model.current.streak)
    }

    @Test
    fun `la fenêtre avance quand la date change`() = runTest {
        installedOn(today)
        live(today, glasses = 8)
        val model = viewModel()
        live(today.plusDays(1), glasses = 0)

        assertEquals(today.plusDays(1), model.current.history.today.date)
        assertEquals(GoalDayResult.REACHED, model.current.history.yesterday?.result)
    }

    @Test
    fun `hier est masqué le jour de l'installation, et pour un objectif automatique`() = runTest {
        installedOn(today)
        live(today, glasses = 0)
        val model = viewModel().apply { editYesterday(true) }
        assertFalse(model.current.history.yesterdayEditable)
        assertTrue(model.current.isToday)

        live(today.plusDays(1), glasses = 0)
        assertTrue(model.current.history.yesterdayEditable)
        assertFalse(viewModel(GoalId.STEPS).current.history.yesterdayEditable)
    }

    @Test
    fun `un verre ajouté pour hier se voit tout de suite`() = runTest {
        installedOn(today.minusDays(1))
        live(today.minusDays(1), glasses = 7)
        live(today, glasses = 0)
        val model = viewModel().apply { editYesterday(true) }
        assertEquals(today.minusDays(1), model.current.date)
        assertEquals(GoalDayResult.MISSED, model.current.day.result)

        water.addGlass(model.current.date)

        assertEquals(GoalDayResult.REACHED, model.current.day.result)
        assertEquals(2_000.0, model.current.day.value)
        assertEquals(1, model.current.streak.current)
    }

    @Test
    fun `la courbe détaille le jour touché, puis suit la journée saisie`() = runTest {
        installedOn(today.minusDays(1))
        live(today.minusDays(1), glasses = 7)
        live(today, glasses = 0)
        val model = viewModel().apply { showRange(ChartRange.MONTH) }
        assertEquals(today, model.current.chartDay.date)

        model.showDay(today.minusDays(20))
        assertEquals(today.minusDays(20), model.current.chartDay.date)
        assertEquals(today, model.current.date)

        model.showRange(ChartRange.WEEK)
        assertEquals(today, model.current.chartDay.date, "jour sorti de la courbe")

        model.editYesterday(true)
        assertEquals(today.minusDays(1), model.current.chartDay.date)
    }
}
