package fr.saime.app.ui.focus

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import fr.saime.app.R
import fr.saime.app.ui.components.ButtonStyle
import fr.saime.app.ui.components.SaimeButton
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing
import fr.saime.domain.engine.focus.FocusAction
import fr.saime.domain.engine.focus.FocusPhase
import fr.saime.domain.engine.focus.FocusStatus
import fr.saime.domain.model.FocusSegmentKind

/** Un geste proposé. [confirm] : la question posée avant de le faire, s'il fait perdre quelque chose. */
internal data class FocusControl(
    val action: FocusAction,
    @param:StringRes val label: Int,
    @param:StringRes val confirm: Int? = null,
)

/** Les gestes d'un segment : le premier est le grand bouton, les autres sont en retrait. */
internal val FocusStatus.controls: List<FocusControl>
    get() {
        val step = step ?: return listOf(FocusControl(FocusAction.START, FocusSegmentKind.FOCUS.startLabel))
        val suspend = FocusControl(FocusAction.PAUSE, R.string.focus_suspend)
        val resume = FocusControl(FocusAction.RESUME, R.string.focus_resume)
        val start = FocusControl(FocusAction.START, step.kind.startLabel)
        val skip = FocusControl(FocusAction.SKIP, step.kind.skipLabel, R.string.focus_confirm_skip.takeIf { inFocus })
        val stop = FocusControl(
            FocusAction.STOP,
            R.string.focus_stop,
            when {
                inFocus -> R.string.focus_confirm_stop
                // Après une pause longue, le prochain est déjà le premier : rien à perdre.
                step.kind == FocusSegmentKind.FOCUS && step.focusNumber == 1 -> null
                else -> R.string.focus_confirm_stop_break
            },
        )
        return when {
            phase == FocusPhase.PAUSED -> listOf(resume, skip, stop)
            phase == FocusPhase.WAITING && step.kind == FocusSegmentKind.FOCUS -> listOf(start, stop)
            phase == FocusPhase.WAITING -> listOf(start, skip, stop)
            inFocus -> listOf(suspend, skip, stop)
            else -> listOf(skip, suspend, stop)
        }
    }

/** Le grand bouton est vert quand il fait avancer le minuteur ; pendant un segment, il reste discret. */
private val FocusControl.mainStyle: ButtonStyle
    get() = when (action) {
        FocusAction.START, FocusAction.RESUME -> ButtonStyle.PRIMARY
        else -> ButtonStyle.SECONDARY
    }

/** Assez pour que la question prenne la place des boutons sans déplacer l'anneau. */
private val PanelHeight = 132.dp
private const val SWAP_MILLIS = 150

/** Les boutons du minuteur. La confirmation prend leur place, dans la page. */
@Composable
internal fun FocusControls(status: FocusStatus, onAction: (FocusAction) -> Unit, modifier: Modifier = Modifier) {
    // Oubliée si le segment change entre-temps : la question ne vaudrait plus.
    var asking by rememberSaveable(status.step?.kind, status.step?.focusNumber, status.phase) {
        mutableStateOf<FocusAction?>(null)
    }
    val controls = status.controls
    val reduced = SaimeTheme.motion.reduced
    BackHandler(enabled = asking != null) { asking = null }
    AnimatedContent(
        targetState = controls.find { it.action == asking },
        modifier = modifier.fillMaxWidth(),
        transitionSpec = {
            val swap = if (reduced) {
                EnterTransition.None togetherWith ExitTransition.None
            } else {
                fadeIn(tween(SWAP_MILLIS)) togetherWith fadeOut(tween(SWAP_MILLIS))
            }
            swap using SizeTransform(clip = false) { _, _ -> snap() }
        },
        contentAlignment = Alignment.BottomCenter,
        label = "controls",
    ) { asked ->
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(min = PanelHeight),
            verticalArrangement = Arrangement.spacedBy(Spacing.md, Alignment.Bottom),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (asked == null) {
                Buttons(controls) { if (it.confirm == null) onAction(it.action) else asking = it.action }
            } else {
                Question(
                    asked,
                    onConfirm = {
                        asking = null
                        onAction(asked.action)
                    },
                    onCancel = { asking = null },
                )
            }
        }
    }
}

@Composable
private fun Buttons(controls: List<FocusControl>, onClick: (FocusControl) -> Unit) {
    val main = controls.first()
    SaimeButton(
        stringResource(main.label),
        onClick = { onClick(main) },
        modifier = Modifier.fillMaxWidth(),
        style = main.mainStyle,
    )
    if (controls.size == 1) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.CenterHorizontally)) {
        controls.drop(1).forEach { control ->
            SaimeButton(stringResource(control.label), onClick = { onClick(control) }, style = ButtonStyle.QUIET)
        }
    }
}

@Composable
private fun Question(control: FocusControl, onConfirm: () -> Unit, onCancel: () -> Unit) {
    Text(
        stringResource(control.confirm ?: control.label),
        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        color = SaimeTheme.colors.text,
        style = MaterialTheme.typography.titleSmall,
        textAlign = TextAlign.Center,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
        val half = Modifier.weight(1f)
        SaimeButton(stringResource(control.label), onConfirm, half, style = ButtonStyle.SECONDARY)
        SaimeButton(stringResource(R.string.focus_confirm_cancel), onCancel, half, style = ButtonStyle.SECONDARY)
    }
}
