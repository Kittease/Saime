package fr.saime.app.ui.goal.screentime

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.saime.app.data.usage.InstalledApp
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.domain.model.TrackedApp
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "fr")
class TrackedAppsScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val insta = TrackedApp("com.instagram.android", "Instagram", limitMinutes = 15)
    private val youtube = InstalledApp("com.google.android.youtube", "YouTube")
    private val meteo = InstalledApp("fr.meteo", "Météo")
    private val choices = AppChoices(listOf(insta), listOf(meteo, youtube))

    private fun show(content: @Composable () -> Unit) = compose.setContent { SaimeTheme { content() } }

    @Test
    fun `la recherche ignore les accents et les majuscules`() {
        assertEquals(AppChoices(emptyList(), listOf(meteo)), choices.matching(" METEO "))
        assertEquals(AppChoices(listOf(insta), emptyList()), choices.matching("gram"))
        assertEquals(choices, choices.matching("  "))
        assertEquals(TrackedApp(youtube.packageName, "YouTube", limitMinutes = 30), choices.find(youtube.packageName))
        assertEquals(insta, choices.find(insta.packageName))
    }

    @Test
    fun `chercher une application puis la suivre`() {
        val tracked = mutableListOf<TrackedApp>()
        show { TrackedAppsContent(choices, loadIcon = { null }, onTrack = { tracked += it }, onUntrack = {}) }
        compose.onNodeWithText("15\u00A0min par jour", useUnmergedTree = true).assertExists()

        compose.onNode(hasSetTextAction()).performTextInput("you")
        compose.onNodeWithText("Instagram", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText("YouTube", useUnmergedTree = true).performClick()
        compose.onNodeWithText("Suivre cette application").performScrollTo().performClick()

        assertEquals(listOf(TrackedApp(youtube.packageName, "YouTube", limitMinutes = 30)), tracked)
        compose.onNodeWithText("Instagram", useUnmergedTree = true).assertExists()
    }

    @Test
    fun `suivre une application la montre aussitôt parmi les suivies, même depuis une recherche`() {
        val installed = listOf(youtube) + List(40) { InstalledApp("fr.app$it", "Appli $it") }
        var current by mutableStateOf(AppChoices(listOf(insta), installed))
        show {
            TrackedAppsContent(
                current,
                loadIcon = { null },
                onTrack = { app ->
                    current = AppChoices(current.tracked + app, installed.filter { it.packageName != app.packageName })
                },
                onUntrack = {},
            )
        }
        compose.onNode(hasSetTextAction()).performTextInput("you")
        compose.onNodeWithText("YouTube", useUnmergedTree = true).performClick()
        compose.onNodeWithText("Suivre cette application").performScrollTo().performClick()

        compose.onNodeWithText("Suivies").assertIsDisplayed()
        compose.onNodeWithText("30\u00A0min par jour", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun `deux applications du même nom se distinguent par leur identifiant`() {
        val modified = InstalledApp("app.revanced.android.youtube", "YouTube")
        show { TrackedAppsContent(AppChoices(listOf(insta), listOf(modified, youtube)), { null }, {}, {}) }

        compose.onNodeWithText(modified.packageName, useUnmergedTree = true).assertExists()
        compose.onNodeWithText(youtube.packageName, useUnmergedTree = true).assertExists()
        compose.onNodeWithText(insta.packageName, useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun `changer la limite ou ne plus suivre`() {
        val saved = mutableListOf<Int>()
        var untracked = 0
        show {
            LimitEditor(insta, tracked = true, last = true, { null }, onSave = { saved += it }, { untracked++ })
        }
        compose.onNodeWithText("+5\u00A0min").performClick()
        compose.onNodeWithText("Enregistrer").performScrollTo().performClick()
        compose.onNodeWithText("30\u00A0min").performClick()
        compose.onNodeWithText("−5\u00A0min").performClick()
        compose.onNodeWithText("Enregistrer").performScrollTo().performClick()
        assertEquals(listOf(20, 25), saved)

        compose.onNodeWithText("Dernière application suivie", substring = true).assertExists()
        compose.onNodeWithText("Ne plus suivre").performScrollTo().performClick()
        assertEquals(1, untracked)
    }
}
