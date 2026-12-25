package fr.saime.app.ui.settings.sport

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.domain.engine.sport.CycleEdit
import fr.saime.domain.engine.sport.DayCycle
import fr.saime.domain.engine.sport.SportCycleEngine
import fr.saime.domain.model.PausePeriod
import fr.saime.domain.model.SportCycle
import fr.saime.domain.model.SportStepType
import java.time.LocalDate
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "fr-w411dp-h891dp")
class SportSettingsContentTest {

    @get:Rule
    val compose = createComposeRule()

    private val today = LocalDate.of(2026, 12, 25)
    private var day by mutableStateOf(DayCycle(SportCycle(), position = 0))
    private var pause: PausePeriod? = null
    private val edits = mutableListOf<CycleEdit>()

    /** L'écran, qui applique chaque changement comme le fait le modèle de vue. */
    private fun show() = compose.setContent {
        SaimeTheme {
            val preview = SportCycleEngine.preview(day.cycle, day.position, today, pause = pause)
            SportSettingsContent(
                SportSettingsState(day, preview),
                onEdit = {
                    edits += it
                    day = it.applyTo(day)
                },
            )
        }
    }

    private fun steps() = day.cycle.steps

    private fun drag(description: String, rows: Float) {
        compose.onNodeWithContentDescription(description).performTouchInput {
            down(center)
            // Le premier mouvement franchit le seuil à partir duquel un geste est un glissement.
            moveBy(Offset(0f, viewConfiguration.touchSlop * if (rows < 0) -1 else 1))
            repeat(10) { moveBy(Offset(0f, 56.dp.toPx() * rows / 10)) }
            up()
        }
        compose.waitForIdle()
    }

    @Test
    fun `une etape ajoutee a la fin se remonte en tete par sa poignee`() {
        show()
        // La puce « Renfo » de la section d'ajout est la seule cliquable à porter ce nom.
        compose.onNode(hasText("Renfo") and hasClickAction())
            .performScrollTo().performClick()
        assertEquals(CycleEdit.Add(SportStepType.STRENGTH), edits.single())

        drag("Déplacer renfo, étape 4", rows = -3f)

        assertEquals(CycleEdit.Move(from = 3, to = 0), edits.last())
        assertEquals(
            listOf(SportStepType.STRENGTH, SportStepType.CARDIO, SportStepType.STRENGTH, SportStepType.REST),
            steps(),
        )
        assertEquals(1, day.position)
    }

    @Test
    fun `un glissement trop court ou au-dela de la liste reste dans le cycle`() {
        show()
        drag("Déplacer renfo, étape 2", rows = 0.3f)
        assertEquals(emptyList(), edits)

        drag("Déplacer renfo, étape 2", rows = 8f)
        assertEquals(CycleEdit.Move(from = 1, to = 2), edits.single())

        // La poignée répond encore après un changement.
        drag("Déplacer renfo, étape 3", rows = -1f)
        assertEquals(CycleEdit.Move(from = 2, to = 1), edits.last())
    }

    @Test
    fun `un lecteur d'ecran deplace une etape sans glisser`() {
        show()
        val actions = compose.onNodeWithContentDescription("Déplacer cardio, étape 1").fetchSemanticsNode()
            .config[SemanticsActions.CustomActions]
        assertEquals(listOf("Descendre"), actions.map { it.label })
        compose.runOnIdle { actions.single().action() }
        assertEquals(CycleEdit.Move(from = 0, to = 1), edits.single())
    }

    @Test
    fun `reprendre a une etape deplace le repere du jour`() {
        show()
        compose.onNodeWithContentDescription("Reprendre à cardio, étape 1").assertDoesNotExist()
        compose.onNodeWithContentDescription("Reprendre à renfo, étape 2").performClick()
        assertEquals(CycleEdit.ResumeAt(1), edits.single())
        compose.onNodeWithContentDescription("Reprendre à renfo, étape 2").assertDoesNotExist()
        compose.onNodeWithContentDescription("Reprendre à cardio, étape 1").assertExists()
        compose.onNodeWithContentDescription("Vendredi 25 décembre\u00A0: renfo").assertExists()
    }

    @Test
    fun `les etapes se retirent sauf la derniere`() {
        show()
        compose.onNodeWithContentDescription("Retirer repos, étape 3").assertIsEnabled().performClick()
        compose.onNodeWithContentDescription("Retirer cardio, étape 1").performClick()
        compose.onNodeWithContentDescription("Retirer renfo, étape 1").assertIsNotEnabled().performClick()
        compose.onNodeWithText("Ton cycle garde au moins une étape\u00A0: celle-ci ne se retire pas.").assertExists()
        assertEquals(listOf(SportStepType.STRENGTH), steps())
        assertEquals(2, edits.size)
    }

    @Test
    fun `l'apercu montre quatorze jours et les pauses`() {
        pause = PausePeriod(today, until = today.plusDays(1))
        show()
        listOf(
            "Vendredi 25 décembre\u00A0: pause",
            "Samedi 26 décembre\u00A0: pause",
            "Dimanche 27 décembre\u00A0: cardio",
            "Lundi 28 décembre\u00A0: renfo",
            "Mardi 29 décembre\u00A0: repos",
            "Jeudi 7 janvier\u00A0: repos",
        ).forEach { compose.onNodeWithContentDescription(it).assertExists() }
        compose.onAllNodesWithContentDescription("\u00A0: ", substring = true).assertCountEquals(14)
    }
}
