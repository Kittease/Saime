package fr.saime.app.ui.recap

import androidx.compose.runtime.getValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.saime.app.sync.TodayStateHolder
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.domain.engine.recap.WeeklyPlans
import fr.saime.domain.model.ChosenPlan
import fr.saime.domain.model.Entry
import fr.saime.domain.model.EntrySource
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.Settings
import fr.saime.domain.repo.InMemoryDayRepository
import fr.saime.domain.repo.InMemoryEntryRepository
import fr.saime.domain.repo.InMemoryPlayerRepository
import fr.saime.domain.repo.InMemorySettingsRepository
import fr.saime.domain.time.FixedClock
import fr.saime.domain.usecase.RecapActions
import fr.saime.domain.usecase.RefreshDay
import fr.saime.domain.usecase.UserGesture
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** L'écran sur un vrai rafraîchissement, le dimanche 27 décembre à 19 h. Deux objectifs suivis : lecture et eau. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "fr-rFR-w384dp-h800dp")
class RecapScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val monday = LocalDate.of(2026, 12, 21)
    private val clock = FixedClock("2026-12-27T19:00")
    private val settings = InMemorySettingsRepository()
    private val entries = InMemoryEntryRepository()
    private val days = InMemoryDayRepository()
    private val player = InMemoryPlayerRepository()
    private val refreshDay = RefreshDay(clock, settings, entries, days, player, emptySet(), emptySet())

    private fun start(date: LocalDate) = runBlocking {
        settings.update {
            Settings(
                onboardingDone = true,
                startDate = date,
                enabledGoals = setOf(GoalId.READING, GoalId.WATER),
                validationThreshold = 1,
            )
        }
    }

    /** Objectif atteint les [count] premiers jours de la semaine du [week]. */
    private fun reach(goal: GoalId, week: LocalDate, count: Int, value: Double) = runBlocking {
        repeat(count) {
            val date = week.plusDays(it.toLong())
            val at = date.atTime(12, 0).atZone(clock.zone()).toInstant()
            entries.put(Entry(0, goal, date, at, value, EntrySource.MANUAL))
        }
    }

    private fun show(date: LocalDate) {
        runBlocking { refreshDay() }
        val actions = RecapActions(clock, player, UserGesture(clock, player, refreshDay))
        val viewModel = RecapViewModel(date, TodayStateHolder(refreshDay), days, actions)
        compose.setContent {
            SaimeTheme(reducedMotion = true) {
                val state by viewModel.state.collectAsStateWithLifecycle()
                state?.let { RecapContent(it, viewModel::choosePlan) }
            }
        }
        compose.waitUntil(5_000) { viewModel.state.value != null }
    }

    private fun scrollTo(text: String) =
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(text, substring = true))

    /** Eau 5 jours puis 2, lecture 1 jour puis 4. */
    private fun twoWeeks() {
        start(monday.minusWeeks(1))
        reach(GoalId.WATER, monday.minusWeeks(1), 5, 2_000.0)
        reach(GoalId.WATER, monday, 2, 2_000.0)
        reach(GoalId.READING, monday.minusWeeks(1), 1, 1.0)
        reach(GoalId.READING, monday, 4, 1.0)
    }

    @Test
    fun `chaque objectif a ses jours et une fleche dans le bon sens`() {
        twoWeeks()
        show(monday)
        scrollTo("Les flèches comparent")
        fun row(goal: String, days: String, change: String) = compose
            .onNode(hasText(goal) and hasText(days) and hasContentDescription(change))
            .assertExists()
        row("Lecture", "Atteint 4\u00A0jours sur 7", "3\u00A0jours de plus que la semaine précédente")
        row("Hydratation", "Atteint 2\u00A0jours sur 7", "3\u00A0jours de moins que la semaine précédente")
    }

    @Test
    fun `le meilleur progres et le plus faible sont mis en avant`() {
        twoWeeks()
        show(monday)
        scrollTo("Meilleur progrès")
        compose.onNode(hasText("Meilleur progrès") and hasText("Lecture")).assertExists()
        compose.onNode(hasText("À améliorer") and hasText("Hydratation")).assertExists()
    }

    @Test
    fun `un plan touche est retenu, un autre le remplace`() {
        twoWeeks()
        show(monday)
        val plans = WeeklyPlans.forGoal(GoalId.WATER)
        for (plan in plans.take(2)) {
            scrollTo("Plan pour la semaine du 28 décembre")
            compose.onNodeWithText(plan.text).performScrollTo().performClick()
            compose.waitUntil(5_000) {
                runBlocking { player.get().weeklyPlans } == listOf(ChosenPlan(monday, plan.id))
            }
            compose.waitForIdle()
            compose.onNodeWithText(plan.text).assertIsSelected()
        }
        compose.onNodeWithText(plans[0].text)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Selected, false))
        compose.onNodeWithText("Plan enregistré. Il s'affichera lundi sur Aujourd'hui.").assertExists()
    }

    @Test
    fun `le lundi matin, le bilan attend le coucher de dimanche`() {
        start(monday)
        runBlocking { settings.update { it.copy(enabledGoals = setOf(GoalId.READING, GoalId.BEDTIME)) } }
        clock.set(LocalDate.of(2026, 12, 28).atTime(8, 0).atZone(clock.zone()).toInstant())
        show(monday)
        compose.onNodeWithText("Le coucher de dimanche n'est pas encore connu", substring = true).assertExists()
    }

    @Test
    fun `premiere semaine, aucune fleche`() {
        start(monday.plusDays(5))
        show(monday)
        scrollTo("Hydratation")
        compose.onNodeWithText("Les flèches comparent", substring = true).assertDoesNotExist()
        assertEquals(0, compose.onAllNodesWithText("=").fetchSemanticsNodes().size)
    }

    @Test
    fun `une semaine sans rien, a venir ou d'avant les debuts, ne montre que la mascotte`() {
        start(monday)
        show(monday.plusWeeks(1))
        compose.onNodeWithText("Cette semaine n'a pas encore commencé", substring = true).assertExists()
        compose.onNodeWithText("Par objectif").assertDoesNotExist()
        assertEquals(0, compose.onAllNodes(isSelectable()).fetchSemanticsNodes().size)
    }

    @Test
    fun `un ancien bilan montre le plan choisi sans pouvoir le changer`() {
        start(monday.minusWeeks(3))
        val chosen = WeeklyPlans.forGoal(GoalId.WATER)[2]
        runBlocking { player.update { it.copy(weeklyPlans = listOf(ChosenPlan(monday.minusWeeks(3), chosen.id))) } }
        show(monday.minusWeeks(3).plusDays(2))
        scrollTo(chosen.text)
        assertEquals(0, compose.onAllNodes(isSelectable()).fetchSemanticsNodes().size)
    }
}
