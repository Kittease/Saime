package fr.saime.app.ui.focus

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.saime.app.ui.nav.AppNavigator
import fr.saime.app.ui.nav.Route
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.domain.engine.focus.FocusAction
import fr.saime.domain.engine.focus.FocusPhase
import fr.saime.domain.engine.focus.FocusStatus

private const val SCENE_FADE_MILLIS = 300

/** Le minuteur Pomodoro : le départ, le focus en plein écran, puis les pauses. Le retour n'arrête rien. */
@Composable
fun FocusScreen(navigator: AppNavigator) {
    val viewModel = hiltViewModel<FocusViewModel>()
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleStartEffect(viewModel) {
        viewModel.onShown()
        onStopOrDispose {}
    }
    val events = remember(viewModel, navigator) {
        FocusEvents(
            onAction = viewModel::perform,
            onSettings = { navigator.open(Route.FocusSettings) },
            onBack = navigator::back,
        )
    }
    state?.let {
        FullScreenEffect(it.status.inFocus)
        KeepScreenOnEffect(it.status.keepsScreenOn(it.settings))
        FocusContent(it, events)
    }
}

internal class FocusEvents(
    val onAction: (FocusAction) -> Unit = {},
    val onSettings: () -> Unit = {},
    val onBack: () -> Unit = {},
)

/** Ce que montre la page. */
internal enum class FocusScene { READY, FOCUS, BREAK }

internal val FocusStatus.scene: FocusScene
    get() = when {
        phase == FocusPhase.IDLE -> FocusScene.READY
        inFocus -> FocusScene.FOCUS
        // Une pause, ou un focus qui attend d'être démarré : la pause dure encore.
        else -> FocusScene.BREAK
    }

@Composable
internal fun FocusContent(state: FocusUiState, events: FocusEvents) {
    val reduced = SaimeTheme.motion.reduced
    AnimatedContent(
        targetState = state,
        modifier = Modifier.fillMaxSize(),
        transitionSpec = {
            if (reduced) {
                EnterTransition.None togetherWith ExitTransition.None
            } else {
                // L'ancienne vue reste entière dessous : le fond nu ne transparaît pas.
                fadeIn(tween(SCENE_FADE_MILLIS)) togetherWith ExitTransition.KeepUntilTransitionsFinished
            }
        },
        contentKey = { it.status.scene },
        label = "focus",
    ) { shown ->
        when (shown.status.scene) {
            FocusScene.READY -> FocusReadyPage(shown, events)
            FocusScene.FOCUS -> FocusRunningView(shown, events.onAction)
            FocusScene.BREAK -> FocusBreakPage(shown, events)
        }
    }
}
