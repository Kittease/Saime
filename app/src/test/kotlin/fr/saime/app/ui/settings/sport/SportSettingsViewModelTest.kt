package fr.saime.app.ui.settings.sport

import app.cash.turbine.test
import fr.saime.app.sync.TodayStateHolder
import fr.saime.domain.engine.sport.CycleEdit
import fr.saime.domain.engine.sport.DayCycle
import fr.saime.domain.model.Settings
import fr.saime.domain.model.SportCycle
import fr.saime.domain.model.SportStepType
import fr.saime.domain.model.SportStepType.CARDIO
import fr.saime.domain.model.SportStepType.REST
import fr.saime.domain.model.SportStepType.STRENGTH
import fr.saime.domain.repo.InMemoryDayRepository
import fr.saime.domain.repo.InMemoryEntryRepository
import fr.saime.domain.repo.InMemoryPlayerRepository
import fr.saime.domain.repo.InMemorySettingsRepository
import fr.saime.domain.repo.InMemorySuggestionRepository
import fr.saime.domain.source.AutoSource
import fr.saime.domain.source.SourceResult
import fr.saime.domain.time.FixedClock
import fr.saime.domain.usecase.RefreshDay
import fr.saime.domain.usecase.SportActions
import fr.saime.domain.usecase.UserGesture
import java.time.LocalDate
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Test

/** Le modèle de vue sur les vrais gestes, avec des dépôts en mémoire. */
@OptIn(ExperimentalCoroutinesApi::class)
class SportSettingsViewModelTest {

    private val clock = FixedClock("2026-12-25T10:00")
    private val settings = InMemorySettingsRepository(Settings(startDate = clock.today()))
    private val player = InMemoryPlayerRepository()
    private val days = InMemoryDayRepository()
    private val entries = InMemoryEntryRepository()

    /** Une source aussi lente que voulu : le rafraîchissement l'attend. */
    private val source = object : AutoSource {
        var gate: CompletableDeferred<Unit>? = null
        override val id = "lente"
        override suspend fun isAvailable() = true
        override suspend fun refresh(days: List<LocalDate>): SourceResult {
            gate?.await()
            return SourceResult.Success(0)
        }
    }
    private val refreshDay = RefreshDay(clock, settings, entries, days, player, setOf(source), emptySet())
    private val viewModel by lazy {
        SportSettingsViewModel(
            settings,
            player,
            TodayStateHolder(refreshDay),
            clock,
            SportActions(
                clock, settings, entries, days, player, InMemorySuggestionRepository(), refreshDay,
                UserGesture(clock, player, refreshDay),
            ),
        )
    }

    @BeforeTest
    fun setMain() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun resetMain() = Dispatchers.resetMain()

    private fun day(position: Int, vararg steps: SportStepType) = DayCycle(SportCycle(steps.toList()), position)

    @Test
    fun `un changement s'enregistre et l'apercu le suit`() = runTest {
        refreshDay()
        viewModel.state.test {
            assertEquals(day(0, CARDIO, STRENGTH, REST), assertNotNull(expectMostRecentItem()).day)

            viewModel.edit(CycleEdit.ResumeAt(1))

            val state = assertNotNull(expectMostRecentItem())
            assertEquals(1, state.day.position)
            assertEquals(listOf(STRENGTH, REST, CARDIO), state.preview.take(3).map { it.step })
            assertEquals(clock.today(), state.preview.first().date)
            assertEquals(1, player.get().sportPosition)
        }
    }

    @Test
    fun `des appuis rapproches s'enchainent sans attendre une source lente`() = runTest {
        refreshDay()
        viewModel.state.test {
            val gate = CompletableDeferred<Unit>()
            source.gate = gate
            viewModel.edit(CycleEdit.Add(CARDIO))
            viewModel.edit(CycleEdit.Move(from = 3, to = 0))
            viewModel.edit(CycleEdit.Remove(3))

            val expected = day(1, CARDIO, CARDIO, STRENGTH)
            assertEquals(expected, assertNotNull(expectMostRecentItem()).day)
            assertEquals(expected.cycle, settings.get().sportCycle)

            gate.complete(Unit)
            assertEquals(expected, assertNotNull(viewModel.state.value).day)
            assertEquals(1, player.get().sportPosition)
            cancelAndIgnoreRemainingEvents()
        }
    }
}
