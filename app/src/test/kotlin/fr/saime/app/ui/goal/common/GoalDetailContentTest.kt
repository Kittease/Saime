package fr.saime.app.ui.goal.common

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.domain.engine.history.GoalDay
import fr.saime.domain.engine.history.GoalDayResult
import fr.saime.domain.engine.history.GoalHistory
import fr.saime.domain.engine.streak.GoalStreak
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalProgress
import fr.saime.domain.model.GoalStatus
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "fr")
class GoalDetailContentTest {

    @get:Rule
    val compose = createComposeRule()

    private val today = LocalDate.of(2026, 12, 25)
    private val resources = ApplicationProvider.getApplicationContext<Context>().resources

    private fun water(daysAgo: Long, ml: Int, result: GoalDayResult) = GoalDay(
        today.minusDays(daysAgo),
        result,
        GoalProgress(
            GoalId.WATER,
            if (result == GoalDayResult.REACHED) GoalStatus.MET else GoalStatus.MISSED,
            value = ml.toDouble(),
            target = 2_000.0,
            ratio = ml / 2_000f,
            halfDone = false,
        ),
    )

    private fun untracked(daysAgo: Long) = GoalDay(today.minusDays(daysAgo), GoalDayResult.NO_DATA, progress = null)

    private fun state(vararg days: GoalDay, streak: GoalStreak = GoalStreak(0, 12, 0.633f)) = GoalDetailState(
        GoalHistory(GoalId.WATER, days.toList()),
        streak,
        ChartRange.WEEK,
        day = days.last(),
        chartDay = days.last(),
    )

    private fun show(initial: GoalDetailState) = compose.setContent {
        var state by remember { mutableStateOf(initial) }
        SaimeTheme {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                GoalDetailContent(
                    state,
                    onEditYesterday = {},
                    onShowRange = {},
                    onShowDay = { date -> state = state.copy(chartDay = state.history.day(date)!!) },
                    input = { Text("saisie du ${it.date}") },
                    extra = {},
                )
            }
        }
    }

    @Test
    fun `rien ne s'affiche tant que la saisie n'est pas lue`() {
        var read by mutableStateOf<String?>(null)
        val state = state(untracked(1), water(0, 1_000, GoalDayResult.OPEN))
        compose.setContent {
            GoalDetailBody(state, load = { read }) { loaded ->
                Text("saisie : $loaded")
                Text("statistiques")
            }
        }
        compose.onNodeWithText("statistiques").assertDoesNotExist()

        read = "5 verres"
        compose.onNodeWithText("saisie : 5 verres").assertIsDisplayed()
        compose.onNodeWithText("statistiques").assertIsDisplayed()
    }

    @Test
    fun `un objectif désactivé s'affiche sans attendre de saisie`() {
        compose.setContent {
            GoalDetailBody<String>(state(untracked(0)), load = { null }) { Text("statistiques") }
        }
        compose.onNodeWithText("statistiques").assertIsDisplayed()
    }

    @Test
    fun `une série à zéro est accompagnée du record et du taux`() {
        show(state(untracked(1), water(0, 1_000, GoalDayResult.OPEN)))
        listOf("Série", "0", "Record", "12", "Réussite", "63\u00A0%").forEach {
            compose.onNodeWithText(it, useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        }
    }

    @Test
    fun `un tap sur une barre montre la valeur du jour`() {
        show(state(untracked(2), water(1, 1_250, GoalDayResult.MISSED), water(0, 2_000, GoalDayResult.REACHED)))
        compose.onNodeWithContentDescription("Jeudi 24 décembre", substring = true).performScrollTo().performClick()
        compose.onNodeWithText("Jeudi 24 décembre").assertExists()
        compose.onNodeWithText("1,25\u00A0L · cible 2\u00A0L").assertExists()

        compose.onNodeWithContentDescription("Mercredi 23 décembre", substring = true).performClick()
        compose.onNodeWithText("Pas encore suivi ce jour-là").assertExists()
    }

    @Test
    fun `sur 30 jours, un tap choisit la barre touchée et pas sa voisine`() {
        val days = (29L downTo 0L).map { water(it, 1_000, GoalDayResult.MISSED) }
        show(state(*days.toTypedArray()).copy(range = ChartRange.MONTH))
        val missed = days.map { resources.dayTitle(it.date) }.filterNot { title ->
            compose.onNodeWithContentDescription("$title,", substring = true).performScrollTo().performClick()
            compose.onAllNodesWithText(title).fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(emptyList(), missed)
    }

    @Test
    fun `hier n'est proposé que s'il est modifiable`() {
        show(state(untracked(1), water(0, 0, GoalDayResult.OPEN)))
        compose.onNodeWithText("Hier").assertDoesNotExist()
        compose.onNodeWithText("saisie du 2026-12-25").assertExists()
    }

    @Test
    fun `une nuit sous la cible est dite trop courte sous l'anneau et sur la courbe`() {
        val night = GoalProgress(GoalId.SLEEP_DURATION, GoalStatus.MISSED, 360.0, 450.0, ratio = 0.8f, halfDone = true)
        val day = GoalDay(today, GoalDayResult.MISSED, night)
        show(state(day).copy(history = GoalHistory(GoalId.SLEEP_DURATION, listOf(day))))
        assertEquals(2, compose.onAllNodesWithText("Nuit trop courte").fetchSemanticsNodes().size)
        compose.onNodeWithText("En cours").assertDoesNotExist()
    }

    @Test
    fun `sans accès à la mesure, la puce le dit tant que l'objectif l'attend, et seulement aujourd'hui`() {
        fun night(status: GoalStatus, date: LocalDate = today) = GoalDay(
            date,
            if (status == GoalStatus.MET) GoalDayResult.REACHED else GoalDayResult.OPEN,
            GoalProgress(GoalId.SLEEP_DURATION, status, 0.0, 450.0, ratio = 0f, halfDone = false),
        )

        fun lost(vararg days: GoalDay) = state(*days).copy(sourceLost = true)
        val waiting = lost(night(GoalStatus.UNKNOWN))
        assertTrue(waiting.accessLost)
        assertFalse(waiting.copy(sourceLost = false).accessLost)
        assertFalse(lost(night(GoalStatus.MET)).accessLost)
        val yesterday = night(GoalStatus.UNKNOWN, today.minusDays(1))
        assertFalse(lost(yesterday, night(GoalStatus.UNKNOWN)).copy(day = yesterday).accessLost)

        show(waiting)
        compose.onNodeWithText("Accès à rétablir").assertExists()
    }

    @Test
    fun `les couchers se rangent par soirée, celui d'hier attend sa nuit et celui de ce soir est à venir`() {
        fun evening(date: LocalDate, status: GoalStatus) =
            GoalDay(date, GoalDayResult.OPEN, GoalProgress(GoalId.BEDTIME, status, 0.0, 660.0, ratio = 0f, halfDone = false))

        val eve = evening(today.minusDays(1), GoalStatus.UNKNOWN)
        val tonight = evening(today, GoalStatus.PENDING)
        val state = state(eve, tonight).copy(history = GoalHistory(GoalId.BEDTIME, listOf(eve, tonight)))
        // Le coucher d'hier s'attend encore ce matin : l'accès perdu le concerne aussi.
        assertTrue(state.copy(day = eve, sourceLost = true).accessLost)

        show(state)
        listOf("Ce soir", "Hier soir", "Vendredi 25 décembre au soir", "Coucher visé\u00A0: 23\u00A0h\u00A000").forEach {
            compose.onNodeWithText(it).assertExists()
        }
        // Sous l'anneau, sous la courbe et dans la légende.
        assertEquals(3, compose.onAllNodesWithText("À venir").fetchSemanticsNodes().size)
        compose.onNodeWithContentDescription("Jeudi 24 décembre au soir", substring = true).performScrollTo().performClick()
        compose.onNodeWithText("Jeudi 24 décembre au soir").assertExists()
        compose.onNodeWithContentDescription("En attente de la nuit", substring = true).assertExists()
    }

    @Test
    fun `une nuit jamais reçue ou en pause garde son libellé`() {
        val none = GoalProgress(GoalId.SLEEP_DURATION, GoalStatus.MISSED, 0.0, 450.0, ratio = 0f, halfDone = false)
        val paused = GoalDay(today, GoalDayResult.PAUSED, none.copy(value = 360.0))
        val state = state(GoalDay(today.minusDays(1), GoalDayResult.MISSED, none), paused)
        show(state.copy(history = state.history.copy(goal = GoalId.SLEEP_DURATION)))
        compose.onNodeWithContentDescription("Raté", substring = true).assertExists()
        compose.onNodeWithContentDescription("En pause", substring = true).assertExists()
    }

    @Test
    fun `un objectif désactivé n'a pas de saisie`() {
        show(state(water(1, 0, GoalDayResult.MISSED), untracked(0)))
        compose.onNodeWithText("Objectif désactivé").assertExists()
        compose.onNodeWithText("saisie du 2026-12-25").assertDoesNotExist()
    }

    @Test
    fun `chaque objectif écrit ses valeurs dans son unité`() {
        val written = mapOf(
            GoalId.SCREEN_TIME to 65.0,
            GoalId.READING to 1.0,
            GoalId.SPORT to 2.0,
            GoalId.SLEEP_DURATION to 470.0,
            GoalId.BEDTIME to 750.0,
            GoalId.WATER to 750.0,
        ).map { (goal, value) -> resources.goalValue(goal, value) }
        assertEquals(listOf("1\u00A0h\u00A005", "1\u00A0chapitre", "2\u00A0séances", "7\u00A0h\u00A050", "0\u00A0h\u00A030", "75\u00A0cL"), written)
        assertEquals("45\u00A0min", resources.duration(45))
        assertEquals("2\u00A0L", resources.volume(2_000.0))
        // L'espace des milliers est insécable.
        assertEquals("10 000 pas", resources.goalValue(GoalId.STEPS, 10_000.0).replace(Regex("[\\u00A0\\u202F]"), " "))
    }
}
