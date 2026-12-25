package fr.saime.app.ui.today

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.saime.app.ui.nav.Route
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.domain.engine.day.QuickAction
import fr.saime.domain.engine.day.TodayBoard
import fr.saime.domain.engine.mascot.MascotLine
import fr.saime.domain.engine.streak.GoalStreak
import fr.saime.domain.model.Entry
import fr.saime.domain.model.EntrySource
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.PausePeriod
import fr.saime.domain.model.Settings
import fr.saime.domain.repo.InMemoryDayRepository
import fr.saime.domain.repo.InMemoryEntryRepository
import fr.saime.domain.repo.InMemoryPlayerRepository
import fr.saime.domain.repo.InMemorySettingsRepository
import fr.saime.domain.time.FixedClock
import fr.saime.domain.usecase.RefreshDay
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "fr-rFR-w384dp-h500dp")
class TodayContentTest {

    @get:Rule
    val compose = createComposeRule()

    private val clock = FixedClock("2026-12-25T10:00")
    private val entries = InMemoryEntryRepository()
    private val settings = InMemorySettingsRepository()
    private val refreshDay = RefreshDay(
        clock, settings, entries, InMemoryDayRepository(), InMemoryPlayerRepository(),
        emptySet(), emptySet(),
    )

    private fun read(goal: GoalId? = null, value: Double = 1.0): TodayUiState = runBlocking {
        if (goal != null) {
            entries.put(
                Entry(goal = goal, date = clock.today(), at = clock.now(), value = value, source = EntrySource.MANUAL),
            )
        }
        val day = refreshDay()
        TodayUiState(
            day, MascotLine("test", "Bonjour."), TodayBoard.of(day.today, day.player.chests), Settings(), emptyList(), emptyList(),
        )
    }

    private var state by mutableStateOf(read())
    private val opened = mutableListOf<Route>()
    private val actions = mutableListOf<QuickAction>()

    private var restored = 0
    private var resumed = 0

    private fun show() = compose.setContent {
        SaimeTheme(reducedMotion = true) {
            TodayContent(
                state,
                refreshing = false,
                TodayGestures({}, { opened += it }, { actions += it }, {}, {}, {}, {}, { restored++ }, { resumed++ }),
            )
        }
    }

    @Test
    fun `le bouton d'une carte agit sans ouvrir le detail, la carte l'ouvre`() {
        show()
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Lecture"))
        compose.onNodeWithText("+1\u00A0chapitre").performClick()
        assertEquals(listOf(QuickAction.ADD_CHAPTER), actions)
        assertEquals(emptyList(), opened)
        compose.onNodeWithText("Lecture").performClick()
        assertEquals(listOf<Route>(Route.Goal(GoalId.READING)), opened)
    }

    @Test
    fun `sans acces aux statistiques, la carte du temps d'ecran le dit et mene aux reglages`() {
        state = read().copy(usageAccessLost = true)
        show()
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Temps d'écran"))
        compose.onNodeWithText("Accès à rétablir").assertIsDisplayed()
        compose.onNodeWithText("Réglages").performClick()
        assertEquals(1, restored)
        assertEquals(emptyList(), opened)
    }

    @Test
    fun `sans acces a Sante Connect, la carte des pas le dit et mene aux autorisations`() {
        state = read().copy(healthAccessLost = setOf(GoalId.STEPS))
        show()
        compose.onNodeWithText("Accès à rétablir").assertIsDisplayed()
        compose.onNodeWithText("Réglages").performClick()
        assertEquals(listOf<Route>(Route.SourcesSettings), opened)
        assertEquals(0, restored)
    }

    @Test
    fun `une nuit sous la cible est dite trop courte, pas ratee`() {
        state = read(GoalId.SLEEP_DURATION, 360.0)
        show()
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Nuit trop courte"))
        compose.onNodeWithText("Nuit trop courte").assertIsDisplayed()
        compose.onNodeWithText("Raté").assertDoesNotExist()
    }

    @Test
    fun `la carte du coucher parle de ce soir et donne le resultat d'hier`() {
        // Une nuit commencée à 2 h 45, le deuxième jour de Saime.
        runBlocking { settings.update { it.copy(startDate = clock.today().minusDays(1)) } }
        state = read(GoalId.BEDTIME, 885.0)
        show()
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Coucher"))
        listOf("Coucher visé\u00A0: 23\u00A0h\u00A000", "Ce soir", "Hier\u00A0: 2\u00A0h\u00A045, raté").forEach {
            compose.onNodeWithText(it).assertExists()
        }
    }

    @Test
    fun `un objectif rate montre son record, plus sa serie`() {
        val loaded = read(GoalId.SLEEP_DURATION, 360.0)
        val streaks = loaded.day.streak.goals + (GoalId.SLEEP_DURATION to GoalStreak(current = 3, best = 3, successRate = 1f))
        state = loaded.copy(day = loaded.day.copy(streak = loaded.day.streak.copy(goals = streaks)))
        show()
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Nuit trop courte"))
        compose.onNodeWithText("Record", substring = true).assertExists()
        compose.onNodeWithContentDescription("Série de 3\u00A0jours").assertDoesNotExist()
    }

    @Test
    fun `une journee en pause le dit et propose de reprendre`() {
        show()
        compose.onNodeWithText("Mode pause").assertDoesNotExist()
        compose.onNodeWithText("pour valider", substring = true).assertIsDisplayed()

        val day = state.day.copy(today = state.day.today.copy(paused = true))
        val pause = PausePeriod(clock.today(), until = clock.today().plusDays(9))
        state = state.copy(day = day, settings = Settings(pause = pause))
        compose.onNodeWithText("Ta série est conservée jusqu'au 3 janvier inclus.").assertIsDisplayed()
        compose.onNodeWithText("pour valider", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Reprendre").performClick()
        assertEquals(1, resumed)
    }

    @Test
    fun `le bouton du verre dit sa taille quand elle n'est pas celle d'habitude`() {
        show()
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Hydratation"))
        compose.onNodeWithText("+1\u00A0verre").assertExists()
        state = state.copy(settings = Settings(glassSizeMl = 330))
        compose.onNodeWithText("+1\u00A0verre (33\u00A0cL)").performClick()
        assertEquals(listOf(QuickAction.ADD_GLASS), actions)
    }

    @Test
    fun `la jauge s'accorde avec le nombre d'objectifs atteints`() {
        state = read(GoalId.READING)
        show()
        compose.onNodeWithContentDescription("1 objectif atteint sur 7, 5 pour valider").assertExists()
        state = read(GoalId.SPORT)
        compose.onNodeWithContentDescription("2 objectifs atteints sur 7, 5 pour valider").assertExists()
    }

    @Test
    fun `la carte du haut qui descend n'emporte pas le defilement`() {
        show()
        // Mascotte, jauge, pas, temps d'écran, puis lecture en haut de l'écran.
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(4)
        compose.onNodeWithText("Lecture").assertIsDisplayed()
        state = read(GoalId.READING)
        compose.waitForIdle()
        compose.onNodeWithText("Sport").assertIsDisplayed()
        compose.onNodeWithText("Sommeil").assertIsDisplayed()
    }
}
