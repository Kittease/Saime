package fr.saime.app.ui.celebration

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.saime.app.ui.components.SaimeButton
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.domain.engine.streak.RepairOffer
import fr.saime.domain.model.BadgeId
import fr.saime.domain.model.Celebration
import fr.saime.domain.model.ChestReward
import fr.saime.domain.model.GoalId
import java.time.LocalDate
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "fr-w411dp-h891dp")
class CelebrationLayerTest {
    @get:Rule
    val compose = createComposeRule()

    private val today = LocalDate.of(2026, 12, 25)
    private val facts = CelebrationFacts(
        today = today,
        level = 4,
        xpRemaining = 250,
        bestStreak = 17,
        freezeStock = 1,
        goals = GoalId.entries,
        repairOffer = null,
        comeback = false,
    )
    private var scene by mutableStateOf<CelebrationScene?>(null)
    private var behind by mutableIntStateOf(0)
    private val dismissed = mutableListOf<CelebrationScene>()

    private fun full(celebration: Celebration, facts: CelebrationFacts = this.facts, reward: ChestReward? = null, count: Int = 1) =
        CelebrationScene.Full(++lastId, celebration, badge = null, count, facts, reward)

    private var lastId = 0

    private fun show(first: CelebrationScene, reduced: Boolean = true) {
        scene = first
        compose.setContent {
            SaimeTheme(reducedMotion = reduced) {
                SaimeButton("Dessous", { behind++ }, Modifier.fillMaxSize())
                CelebrationLayer(scene, onOpenChest = { scene = it.copy(reward = ChestReward.Xp(23)) }, onDismiss = { dismissed += it })
            }
        }
    }

    private fun waitForGuard() = compose.mainClock.advanceTimeBy(1_000)

    @Test
    fun `chaque célébration a son titre, avec ou sans animations`() {
        val cases = listOf(
            full(Celebration.DayValidated(today, 7)) to "Journée validée",
            full(Celebration.DayPerfect(today)) to "Journée parfaite",
            full(Celebration.ChestAvailable(today.minusDays(1))) to "Coffre à ouvrir",
            full(Celebration.LevelUp(today, 4)) to "Niveau\u00A04",
            full(Celebration.StreakMilestone(today, 30)) to "30\u00A0jours d'affilée",
            full(Celebration.FreezeEarned(today)) to "Gel gagné",
            full(Celebration.FreezeUsed(today.minusDays(1), 12)) to "Un gel a protégé ta série",
            full(Celebration.FreezeUsed(today.minusDays(1), 12), count = 2) to "2\u00A0gels ont protégé ta série",
            full(Celebration.StreakRepaired(today, 5)) to "Série réparée",
            full(Celebration.StreakLost(today.minusDays(1), 12)) to "Ta série s'est arrêtée",
        ) + BadgeId.entries.map { full(Celebration.BadgeEarned(today, it)) to null }
        show(cases.first().first)
        for ((next, title) in cases) {
            scene = next
            compose.waitForIdle()
            if (title != null) compose.onNodeWithText(title).assertIsDisplayed()
        }
    }

    @Test
    fun `l'écran retient les appuis et ne se ferme pas sous un doigt pressé`() {
        compose.mainClock.autoAdvance = false
        show(full(Celebration.DayValidated(today, 7)))
        compose.mainClock.advanceTimeByFrame()
        compose.onNodeWithText("Continuer").performClick()
        assertEquals(emptyList(), dismissed)
        waitForGuard()
        compose.onNodeWithText("Continuer").performClick()
        assertEquals(listOf(scene), dismissed.toList())
        compose.onNodeWithText("Dessous").performClick()
        compose.mainClock.advanceTimeBy(500)
        assertEquals(0, behind)
    }

    @Test
    fun `le retour léger laisse passer les appuis puis s'efface seul`() {
        compose.mainClock.autoAdvance = false
        show(CelebrationScene.Goals(++lastId, listOf(GoalId.WATER), date = today, today = today), reduced = false)
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText("Hydratation\u00A0: objectif atteint").assertIsDisplayed()
        compose.onNodeWithText("Hier").assertDoesNotExist()
        compose.onNodeWithText("Dessous").performClick()
        compose.mainClock.advanceTimeBy(500)
        assertEquals(1, behind)
        assertEquals(emptyList(), dismissed)
        compose.mainClock.advanceTimeBy(2_000)
        assertEquals(1, dismissed.size)
    }

    @Test
    fun `un objectif gagné hier soir ne passe pas pour gagné aujourd'hui`() {
        compose.mainClock.autoAdvance = false
        val yesterday = today.minusDays(1)
        show(CelebrationScene.Goals(++lastId, listOf(GoalId.SCREEN_TIME), date = yesterday, today = today))
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText("Hier").assertIsDisplayed()
    }

    @Test
    fun `le coffre s'ouvre et montre son contenu`() {
        show(full(Celebration.ChestAvailable(today.minusDays(1))))
        compose.waitForIdle()
        waitForGuard()
        compose.onNodeWithText("Gagné par ta journée parfaite d'hier.").assertIsDisplayed()
        compose.onNodeWithText("Ouvrir le coffre").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("+23\u00A0XP").assertIsDisplayed()
        compose.onNodeWithText("Plus tard").assertDoesNotExist()
    }

    @Test
    fun `une série perdue montre le record et les deux offres`() {
        val offer = RepairOffer(lostStreak = 5, goalsNeeded = 6, lastChance = false)
        show(full(Celebration.StreakLost(today.minusDays(1), 5), facts.copy(repairOffer = offer, comeback = true)))
        compose.onNodeWithText("Record\u00A0: 17\u00A0jours").assertIsDisplayed()
        compose.onNodeWithText("Atteins 6 objectifs aujourd'hui ou demain pour la ramener à 5.").assertIsDisplayed()
        compose.onNodeWithText("XP doublé").assertIsDisplayed()
        compose.onNode(hasText("Hier")).assertIsDisplayed()
    }
}
