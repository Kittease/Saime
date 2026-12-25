package fr.saime.app.ui.celebration

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import fr.saime.app.ui.theme.SaimeTheme

private const val FADE_MILLIS = 220

/** Affiche les célébrations en attente par-dessus tous les écrans, une à une, quand l'application est visible. */
@Composable
fun CelebrationHost() = CelebrationHost(hiltViewModel())

@Composable
internal fun CelebrationHost(viewModel: CelebrationViewModel) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(viewModel, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.present() }
    }
    val scene by viewModel.scene.collectAsStateWithLifecycle()
    CelebrationLayer(scene, viewModel::openChest, viewModel::dismiss)
}

@Composable
internal fun CelebrationLayer(
    scene: CelebrationScene?,
    onOpenChest: (CelebrationScene.Full) -> Unit,
    onDismiss: (CelebrationScene) -> Unit,
) {
    val reduced = SaimeTheme.motion.reduced
    Box(Modifier.fillMaxSize()) {
        if (scene is CelebrationScene.Goals) {
            key(scene.id) { GoalsMetToast(scene.goals, onDone = { onDismiss(scene) }) }
        }
        AnimatedContent(
            targetState = scene as? CelebrationScene.Full,
            modifier = Modifier.fillMaxSize(),
            transitionSpec = {
                when {
                    reduced -> EnterTransition.None togetherWith ExitTransition.None
                    targetState == null -> EnterTransition.None togetherWith fadeOut(tween(FADE_MILLIS))
                    // L'écran précédent reste dessous : l'application ne transparaît pas entre deux célébrations.
                    else -> fadeIn(tween(FADE_MILLIS)) togetherWith ExitTransition.KeepUntilTransitionsFinished
                }
            },
            contentKey = { it?.id },
            label = "celebration",
        ) { full ->
            if (full != null) CelebrationScreen(full, onOpenChest = { onOpenChest(full) }, onDismiss = { onDismiss(full) })
        }
    }
    if (scene is CelebrationScene.Full) {
        val keyboard = LocalSoftwareKeyboardController.current
        LaunchedEffect(scene.id) { keyboard?.hide() }
        BackHandler { onDismiss(scene) }
    }
}
