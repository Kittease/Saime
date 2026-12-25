package fr.saime.app.ui.goal.reading

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.domain.engine.day.ReadingDay
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "fr")
class ReadingInputTest {

    @get:Rule
    val compose = createComposeRule()

    private val owner = object : LifecycleOwner {
        override val lifecycle = LifecycleRegistry.createUnsafe(this)
    }

    private var day by mutableStateOf(ReadingDay(chapters = 0, total = 41, canRemove = false))
    private var book by mutableStateOf("")
    private val title = TextFieldState()
    private val saved = mutableListOf<String>()
    private var added = 0

    private fun show() {
        owner.lifecycle.currentState = Lifecycle.State.RESUMED
        compose.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                SaimeTheme {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        ReadingInput(
                            day,
                            book,
                            title,
                            onAdd = { added++ },
                            onRemove = {},
                            onSaveBook = {
                                saved += it
                                book = it.trim()
                            },
                        )
                    }
                }
            }
        }
    }

    @Test
    fun `le compteur, le total et le retrait suivent la journee`() {
        show()
        compose.onNodeWithText("0\u00A0chapitre").assertExists()
        compose.onNodeWithText("41 chapitres lus depuis le début").assertExists()
        compose.onNodeWithText("Retirer un chapitre").assertIsNotEnabled()
        compose.onNodeWithText("+1\u00A0chapitre").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(1, added) }

        day = ReadingDay(chapters = 2, total = 43, canRemove = true)
        compose.onNodeWithText("2\u00A0chapitres").assertExists()
        compose.onNodeWithText("Retirer un chapitre").assertIsEnabled()
    }

    @Test
    fun `valider au clavier enregistre le titre, qui s'affiche sans espaces superflus`() {
        show()
        val field = compose.onNode(hasSetTextAction())
        field.performScrollTo().performClick()
        field.performTextInput("Dune ")
        field.performImeAction()
        compose.runOnIdle {
            assertEquals(listOf("Dune "), saved)
            assertEquals("Dune", title.text.toString())
        }
    }

    @Test
    fun `quitter l'ecran en pleine saisie enregistre le titre`() {
        show()
        val field = compose.onNode(hasSetTextAction())
        field.performScrollTo().performClick()
        field.performTextInput("Dune")
        compose.runOnIdle { owner.lifecycle.currentState = Lifecycle.State.CREATED }
        compose.runOnIdle { assertEquals(listOf("Dune"), saved) }
    }

    @Test
    fun `la croix retire le livre en cours`() {
        book = "Dune"
        show()
        compose.onNodeWithContentDescription("Effacer le titre").performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(listOf(""), saved)
            assertEquals("", title.text.toString())
        }
    }
}
