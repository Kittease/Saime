package fr.saime.app.ui.settings.goals

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.saime.app.ui.nav.Route
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.domain.engine.settings.GoalsEdit
import fr.saime.domain.engine.settings.TimeSetting
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalTargets
import fr.saime.domain.model.PausePeriod
import fr.saime.domain.model.Settings
import java.time.LocalDate
import java.time.LocalTime
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** L'écran sur les vraies règles : chaque geste est appliqué aux réglages affichés. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "fr-rFR-w384dp-h800dp")
class GoalsSettingsContentTest {

    @get:Rule
    val compose = createComposeRule()

    private val today = LocalDate.of(2026, 12, 25)
    private var settings by mutableStateOf(Settings())
    private val opened = mutableListOf<Route>()

    private fun show() = compose.setContent {
        SaimeTheme(reducedMotion = true) {
            GoalsSettingsContent(
                GoalsSettingsState(settings, today),
                onEdit = { settings = it.applyTo(settings, today) },
                onOpen = { opened += it },
            )
        }
    }

    private fun switch(name: String) = compose.onNode(isToggleable() and hasText(name))
    private fun shown(text: String) = compose.onNodeWithText(text, substring = true).performScrollTo()

    @Test
    fun `desactiver la lecture retire sa cible et borne le seuil a six`() {
        show()
        shown("1 chapitre")
        switch("Lecture").performScrollTo().performClick()
        switch("Lecture").assertIsOff()
        compose.onNodeWithText("1 chapitre").assertDoesNotExist()

        shown("Sur 6 objectifs actifs").assertIsDisplayed()
        compose.onNodeWithContentDescription("Augmenter\u00A0: Seuil de validation").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Augmenter\u00A0: Seuil de validation").assertIsNotEnabled()
        assertEquals(6, settings.validationThreshold)
    }

    @Test
    fun `le seuil s'arrete a un et la cible de pas a mille`() {
        settings = Settings(validationThreshold = 2, targets = GoalTargets(steps = 1_000))
        show()
        compose.onNodeWithContentDescription("Diminuer\u00A0: Seuil de validation").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Diminuer\u00A0: Seuil de validation").assertIsNotEnabled()
        assertEquals(1, settings.validationThreshold)
        compose.onNodeWithContentDescription("Diminuer\u00A0: Pas").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Augmenter\u00A0: Pas").assertIsEnabled()
    }

    @Test
    fun `le dernier objectif ne se desactive pas`() {
        settings = Settings(enabledGoals = setOf(GoalId.WATER))
        show()
        switch("Hydratation").performScrollTo().assertIsNotEnabled()
        shown("Garde au moins un objectif actif").assertIsDisplayed()
    }

    @Test
    fun `un coucher a midi ne s'enregistre pas`() {
        val saved = mutableListOf<LocalTime>()
        compose.setContent {
            SaimeTheme(reducedMotion = true) { TimeEditor(TimeSetting.BEDTIME, LocalTime.NOON) { saved += it } }
        }
        compose.onNodeWithText("Choisis une heure entre 20\u00A0h\u00A000 et 3\u00A0h\u00A000.").assertExists()
        compose.onNodeWithText("Enregistrer").assertIsNotEnabled()
    }

    @Test
    fun `un coucher raisonnable s'enregistre`() {
        val saved = mutableListOf<LocalTime>()
        compose.setContent {
            SaimeTheme(reducedMotion = true) { TimeEditor(TimeSetting.BEDTIME, LocalTime.of(0, 15)) { saved += it } }
        }
        compose.onNodeWithText("Enregistrer").assertIsEnabled().performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf(LocalTime.of(0, 15)), saved) }
    }

    @Test
    fun `la pause s'active, montre sa fin et se termine`() {
        show()
        switch("Mode pause").performScrollTo().performClick()
        assertEquals(PausePeriod(today), settings.pause)
        shown("Sans date de fin").assertIsDisplayed()

        settings = GoalsEdit.Pause(until = today.plusDays(9)).applyTo(settings, today)
        shown("3 janvier").assertIsDisplayed()
        shown("Retirer la date de fin").performClick()
        assertEquals(PausePeriod(today), settings.pause)

        switch("Mode pause").performScrollTo().performClick()
        assertEquals(null, settings.pause)
    }

    @Test
    fun `le prenom s'enregistre a la validation du clavier`() {
        show()
        val field = compose.onNode(hasSetTextAction())
        field.performScrollTo().performClick()
        field.performTextInput("Camille ")
        field.performImeAction()
        compose.runOnIdle { assertEquals("Camille", settings.firstName) }
    }

    @Test
    fun `les applications et le cycle ont leur propre page`() {
        show()
        compose.onNodeWithContentDescription("Ouvrir\u00A0: Applications suivies").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Ouvrir\u00A0: Ton cycle").performScrollTo().performClick()
        assertEquals(listOf<Route>(Route.AppsSettings, Route.SportSettings), opened)
    }
}
