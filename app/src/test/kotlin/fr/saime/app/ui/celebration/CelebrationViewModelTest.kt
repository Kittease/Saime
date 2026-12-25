package fr.saime.app.ui.celebration

import fr.saime.app.sync.TodayStateHolder
import fr.saime.domain.engine.celebration.CelebrationStep
import fr.saime.domain.model.Celebration
import fr.saime.domain.model.Chest
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.Settings
import fr.saime.domain.repo.InMemoryDayRepository
import fr.saime.domain.repo.InMemoryEntryRepository
import fr.saime.domain.repo.InMemoryPlayerRepository
import fr.saime.domain.repo.InMemorySettingsRepository
import fr.saime.domain.time.FixedClock
import fr.saime.domain.usecase.ReadingActions
import fr.saime.domain.usecase.RefreshDay
import fr.saime.domain.usecase.RewardActions
import fr.saime.domain.usecase.UserGesture
import java.time.LocalDate
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/** L'enchaînement des célébrations, sur la vraie file et le vrai `RefreshDay`. */
@OptIn(ExperimentalCoroutinesApi::class)
class CelebrationViewModelTest {
    private val today = LocalDate.of(2026, 12, 25)
    private val clock = FixedClock("2026-12-25T10:00")
    private val settings = InMemorySettingsRepository()
    private val player = InMemoryPlayerRepository()
    private val entries = InMemoryEntryRepository()
    private val refreshDay =
        RefreshDay(clock, settings, entries, InMemoryDayRepository(), player, sources = emptySet(), listeners = emptySet())
    private val gesture = UserGesture(clock, player, refreshDay)
    private val reading = ReadingActions(clock, settings, entries, gesture)
    private val holder = TodayStateHolder(refreshDay)
    private val feed = MutableSharedFlow<CelebrationStep>()

    @BeforeTest
    fun setMain() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun resetMain() = Dispatchers.resetMain()

    /** Lecture seule : un chapitre valide la journée, qui est aussi parfaite. */
    private suspend fun readingOnly() {
        settings.update { Settings(onboardingDone = true, startDate = today, enabledGoals = setOf(GoalId.READING)) }
        refreshDay()
        holder.setUpToDate(true)
    }

    private val rewards = RewardActions(clock, player, refreshDay, gesture)

    private fun viewModel() = CelebrationViewModel(holder, rewards, setOf(CelebrationFeed { feed }))

    private fun TestScope.show(model: CelebrationViewModel): Job =
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.present() }

    private val CelebrationViewModel.full get() = assertIs<CelebrationScene.Full>(scene.value)

    private fun CelebrationViewModel.dismiss() = dismiss(assertNotNull(scene.value))

    @Test
    fun `les célébrations se suivent une à une, chacune vue dès qu'elle s'affiche`() = runTest {
        readingOnly()
        val model = viewModel()
        show(model)
        assertNull(model.scene.value)

        reading.addChapter()
        assertEquals(listOf(GoalId.READING), assertIs<CelebrationScene.Goals>(model.scene.value).goals)
        assertEquals(
            listOf("day_validated:$today", "day_perfect:$today", "badge_earned:PERFECT_DAY"),
            player.get().pendingCelebrations.map { it.key },
        )

        model.dismiss()
        assertEquals(Celebration.DayValidated(today, streak = 1), model.full.celebration)
        model.dismiss()
        assertEquals(Celebration.DayPerfect(today), model.full.celebration)
        assertNotNull(model.full.badge)
        assertEquals(emptyList(), player.get().pendingCelebrations)
        model.dismiss()
        assertNull(model.scene.value)

        // Une autre ouverture ne rejoue rien.
        show(viewModel().also { refreshDay(); assertNull(it.scene.value) })
    }

    @Test
    fun `rien ne s'affiche application masquée ou état périmé`() = runTest {
        readingOnly()
        holder.setUpToDate(false)
        val model = viewModel()
        reading.addChapter()
        assertNull(model.scene.value)
        show(model)
        assertNull(model.scene.value)
        holder.setUpToDate(true)
        assertNotNull(model.scene.value)
    }

    @Test
    fun `quitter l'application suspend la suite`() = runTest {
        readingOnly()
        val model = viewModel()
        val visible = show(model)
        reading.addChapter()
        visible.cancel()
        testScheduler.runCurrent()
        model.dismiss()
        assertNull(model.scene.value)
        show(model)
        assertIs<Celebration.DayValidated>(model.full.celebration)
    }

    @Test
    fun `un double appui ne saute pas de célébration`() = runTest {
        readingOnly()
        val model = viewModel()
        show(model)
        reading.addChapter()
        val goals = assertNotNull(model.scene.value)
        model.dismiss(goals)
        model.dismiss(goals)
        assertIs<Celebration.DayValidated>(model.full.celebration)
    }

    @Test
    fun `ouvrir le coffre montre son contenu et le crédite`() = runTest {
        readingOnly()
        val earnedOn = today.minusDays(1)
        player.update { it.copy(chests = listOf(Chest(earnedOn))) }
        player.enqueueCelebrations(listOf(Celebration.ChestAvailable(earnedOn)))
        val model = viewModel()
        show(model)
        refreshDay()

        model.openChest(model.full)
        val reward = assertNotNull(model.full.reward)
        assertEquals(reward, player.get().chests.single().reward)
        model.dismiss()
        assertNull(model.scene.value)
    }

    @Test
    fun `remettre le coffre à plus tard le laisse fermé`() = runTest {
        readingOnly()
        val earnedOn = today.minusDays(1)
        player.update { it.copy(chests = listOf(Chest(earnedOn))) }
        player.enqueueCelebrations(listOf(Celebration.ChestAvailable(earnedOn)))
        val model = viewModel()
        show(model)
        refreshDay()
        model.dismiss()
        assertNull(model.scene.value)
        assertNull(player.get().chests.single().openedOn)
    }

    /** La carte d'Aujourd'hui montre déjà le contenu. */
    @Test
    fun `un coffre ouvert depuis sa carte ne se montre pas en plein écran`() = runTest {
        readingOnly()
        val earnedOn = today.minusDays(1)
        player.update { it.copy(chests = listOf(Chest(earnedOn))) }
        player.enqueueCelebrations(listOf(Celebration.ChestAvailable(earnedOn)))
        val model = viewModel()
        rewards.openChest(earnedOn)
        show(model)
        assertNull(model.scene.value)
    }

    @Test
    fun `un coffre ouvert depuis sa carte ferme le plein écran qui l'annonçait`() = runTest {
        readingOnly()
        val earnedOn = today.minusDays(1)
        player.update { it.copy(chests = listOf(Chest(earnedOn))) }
        player.enqueueCelebrations(listOf(Celebration.ChestAvailable(earnedOn)))
        val model = viewModel()
        show(model)
        refreshDay()
        assertIs<Celebration.ChestAvailable>(model.full.celebration)
        rewards.openChest(earnedOn)
        assertNull(model.scene.value)
    }

    @Test
    fun `une demande de debug attend la fin de la scène en cours`() = runTest {
        readingOnly()
        val model = viewModel()
        show(model)
        feed.emit(CelebrationStep.Full(Celebration.LevelUp(today, 4)))
        feed.emit(CelebrationStep.Full(Celebration.FreezeEarned(today)))
        assertIs<Celebration.LevelUp>(model.full.celebration)
        model.dismiss()
        assertIs<Celebration.FreezeEarned>(model.full.celebration)
        assertEquals(emptyList(), player.get().pendingCelebrations)
    }
}
