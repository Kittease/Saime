package fr.saime.app.ui.goal.sport

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.domain.engine.sport.DayCycle
import fr.saime.domain.engine.sport.SessionInput
import fr.saime.domain.engine.sport.SportDay
import fr.saime.domain.model.Entry
import fr.saime.domain.model.EntryMeta
import fr.saime.domain.model.EntrySource
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.SportCycle
import fr.saime.domain.model.SportStepType
import fr.saime.domain.model.Suggestion
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "fr")
class SportScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val date = LocalDate.of(2026, 12, 25)

    private fun session(type: SportStepType, minutes: Int = 0, key: String? = null) = Entry(
        type.ordinal + 1L, GoalId.SPORT, date, date.atTime(18, 5).toInstant(ZoneOffset.UTC), minutes.toDouble(),
        EntrySource.MANUAL, key, mapOf(EntryMeta.TYPE to type.name),
    )

    private fun day(position: Int, vararg entries: Entry) =
        SportDay.of(date, entries.toList(), DayCycle(SportCycle(), position), ZoneOffset.UTC)

    private fun assertShown(vararg texts: String) =
        texts.forEach { compose.onNodeWithText(it, useUnmergedTree = true).assertExists() }

    @Test
    fun `l'etape du jour, ses boutons et ses seances suivent la journee`() {
        var day by mutableStateOf(day(0))
        var today by mutableStateOf(true)
        val removed = mutableListOf<Long>()
        compose.setContent {
            SaimeTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    CycleSection(day, today, onEditCycle = {})
                    SessionInputs(day, onDone = {}, onChoose = {}, onRemove = { removed += it })
                }
            }
        }
        assertShown("Aujourd'hui\u00A0: cardio", "Préciser le type et la durée", "Modifier")
        compose.onNodeWithText("Séance faite").assertIsEnabled()

        day = day(0, session(SportStepType.STRENGTH, minutes = 45, key = "hc"))
        assertShown("Renfo, 45\u00A0min", "18\u00A0h\u00A005, vue par ta montre", "Objectif atteint, mais ton cardio reste à faire.")
        compose.onNodeWithText("Séance faite").assertIsEnabled()

        day = day(0, session(SportStepType.CARDIO))
        assertShown("Séance faite. Prochaine étape\u00A0: renfo.", "18\u00A0h\u00A005", "Ajouter une autre séance")
        compose.onNodeWithText("Séance faite").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Supprimer la séance").performScrollTo().performClick()
        assertEquals(listOf(1L), removed)

        day = day(2, session(SportStepType.CARDIO))
        assertShown("Aujourd'hui\u00A0: repos", "Bonus", "Ajouter une séance bonus")
        compose.onNodeWithText("Séance faite").assertDoesNotExist()

        day = day(1)
        today = false
        assertShown("Hier\u00A0: renfo", "Tu peux encore noter la séance d'hier.")
        compose.onNodeWithText("Modifier").assertDoesNotExist()
    }

    @Test
    fun `la saisie enregistre le type et la duree choisis`() {
        val saved = mutableListOf<SessionInput>()
        compose.setContent { SaimeTheme { SessionEditor(SportStepType.CARDIO, onSave = { saved += it }) } }
        fun tap(text: String) = compose.onNodeWithText(text).performScrollTo().performClick()

        compose.onNodeWithText("−5\u00A0min").assertIsNotEnabled()
        tap("Enregistrer")
        tap("Renfo")
        tap("45\u00A0min")
        tap("+5\u00A0min")
        tap("Enregistrer")

        assertEquals(listOf(SessionInput(SportStepType.CARDIO), SessionInput(SportStepType.STRENGTH, 50)), saved)
    }

    @Test
    fun `une seance de la montre se valide avec le type propose ou un autre`() {
        val accepted = mutableListOf<SportStepType>()
        val at = date.atTime(18, 0).toInstant(ZoneOffset.UTC)
        val suggestion = Suggestion("hc", date, at, 32, SportStepType.STRENGTH, activity = "course")
        compose.setContent {
            SaimeTheme { WatchSessionCard(suggestion, date, onAccept = { accepted += it }, onDismiss = {}) }
        }
        assertShown("Course, 32\u00A0min. Valider le renfo\u00A0?")
        compose.onNodeWithText("Valider").performClick()
        compose.onNodeWithText("Cardio").performClick()
        assertShown("Course, 32\u00A0min. Valider le cardio\u00A0?")
        compose.onNodeWithText("Valider").performClick()

        assertEquals(listOf(SportStepType.STRENGTH, SportStepType.CARDIO), accepted)
    }
}
