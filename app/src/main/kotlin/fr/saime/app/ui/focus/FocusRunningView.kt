package fr.saime.app.ui.focus

import androidx.compose.animation.core.animateIntOffsetAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import fr.saime.app.R
import fr.saime.app.ui.theme.SaimeFocusTheme
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing
import fr.saime.domain.engine.focus.FocusAction
import fr.saime.domain.engine.focus.FocusPhase

private const val DRIFT_MILLIS = 2_000

/**
 * Un focus en cours, en plein écran : le temps restant se lit de loin. Sombre dans les deux thèmes, et toute l'image se
 * décale un peu chaque minute : un écran OLED garderait sinon la marque de l'anneau.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FocusRunningView(state: FocusUiState, onAction: (FocusAction) -> Unit) = SaimeFocusTheme {
    val drift = rememberDrift((state.status.planned - state.status.remaining).toMinutes())
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(SaimeTheme.colors.background)
            // La place des barres reste réservée : les rappeler ne déplace rien.
            .windowInsetsPadding(WindowInsets.systemBarsIgnoringVisibility.union(WindowInsets.displayCutout))
            .padding(horizontal = Spacing.lg, vertical = Spacing.xl),
    ) {
        val moved = Modifier
            .fillMaxSize()
            .offset { drift() }
        if (maxWidth > maxHeight) {
            Row(moved, Arrangement.spacedBy(Spacing.xl), Alignment.CenterVertically) {
                Dial(
                    state,
                    Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
                FocusControls(state.status, onAction, Modifier.weight(1f))
            }
        } else {
            Column(moved) {
                Dial(
                    state,
                    Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                )
                FocusControls(state.status, onAction)
            }
        }
    }
}

@Composable
private fun Dial(state: FocusUiState, modifier: Modifier) {
    val status = state.status
    val colors = SaimeTheme.colors
    val suspended = status.phase == FocusPhase.PAUSED
    FocusRing(
        progress = status.elapsedPart,
        color = if (suspended) colors.textMuted else colors.sproutDeep,
        modifier = modifier,
        leaf = if (suspended) colors.textMuted else colors.sprout,
    ) { diameter ->
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                status.step?.let { LocalResources.current.stepTitle(it, status.cycleLength) }.orEmpty(),
                Modifier.semantics { heading() },
                color = colors.textMuted,
                style = MaterialTheme.typography.titleLarge,
            )
            RingCountdown(status, diameter)
            Text(
                status.endsAt?.let { stringResource(R.string.focus_ends_at, LocalResources.current.endTime(it, state.zone)) }
                    ?: stringResource(R.string.focus_suspended),
                color = if (suspended) colors.text else colors.textMuted,
                style = MaterialTheme.typography.titleMedium,
            )
        }
    }
}

/**
 * Un tour de positions, une par minute. L'écart total dépasse l'épaisseur de l'anneau, et chaque pas est trop petit pour
 * se remarquer.
 */
private val DriftPath: List<DpOffset> = listOf(
    0 to 0, 4 to -5, 8 to -10, 4 to -15, 0 to -18, -4 to -15, -8 to -10, -4 to -5,
    0 to 0, 4 to 5, 8 to 10, 4 to 15, 0 to 18, -4 to 15, -8 to 10, -4 to 5,
).map { (x, y) -> DpOffset(x.dp, y.dp) }

internal fun driftAt(minute: Long): DpOffset = DriftPath[minute.mod(DriftPath.size)]

@Composable
private fun rememberDrift(minute: Long): () -> IntOffset {
    val target = with(LocalDensity.current) {
        driftAt(minute).let { IntOffset(it.x.roundToPx(), it.y.roundToPx()) }
    }
    val offset by animateIntOffsetAsState(
        target,
        if (SaimeTheme.motion.reduced) snap() else tween(DRIFT_MILLIS),
        label = "drift",
    )
    return { offset }
}
