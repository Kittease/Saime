package fr.saime.app.ui.onboarding

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import dagger.hilt.android.testing.HiltTestApplication
import fr.saime.app.ui.nav.Route
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.domain.engine.checkup.CheckFacts
import fr.saime.domain.engine.checkup.CheckItem
import fr.saime.domain.engine.checkup.Checkup
import fr.saime.domain.engine.checkup.WatchAppLink
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.OnboardingStep
import fr.saime.domain.model.Settings
import java.time.Instant
import java.time.LocalDate
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Le parcours sur de vrais réglages : chaque geste change l'état affiché. */
@RunWith(AndroidJUnit4::class)
@Config(application = HiltTestApplication::class, qualifiers = "fr-rFR-w384dp-h800dp")
class OnboardingContentTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val today = LocalDate.of(2026, 12, 25)
    private val everything = CheckItem.entries.toSet()

    private var state by mutableStateOf(OnboardingState(Settings(), phone(emptySet())))
    private val opened = mutableListOf<Route>()
    private val granted = mutableListOf<AccessGrant>()
    private var widgetRequests = 0
    private var finished = 0

    private fun phone(
        granted: Set<CheckItem>,
        watch: WatchAppLink = WatchAppLink.NOT_CONNECTED,
        widgetPlaced: Boolean = false,
    ) = PhoneState(Checkup.of(CheckFacts(watch, true, granted), Instant.EPOCH), widgetPlaced)

    private fun change(transform: (Settings) -> Settings) {
        state = state.copy(settings = transform(state.settings))
    }

    private val gestures = OnboardingGestures(
        goTo = { step -> change { it.copy(onboardingStep = step) } },
        edit = { edit -> change { edit.applyTo(it, today) } },
        open = { opened += it },
        commit = { days ->
            change { it.copy(streakCommitmentDays = days, onboardingStep = OnboardingStep.PERMISSIONS) }
        },
        grant = { granted += it },
        requestWidget = { widgetRequests++ },
        finish = { finished++ },
    )

    private fun show(step: OnboardingStep) {
        change { it.copy(onboardingStep = step) }
        compose.setContent { SaimeTheme(reducedMotion = true) { OnboardingContent(state, gestures) } }
    }

    private fun tap(text: String) = compose.onNodeWithText(text).performClick()
    private fun reveal(text: String) =
        compose.onNodeWithText(text, substring = true).performScrollTo().assertIsDisplayed()

    @Test
    fun `tout le parcours s'enchaine en passant chaque acces`() {
        show(OnboardingStep.WELCOME)
        compose.onNode(hasSetTextAction()).performClick()
        compose.onNode(hasSetTextAction()).performTextInput("Camille")
        tap("Commencer")
        assertEquals("Camille", state.settings.firstName)

        reveal("Bonjour Camille")
        tap("Continuer")
        reveal("Coucher visé")
        tap("Continuer")
        reveal("Camille, tu vises combien de jours")
        tap("14\u00A0jours")
        tap("Je m'engage")
        assertEquals(14, state.settings.streakCommitmentDays)
        tap("Passer pour l'instant")
        reveal("Démarrage automatique")
        tap("Continuer")
        reveal("À relier")
        tap("Plus tard")
        reveal("Pas encore ajouté")
        tap("Plus tard")
        reveal("+20\u00A0XP")
        reveal("Plus que 80\u00A0XP")
        tap("Terminer")
        assertEquals(1, finished)
    }

    @Test
    fun `la fleche et le retour du telephone ramenent a l'etape precedente`() {
        show(OnboardingStep.RHYTHM)
        compose.onNodeWithContentDescription("Étape 3 sur 9").assertIsDisplayed()
        compose.onNodeWithContentDescription("Retour").performClick()
        assertEquals(OnboardingStep.GOALS, state.settings.onboardingStep)
        compose.waitForIdle()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        assertEquals(OnboardingStep.WELCOME, state.settings.onboardingStep)
        compose.onNodeWithContentDescription("Retour").assertDoesNotExist()
    }

    @Test
    fun `chaque acces manquant dit les objectifs qu'il laisse vides`() {
        show(OnboardingStep.PERMISSIONS)
        reveal("sans cet accès\u00A0: Pas, Sommeil, Coucher.")
        reveal("sans cet accès\u00A0: Temps d'écran.")
        compose.onAllNodesWithText("Autoriser")[0].performScrollTo().performClick()
        compose.onAllNodesWithText("Autoriser")[1].performScrollTo().performClick()
        compose.onNodeWithText("Ouvrir le réglage").performScrollTo().performClick()
        assertEquals(listOf(AccessGrant.NOTIFICATIONS, AccessGrant.HEALTH, AccessGrant.USAGE), granted)
    }

    @Test
    fun `l'etat relu au retour remplace les boutons, un accord partiel se voit`() {
        show(OnboardingStep.PERMISSIONS)
        state = state.copy(phone = phone(everything - CheckItem.SLEEP))
        reveal("En partie")
        reveal("sans cet accès\u00A0: Sommeil, Coucher.")
        compose.onNodeWithText("Passer pour l'instant").assertIsDisplayed()

        state = state.copy(phone = phone(everything))
        compose.waitForIdle()
        assertEquals(4, compose.onAllNodesWithText("Accordé").fetchSemanticsNodes().size)
        compose.onNodeWithText("Autoriser").assertDoesNotExist()
        compose.onNodeWithText("Continuer").assertIsDisplayed()
    }

    @Test
    fun `les acces d'un objectif desactive ne sont pas demandes`() {
        change { it.copy(enabledGoals = setOf(GoalId.WATER, GoalId.READING)) }
        show(OnboardingStep.PERMISSIONS)
        compose.onNodeWithText("Notifications").assertExists()
        compose.onNodeWithText("Santé Connect").assertDoesNotExist()
        compose.onNodeWithText("Données d'utilisation").assertDoesNotExist()
    }

    @Test
    fun `le demarrage automatique n'est jamais annonce comme fait`() {
        state = state.copy(phone = phone(everything))
        show(OnboardingStep.BACKGROUND)
        reveal("À vérifier")
        compose.onAllNodesWithText("Ouvrir le réglage").fetchSemanticsNodes().let { assertEquals(1, it.size) }
        compose.onNodeWithText("Ouvrir le réglage").performClick()
        assertEquals(listOf(AccessGrant.AUTOSTART), granted)
    }

    @Test
    fun `le widget s'ajoute, ou s'explique si rien ne s'affiche`() {
        show(OnboardingStep.WIDGET)
        reveal("Ou à la main")
        tap("Ajouter le widget")
        assertEquals(1, widgetRequests)
        reveal("Rien ne s'est affiché")

        state = state.copy(phone = phone(emptySet(), widgetPlaced = true))
        reveal("Ajouté")
        compose.onNodeWithText("Ajouter le widget").assertDoesNotExist()
        compose.onNodeWithText("Continuer").assertIsDisplayed()
    }

    @Test
    fun `ne pas s'engager reste possible`() {
        show(OnboardingStep.COMMITMENT)
        tap("Pas maintenant")
        assertEquals(null, state.settings.streakCommitmentDays)
        assertEquals(OnboardingStep.PERMISSIONS, state.settings.onboardingStep)
    }

    @Test
    fun `les applications suivies et le cycle s'ouvrent depuis les objectifs`() {
        show(OnboardingStep.GOALS)
        compose.onNodeWithContentDescription("Ouvrir\u00A0: Applications suivies").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Ouvrir\u00A0: Cycle").performScrollTo().performClick()
        assertEquals(listOf<Route>(Route.AppsSettings, Route.SportSettings), opened)
    }
}
