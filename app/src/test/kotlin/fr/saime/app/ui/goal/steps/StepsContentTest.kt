package fr.saime.app.ui.goal.steps

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.domain.engine.day.StepsDay
import java.time.LocalDateTime
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "fr")
class StepsContentTest {

    @get:Rule
    val compose = createComposeRule()

    private val fresh = StepsDay(6_200, 10_000, LocalDateTime.parse("2026-12-25T14:05"), stale = false)
    private val nothing = StepsDay(steps = null, target = 10_000, lastDataAt = null, stale = true)

    private var day by mutableStateOf(fresh)
    private var canRead by mutableStateOf(true)
    private var refused by mutableStateOf(false)
    private var installed by mutableStateOf(true)
    private val clicks = mutableListOf<String>()

    private fun show() = compose.setContent {
        SaimeTheme {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                val openMiFitness: () -> Unit = { clicks += "Mi Fitness" }
                StepsContent(
                    day,
                    canRead,
                    refused,
                    onRequestAccess = { clicks += "demande" },
                    onOpenHealthConnect = { clicks += "Santé Connect" },
                    onOpenSources = { clicks += "Autorisations" },
                    onOpenMiFitness = openMiFitness.takeIf { installed },
                )
            }
        }
    }

    /** Le séparateur de milliers français est une espace fine insécable, comme d'autres espaces du texte. */
    private fun text(expected: String) = compose.onNode(
        SemanticsMatcher("texte « $expected »") { node ->
            node.config.getOrElse(SemanticsProperties.Text) { emptyList() }
                .any { it.text.replace(Regex("[\\u00A0\\u202F]"), " ") == expected }
        },
    )

    @Test
    fun `une donnee recente montre le total, le reste et son heure, sans conseil`() {
        show()
        text("6 200 / 10 000 pas").assertExists()
        text("Encore 3 800 pas, environ 35 min de marche").assertExists()
        text("Dernière donnée reçue à 14 h 05").assertExists()
        text("Ouvrir Mi Fitness").assertDoesNotExist()
        text("Autoriser").assertDoesNotExist()

        day = fresh.copy(steps = 10_400)
        text("Objectif atteint !").assertExists()
    }

    @Test
    fun `une donnee ancienne propose d'ouvrir Mi Fitness, s'il est installe`() {
        day = fresh.copy(stale = true)
        show()
        compose.onNodeWithText("Ouvrir Mi Fitness").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf("Mi Fitness"), clicks) }

        installed = false
        text("Ouvrir Mi Fitness").assertDoesNotExist()
        compose.onNodeWithText("n'est pas installé", substring = true).assertExists()
    }

    @Test
    fun `sans donnee aujourd'hui, pas de zero mais l'heure d'hier`() {
        day = nothing.copy(lastDataAt = LocalDateTime.parse("2026-12-24T22:30"))
        show()
        text("Aucun pas reçu aujourd'hui").assertExists()
        text("Dernière donnée reçue hier à 22 h 30").assertExists()
        text("0 / 10 000 pas").assertDoesNotExist()
        text("Ouvrir Mi Fitness").assertExists()
    }

    @Test
    fun `sans autorisation, l'ecran explique quoi faire a la place du total`() {
        day = nothing
        canRead = false
        show()
        text("Je ne vois pas tes pas").assertExists()
        text("Aucun pas reçu aujourd'hui").assertDoesNotExist()
        text("Ouvrir Mi Fitness").assertDoesNotExist()
        text("Ouvrir Santé Connect").assertDoesNotExist()
        compose.onNodeWithText("Autoriser").performScrollTo().performClick()

        refused = true
        compose.onNodeWithText("Ouvrir Santé Connect").performScrollTo().performClick()
        compose.onNodeWithText("Autorisations et sources").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf("demande", "Santé Connect", "Autorisations"), clicks) }
    }

    @Test
    fun `une mesure deja recue reste affichee sans autorisation`() {
        canRead = false
        show()
        text("6 200 / 10 000 pas").assertExists()
        text("Je ne vois pas tes pas").assertExists()
    }
}
