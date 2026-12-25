package fr.saime.app.ui.goal.water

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
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.domain.engine.day.WaterDay
import fr.saime.domain.model.Entry
import fr.saime.domain.model.EntrySource
import fr.saime.domain.model.GoalId
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "fr")
class WaterInputTest {

    @get:Rule
    val compose = createComposeRule()

    private val date = LocalDate.of(2026, 12, 25)

    private fun day(count: Int, glassSizeMl: Int = 250, enteredOn: LocalDate = date): WaterDay {
        val entries = List(count) {
            val at = enteredOn.atTime(9 + it, 5).toInstant(ZoneOffset.UTC)
            Entry(it + 1L, GoalId.WATER, date, at, value = 250.0, EntrySource.MANUAL)
        }
        return WaterDay.of(date, entries, targetMl = 2_000.0, glassSizeMl, ZoneOffset.UTC)
    }

    @Test
    fun `les verres, le reste a boire et la liste suivent la journee`() {
        var day by mutableStateOf(day(0))
        var added = 0
        compose.setContent {
            SaimeTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    WaterInput(day, onAdd = { added++ }, onUndo = {})
                }
            }
        }
        compose.onNodeWithText("Annuler le dernier verre").assertIsNotEnabled()
        compose.onNodeWithText("Encore 8 verres").assertExists()
        compose.onNodeWithText("+1\u00A0verre (25\u00A0cL)").performScrollTo().performClick()
        assertEquals(1, added)

        day = day(3)
        compose.onNodeWithText("Annuler le dernier verre").assertIsEnabled()
        compose.onNodeWithContentDescription("Verres pleins\u00A0: 3 sur 8").assertExists()
        compose.onAllNodesWithText("25\u00A0cL", substring = false, useUnmergedTree = true)
            .fetchSemanticsNodes().let { assertEquals(3, it.size) }
        compose.onNodeWithText("11\u00A0h\u00A005", useUnmergedTree = true).assertExists()

        day = day(7)
        compose.onNodeWithText("Encore 1 verre").assertExists()
        day = day(9)
        compose.onNodeWithText("Objectif atteint").assertExists()
        compose.onNodeWithContentDescription("Verres pleins\u00A0: 9 sur 9").assertExists()

        day = day(1, glassSizeMl = 500, enteredOn = date.plusDays(1))
        compose.onNodeWithText("+1\u00A0verre (50\u00A0cL)").assertExists()
        compose.onNodeWithText("Noté aujourd'hui à 9\u00A0h\u00A005", useUnmergedTree = true).assertExists()
    }
}
