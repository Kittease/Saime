package fr.saime.app.ui.nav

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.saime.domain.model.GoalId
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Règles de navigation, sur des écrans factices : elles ne dépendent pas du contenu des vrais écrans. */
@RunWith(AndroidJUnit4::class)
class NavControllerNavigatorTest {

    @get:Rule
    val compose = createComposeRule()

    private lateinit var controller: NavHostController
    private lateinit var navigator: NavControllerNavigator

    /** Un écran factice : son nom, et un compteur pour vérifier que son état est gardé. */
    @Composable
    private fun FakeScreen(name: String) {
        var taps by rememberSaveable { mutableIntStateOf(0) }
        Column {
            Text(name)
            Text("taps $taps", Modifier.clickable { taps++ })
        }
    }

    private fun start(route: Route = Route.Today) {
        compose.setContent {
            controller = rememberNavController()
            navigator = NavControllerNavigator(controller)
            NavHost(controller, startDestination = route) {
                composable<Route.Onboarding> { FakeScreen("onboarding") }
                composable<Route.Today> { FakeScreen("today") }
                composable<Route.Goal> { FakeScreen("goal ${it.toRoute<Route.Goal>().goalId}") }
                composable<Route.Journey> { FakeScreen("journey") }
                composable<Route.Recap> {
                    FakeScreen("recap ${it.toRoute<Route.Recap>().weekStart}")
                }
                composable<Route.Settings> { FakeScreen("settings") }
                composable<Route.SportSettings> { FakeScreen("sport") }
            }
        }
        compose.waitForIdle()
    }

    private fun act(block: NavControllerNavigator.() -> Unit) {
        compose.runOnIdle { navigator.block() }
        compose.waitForIdle()
    }

    private fun assertScreen(name: String, tab: AppTab?) {
        compose.onNodeWithText(name).assertIsDisplayed()
        compose.runOnIdle { assertEquals(tab, navigator.currentTab) }
    }

    /** Vrai si le retour du système quitterait l'application. */
    private fun assertAtRoot() = compose.runOnIdle { assertNull(controller.previousBackStackEntry) }

    @Test
    fun `chaque onglet garde son etat et sa sous-page`() {
        start()
        compose.onNodeWithText("taps 0").performClick()
        act { selectTab(AppTab.SETTINGS) }
        act { open(Route.SportSettings) }
        compose.onNodeWithText("taps 0").performClick()

        act { selectTab(AppTab.TODAY) }
        assertScreen("today", AppTab.TODAY)
        compose.onNodeWithText("taps 1").assertIsDisplayed()

        act { selectTab(AppTab.JOURNEY) }
        assertScreen("journey", AppTab.JOURNEY)

        act { selectTab(AppTab.SETTINGS) }
        assertScreen("sport", AppTab.SETTINGS)
        compose.onNodeWithText("taps 1").assertIsDisplayed()
    }

    @Test
    fun `retoucher l'onglet actif revient a sa racine`() {
        start()
        act { selectTab(AppTab.SETTINGS) }
        act { open(Route.SportSettings) }
        act { selectTab(AppTab.SETTINGS) }
        assertScreen("settings", AppTab.SETTINGS)
        assertAtRoot()
    }

    @Test
    fun `le retour ferme la sous-page puis laisse la racine de l'onglet`() {
        start()
        act { selectTab(AppTab.SETTINGS) }
        act { open(Route.SportSettings) }
        act { back() }
        assertScreen("settings", AppTab.SETTINGS)
        assertAtRoot()
        act { back() }
        assertScreen("settings", AppTab.SETTINGS)
    }

    @Test
    fun `ouvrir la route d'un onglet change d'onglet`() {
        start()
        act { open(Route.Journey) }
        assertScreen("journey", AppTab.JOURNEY)
        assertAtRoot()
    }

    @Test
    fun `un lien s'ouvre au-dessus d'Aujourd'hui sans perdre l'onglet quitte`() {
        start()
        act { selectTab(AppTab.SETTINGS) }
        act { open(Route.SportSettings) }
        act { openLink(Route.Goal(GoalId.WATER)) }
        assertScreen("goal WATER", AppTab.TODAY)

        act { openLink(Route.Recap(LocalDate.of(2026, 12, 21))) }
        assertScreen("recap 2026-12-21", AppTab.TODAY)
        act { back() }
        assertScreen("today", AppTab.TODAY)
        assertAtRoot()

        act { selectTab(AppTab.SETTINGS) }
        assertScreen("sport", AppTab.SETTINGS)
    }

    @Test
    fun `le lien Aujourd'hui revient a la racine de l'onglet`() {
        start()
        act { open(Route.Goal(GoalId.STEPS)) }
        act { openLink(Route.Today) }
        assertScreen("today", AppTab.TODAY)
        assertAtRoot()
    }

    @Test
    fun `la fin de l'accueil mene a Aujourd'hui sans retour possible`() {
        start(Route.Onboarding)
        act { enforceOnboarding(done = false) }
        assertScreen("onboarding", tab = null)
        act { enforceOnboarding(done = true) }
        assertScreen("today", AppTab.TODAY)
        assertAtRoot()
    }

    @Test
    fun `l'accueil redevenu necessaire remplace l'ecran courant`() {
        start()
        act { open(Route.Goal(GoalId.STEPS)) }
        act { enforceOnboarding(done = true) }
        assertScreen("goal STEPS", AppTab.TODAY)
        act { enforceOnboarding(done = false) }
        assertScreen("onboarding", tab = null)
        assertAtRoot()
    }
}
