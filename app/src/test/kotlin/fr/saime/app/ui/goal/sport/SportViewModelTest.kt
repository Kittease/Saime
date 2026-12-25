package fr.saime.app.ui.goal.sport

import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import fr.saime.app.sync.TodayStateHolder
import fr.saime.domain.engine.sport.SessionInput
import fr.saime.domain.engine.sport.SportDay
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalStatus
import fr.saime.domain.model.Settings
import fr.saime.domain.model.SportStepType
import fr.saime.domain.model.Suggestion
import fr.saime.domain.repo.InMemoryDayRepository
import fr.saime.domain.repo.InMemoryEntryRepository
import fr.saime.domain.repo.InMemoryPlayerRepository
import fr.saime.domain.repo.InMemorySettingsRepository
import fr.saime.domain.repo.InMemorySuggestionRepository
import fr.saime.domain.time.FixedClock
import fr.saime.domain.usecase.RefreshDay
import fr.saime.domain.usecase.SportActions
import fr.saime.domain.usecase.UserGesture
import java.time.LocalDate
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Test

/** Le modèle de vue sur les vrais gestes, avec des dépôts en mémoire. */
@OptIn(ExperimentalCoroutinesApi::class)
class SportViewModelTest {

    private val clock = FixedClock("2026-12-25T10:00")
    private val today = clock.today()
    private val yesterday = today.minusDays(1)
    private val settings = InMemorySettingsRepository(Settings(startDate = yesterday))
    private val entries = InMemoryEntryRepository()
    private val days = InMemoryDayRepository()
    private val player = InMemoryPlayerRepository()
    private val suggestions = InMemorySuggestionRepository()
    private val refreshDay = RefreshDay(clock, settings, entries, days, player, emptySet(), emptySet())
    private val viewModel = SportViewModel(
        clock,
        TodayStateHolder(refreshDay),
        entries,
        settings,
        suggestions,
        SportActions(
            clock, settings, entries, days, player, suggestions, refreshDay, UserGesture(clock, player, refreshDay),
        ),
    )

    @BeforeTest
    fun setMain() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun resetMain() = Dispatchers.resetMain()

    private suspend fun ReceiveTurbine<SportDay?>.awaitDay(matches: (SportDay) -> Boolean): SportDay {
        while (true) awaitItem()?.takeIf(matches)?.let { return it }
    }

    private suspend fun status() = days.getDay(today)?.goals?.single { it.goal == GoalId.SPORT }?.status

    private fun suggestion(id: String, date: LocalDate) =
        Suggestion(id, date, date.atTime(8, 0).atZone(clock.zone()).toInstant(), 32, SportStepType.STRENGTH)

    @Test
    fun `seance faite franchit l'etape, la supprimer la remet en attente`() = runTest {
        refreshDay()
        viewModel.day(today).test {
            assertFalse(awaitDay { true }.dueDone)
            viewModel.completeDueSession(today)
            val session = awaitDay { it.dueDone }.sessions.single()
            assertEquals(SportStepType.CARDIO, session.type)
            assertEquals(GoalStatus.MET, status())
            viewModel.removeSession(session.id)
            assertTrue(awaitDay { !it.dueDone }.sessions.isEmpty())
            assertEquals(GoalStatus.PENDING, status())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `une seance notee pour hier fait avancer l'etape d'aujourd'hui`() = runTest {
        refreshDay()
        viewModel.day(today).test {
            assertEquals(SportStepType.CARDIO, awaitDay { true }.dueStep)
            viewModel.addSession(yesterday, SessionInput(SportStepType.CARDIO, 30))
            awaitDay { it.dueStep == SportStepType.STRENGTH }
            cancelAndIgnoreRemainingEvents()
        }
        val past = viewModel.day(yesterday).first()!!
        assertEquals(SportStepType.CARDIO, past.dueStep)
        assertEquals(30, past.sessions.single().durationMinutes)
        assertTrue(past.sessions.single().addedLater)
    }

    @Test
    fun `hier ne montre pas les seances d'aujourd'hui, et le type choisi l'emporte`() = runTest {
        refreshDay()
        suggestions.addIfNew(suggestion("hier", yesterday))
        suggestions.addIfNew(suggestion("aujourd'hui", today))

        assertEquals(listOf("hier", "aujourd'hui"), viewModel.pending(yesterday, today).first().map { it.id })
        assertEquals(listOf("hier"), viewModel.pending(yesterday, yesterday).first().map { it.id })
        assertEquals(listOf("aujourd'hui"), viewModel.pending(today, today).first().map { it.id })
        // Dès la première valeur : une carte arrivée après coup décalerait la page.
        assertEquals(listOf("hier", "aujourd'hui"), viewModel.state(yesterday, today).first().pending.map { it.id })

        viewModel.acceptSuggestion("aujourd'hui", SportStepType.CARDIO)
        viewModel.dismissSuggestion("hier")

        assertEquals(emptyList(), viewModel.pending(yesterday, today).first())
        assertEquals(SportStepType.CARDIO, viewModel.day(today).first()!!.sessions.single().type)
        assertEquals(emptyList(), entries.getDay(yesterday))
    }
}
