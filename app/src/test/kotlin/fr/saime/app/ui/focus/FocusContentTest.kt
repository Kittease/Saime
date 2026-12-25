package fr.saime.app.ui.focus

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.saime.app.ui.settings.focus.FocusSettingsContent
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.domain.engine.focus.FocusAction
import fr.saime.domain.engine.focus.FocusPhase
import fr.saime.domain.engine.focus.FocusStatus
import fr.saime.domain.model.FocusSegmentKind
import fr.saime.domain.model.FocusSegmentKind.FOCUS
import fr.saime.domain.model.FocusSegmentKind.LONG_BREAK
import fr.saime.domain.model.FocusSegmentKind.SHORT_BREAK
import fr.saime.domain.model.FocusSettings
import fr.saime.domain.model.FocusStep
import fr.saime.domain.model.PlantStage
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** La page du minuteur dans chacun de ses états, le bouton d'Aujourd'hui et les réglages. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "fr-rFR-w411dp-h914dp")
class FocusContentTest {
    @get:Rule
    val compose = createComposeRule()

    private val actions = mutableListOf<FocusAction>()
    private var state by mutableStateOf(state(FocusPhase.IDLE, null))

    private fun status(phase: FocusPhase, kind: FocusSegmentKind?, number: Int = 2) = FocusStatus(
        phase = phase,
        step = kind?.let { FocusStep(it, number) },
        cycleLength = 4,
        planned = Duration.ofMinutes(25),
        remaining = Duration.ofSeconds(1_499),
        endsAt = Instant.parse("2026-12-25T13:25:00Z").takeIf { phase == FocusPhase.RUNNING },
    )

    private fun state(phase: FocusPhase, kind: FocusSegmentKind?, number: Int = 2, completed: Int = 0) = FocusUiState(
        status(phase, kind, number), FocusSettings(), completed, ZoneId.of("Europe/Paris"), PlantStage.SPROUT,
    )

    private fun show() = compose.setContent {
        SaimeTheme(reducedMotion = true) { FocusContent(state, FocusEvents(onAction = { actions += it })) }
    }

    @Test
    fun `avant de démarrer, les durées, le compte du jour et le départ`() {
        state = state(FocusPhase.IDLE, null, completed = 3)
        show()
        compose.onNodeWithText("3 focus terminés aujourd'hui").assertIsDisplayed()
        compose.onNodeWithContentDescription("Pause longue\u00A0: 15\u00A0min").assertIsDisplayed()
        compose.onNodeWithText("Démarrer le focus").performClick()
        assertEquals(listOf(FocusAction.START), actions)
        state = state(FocusPhase.IDLE, null)
        compose.onNodeWithText("Aucun focus terminé aujourd'hui").assertIsDisplayed()
    }

    @Test
    fun `pendant un focus, son rang, son heure de fin et ses gestes`() {
        state = state(FocusPhase.RUNNING, FOCUS)
        show()
        compose.onNodeWithText("Focus 2 sur 4").assertIsDisplayed()
        compose.onNodeWithContentDescription("Reste 24\u00A0min\u00A059\u00A0s").assertIsDisplayed()
        compose.onNodeWithText("Fin à 14\u00A0h\u00A025").assertIsDisplayed()
        compose.onNodeWithText("Suspendre").performClick()
        state = state(FocusPhase.PAUSED, FOCUS)
        compose.onNodeWithText("Suspendu").assertIsDisplayed()
        compose.onNodeWithText("Reprendre").performClick()
        assertEquals(listOf(FocusAction.PAUSE, FocusAction.RESUME), actions)
    }

    @Test
    fun `arrêter ou passer un focus se confirme dans la page`() {
        state = state(FocusPhase.RUNNING, FOCUS)
        show()
        compose.onNodeWithText("Arrêter").performClick()
        compose.onNodeWithText("Ce focus ne sera pas compté.", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Continuer").performClick()
        assertEquals(emptyList(), actions)
        compose.onNodeWithText("Arrêter").performClick()
        compose.onNodeWithText("Arrêter").performClick()
        compose.onNodeWithText("Passer").performClick()
        compose.onNodeWithText("Passer").performClick()
        assertEquals(listOf(FocusAction.STOP, FocusAction.SKIP), actions)
    }

    @Test
    fun `la question disparaît si le focus finit entre-temps`() {
        state = state(FocusPhase.RUNNING, FOCUS)
        show()
        compose.onNodeWithText("Arrêter").performClick()
        state = state(FocusPhase.RUNNING, SHORT_BREAK)
        compose.onNodeWithText("Continuer").assertDoesNotExist()
        compose.onNodeWithText("Passer la pause courte").performClick()
        assertEquals(listOf(FocusAction.SKIP), actions)
    }

    @Test
    fun `quand le segment suivant attend, la page dit ce qui est fini et le propose`() {
        state = state(FocusPhase.WAITING, SHORT_BREAK)
        show()
        compose.onNodeWithText("Focus 2 terminé").assertIsDisplayed()
        compose.onNodeWithText("Démarrer la pause courte").performClick()
        state = state(FocusPhase.WAITING, FOCUS, number = 1)
        compose.onNodeWithText("Pause longue terminée").assertIsDisplayed()
        compose.onNodeWithText("Démarrer le focus").performClick()
        // Rien à perdre après une pause longue : pas de question.
        compose.onNodeWithText("Arrêter").performClick()
        assertEquals(listOf(FocusAction.START, FocusAction.START, FocusAction.STOP), actions)
    }

    @Test
    fun `le bouton d'Aujourd'hui dit le segment en cours et son temps restant`() {
        var status by mutableStateOf<FocusStatus?>(null)
        var opened = 0
        compose.setContent { SaimeTheme(reducedMotion = true) { FocusEntryButton(status) { opened++ } } }
        compose.onNodeWithText("Pomodoro").performClick()
        assertEquals(1, opened)
        status = status(FocusPhase.IDLE, null)
        compose.onNodeWithText("Pomodoro").assertIsDisplayed()
        status = status(FocusPhase.RUNNING, FOCUS)
        compose.onNodeWithText("Focus 24:59").assertIsDisplayed()
        status = status(FocusPhase.PAUSED, LONG_BREAK)
        compose.onNodeWithText("Suspendu 24:59").assertIsDisplayed()
        status = status(FocusPhase.WAITING, SHORT_BREAK)
        compose.onNodeWithText("Pause courte à démarrer").assertIsDisplayed()
    }

    @Test
    fun `les réglages changent cran par cran, à partir de la valeur enregistrée`() {
        var saved by mutableStateOf(FocusSettings(shortBreakMinutes = 29))
        compose.setContent {
            SaimeTheme(reducedMotion = true) { FocusSettingsContent(saved, onEdit = { saved = it(saved) }) }
        }
        compose.onNodeWithContentDescription("Augmenter\u00A0: Focus").performClick()
        repeat(2) { compose.onNodeWithContentDescription("Augmenter\u00A0: Pause courte").performClick() }
        compose.onNodeWithText("Focus suivant").performScrollTo().performClick()
        compose.onNodeWithText("Vibration").performScrollTo().performClick()
        compose.onNodeWithText("Garder l'écran allumé").performScrollTo().performClick()
        assertEquals(
            FocusSettings(focusMinutes = 30, shortBreakMinutes = 30, autoStartFocus = true, endVibration = false, keepScreenOn = false),
            saved,
        )
    }

    @Test
    fun `l'image se décale chaque minute, assez en tout, trop peu à la fois pour se voir`() {
        val tour = (0L..16L).map(::driftAt)
        assertEquals(tour.first(), tour.last())
        tour.zipWithNext().forEach { (a, b) -> assertTrue(a != b && maxOf(a.x - b.x, b.x - a.x, a.y - b.y, b.y - a.y) <= 5.dp) }
        assertTrue(tour.maxOf { it.x } - tour.minOf { it.x } >= 16.dp)
        assertTrue(tour.maxOf { it.y } - tour.minOf { it.y } >= 16.dp)
    }
}
