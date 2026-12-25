package fr.saime.app.ui.settings.data

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.domain.backup.BackupPreview
import java.time.LocalDate
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "fr-w411dp-h891dp")
class DataSettingsContentTest {
    @get:Rule
    val compose = createComposeRule()

    private val today = LocalDate.of(2026, 12, 25)
    private val preview = BackupPreview(
        exportedOn = today,
        period = LocalDate.of(2026, 12, 1)..today,
        dayCount = 25,
        entryCount = 1,
        streak = 5,
        level = 6,
        isOutdated = false,
    )
    private val actions = mutableListOf<String>()

    private fun show(preview: BackupPreview) = compose.setContent {
        SaimeTheme { ImportPreview(preview, { actions += "importer" }, { actions += "annuler" }) }
    }

    @Test
    fun `l'aperçu montre la période, la série et le niveau, et attend une réponse`() {
        show(preview)

        for (text in listOf("1er décembre 2026 au 25 décembre 2026", "5\u00A0jours", "6", "25\u00A0jours, 1 mesure")) {
            compose.onNodeWithText(text).assertIsDisplayed()
        }
        compose.onNodeWithText("n'y est pas", substring = true).assertDoesNotExist()
        assertEquals(emptyList(), actions)

        compose.onNodeWithText("Annuler").performClick()
        compose.onNodeWithText("Remplacer les données").performClick()
        assertEquals(listOf("annuler", "importer"), actions)
    }

    @Test
    fun `un export ancien ou vide le dit`() {
        show(preview.copy(period = null, isOutdated = true))

        compose.onNodeWithText("Aucune journée").assertIsDisplayed()
        compose.onNodeWithText("après le 25 décembre 2026", substring = true).assertIsDisplayed()
    }

    @Test
    fun `pendant un import, les boutons attendent`() {
        compose.setContent { SaimeTheme { DataSettingsContent(DataSettingsState(busy = true), {}, {}) } }

        compose.onNodeWithText("Exporter les données").assertIsNotEnabled()
        compose.onNodeWithText("Choisir un fichier").assertIsNotEnabled()
    }
}
