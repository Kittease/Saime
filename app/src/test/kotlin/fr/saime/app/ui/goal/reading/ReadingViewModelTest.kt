package fr.saime.app.ui.goal.reading

import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import fr.saime.domain.engine.day.ReadingDay
import fr.saime.domain.model.EntryMeta
import fr.saime.domain.model.GoalId
import fr.saime.domain.repo.InMemoryDayRepository
import fr.saime.domain.repo.InMemoryEntryRepository
import fr.saime.domain.repo.InMemoryPlayerRepository
import fr.saime.domain.repo.InMemorySettingsRepository
import fr.saime.domain.time.FixedClock
import fr.saime.domain.usecase.ReadingActions
import fr.saime.domain.usecase.RefreshDay
import fr.saime.domain.usecase.UserGesture
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.assertEquals
import kotlin.test.assertNull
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
class ReadingViewModelTest {

    private val clock = FixedClock("2026-12-25T10:00")
    private val today = clock.today()
    private val yesterday = today.minusDays(1)
    private val settings = InMemorySettingsRepository()
    private val entries = InMemoryEntryRepository()
    private val player = InMemoryPlayerRepository()
    private val refreshDay =
        RefreshDay(clock, settings, entries, InMemoryDayRepository(), player, emptySet(), emptySet())
    private val viewModel = ReadingViewModel(
        entries,
        settings,
        ReadingActions(clock, settings, entries, UserGesture(clock, player, refreshDay)),
    )

    @BeforeTest
    fun setMain() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun resetMain() = Dispatchers.resetMain()

    private suspend fun ReceiveTurbine<ReadingDay>.awaitChapters(count: Int): ReadingDay {
        while (true) awaitItem().takeIf { it.chapters == count }?.let { return it }
    }

    @Test
    fun `chaque appui ajoute un chapitre, le retrait descend jusqu'a zero`() = runTest {
        viewModel.day(today, today).test {
            assertEquals(ReadingDay(chapters = 0, total = 0, canRemove = false), awaitItem())
            repeat(2) { viewModel.addChapter(today, "") }
            assertEquals(ReadingDay(chapters = 2, total = 2, canRemove = true), awaitChapters(2))
            repeat(2) { viewModel.removeLastChapter(today) }
            assertEquals(ReadingDay(chapters = 0, total = 0, canRemove = false), awaitChapters(0))
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `un chapitre pour hier compte pour hier et dans le total`() = runTest {
        viewModel.addChapter(yesterday, "")
        assertEquals(ReadingDay(chapters = 1, total = 1, canRemove = true), viewModel.day(yesterday, today).first())
        assertEquals(ReadingDay(chapters = 0, total = 1, canRemove = false), viewModel.day(today, today).first())
    }

    @Test
    fun `un titre pas encore enregistre est celui du chapitre ajoute`() = runTest {
        viewModel.addChapter(today, " Dune ")
        assertEquals("Dune", viewModel.book.first())
        assertEquals("Dune", entries.getDay(today).single { it.goal == GoalId.READING }.meta[EntryMeta.BOOK])
    }

    @Test
    fun `quitter le champ sans changement n'est pas une interaction`() = runTest {
        viewModel.saveBook("  ")
        assertNull(player.get().lastOpenedAt)
        viewModel.saveBook("Dune")
        assertEquals(clock.now(), player.get().lastOpenedAt)
    }
}
