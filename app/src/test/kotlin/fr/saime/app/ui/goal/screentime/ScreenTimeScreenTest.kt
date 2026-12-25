package fr.saime.app.ui.goal.screentime

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.domain.engine.screentime.AppScreenTime
import fr.saime.domain.model.DayOutcome
import fr.saime.domain.model.DaySummary
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalProgress
import fr.saime.domain.model.GoalStatus
import fr.saime.domain.model.TrackedApp
import java.time.LocalDate
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "fr")
class ScreenTimeScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val insta = TrackedApp("com.instagram.android", "Instagram", limitMinutes = 15)

    private fun day(status: GoalStatus): DaySummary {
        val goals = GoalId.entries.map {
            GoalProgress(it, if (it == GoalId.SCREEN_TIME) status else GoalStatus.PENDING, 0.0, 1.0, 0f, false)
        }
        return DaySummary(
            LocalDate.of(2026, 12, 25), goals, metCount = 0, activeCount = 7, threshold = 5,
            closed = false, paused = false, DayOutcome.IN_PROGRESS, xp = 0,
        )
    }

    private fun assertShown(vararg texts: String) =
        texts.forEach { compose.onNodeWithText(it, useUnmergedTree = true).assertExists() }

    private fun assertHidden(vararg texts: String) =
        texts.forEach { compose.onNodeWithText(it, useUnmergedTree = true).assertDoesNotExist() }

    @Test
    fun `le temps, la limite dépassée et l'accès coupé se lisent à l'écran`() {
        var state by mutableStateOf(
            ScreenTimeState(listOf(AppScreenTime(insta, 14.9)), day(GoalStatus.ON_TRACK), accessLost = false),
        )
        var opened = 0
        compose.setContent {
            SaimeTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    ScreenTimeContent(state, loadIcon = { null }, onOpenAccess = { opened++ }, onChoose = {})
                }
            }
        }
        assertShown("Instagram", "14\u00A0min sur 15\u00A0min")
        assertHidden("Limite dépassée", "Ouvrir les réglages")

        state = state.copy(apps = listOf(AppScreenTime(insta, 20.0)), today = day(GoalStatus.MISSED))
        assertShown(
            "20\u00A0min sur 15\u00A0min",
            "Limite dépassée",
            "Objectif raté. Tu peux encore valider la journée à 5/7.",
        )

        state = ScreenTimeState(listOf(AppScreenTime(insta, 3.0)), day(GoalStatus.ON_TRACK), accessLost = true)
        compose.onNodeWithText("La dernière mesure compte encore", substring = true).assertExists()
        assertHidden("Limite dépassée")

        state = ScreenTimeState(listOf(AppScreenTime(insta, null)), day(GoalStatus.UNKNOWN), accessLost = true)
        assertShown("Pas encore mesuré")
        compose.onNodeWithText("Saime a besoin de l'accès", substring = true).assertExists()
        compose.onNodeWithText("Ouvrir les réglages").performScrollTo().performClick()
        assertEquals(1, opened)
    }
}
