package fr.saime.app.ui.celebration

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import fr.saime.app.R
import fr.saime.app.ui.components.GoalIcon
import fr.saime.app.ui.theme.Dimens
import fr.saime.app.ui.theme.PillShape
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing
import fr.saime.app.ui.theme.visuals
import kotlinx.coroutines.delay

private const val SHOWN_MILLIS = 1_900L
private const val CONFETTI = 36
private const val CONFETTI_ORIGIN = 0.12f

/** Au-delà, la pastille ne tiendrait plus en largeur. */
private const val MAX_ICONS = 3

/** Objectif atteint : une pastille, une gerbe et une vibration, sans rien bloquer en dessous. */
@Composable
internal fun GoalsMetToast(scene: CelebrationScene.Goals, onDone: () -> Unit) {
    val goals = scene.goals
    val colors = SaimeTheme.colors
    val motion = SaimeTheme.motion
    val haptics = LocalHapticFeedback.current
    val done by rememberUpdatedState(onDone)
    val arrival = remember { Animatable(if (motion.reduced) 1f else 0f) }
    LaunchedEffect(Unit) { arrival.animateTo(1f, motion.release()) }
    LaunchedEffect(Unit) {
        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        delay(SHOWN_MILLIS)
        done()
    }
    Box(Modifier.fillMaxSize()) {
        Confetti(CONFETTI, CONFETTI_ORIGIN, Modifier.fillMaxSize())
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .safeDrawingPadding()
                .padding(Spacing.lg)
                .graphicsLayer {
                    translationY = (arrival.value - 1f) * size.height * 2
                    alpha = arrival.value.coerceIn(0f, 1f)
                }
                .background(colors.surface, PillShape)
                .border(Dimens.border, colors.outline, PillShape)
                .padding(start = Spacing.sm, end = Spacing.lg, top = Spacing.sm, bottom = Spacing.sm)
                .semantics { liveRegion = LiveRegionMode.Polite },
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            goals.take(MAX_ICONS).forEach { GoalIcon(it) }
            Column {
                dayLabel(scene.date, scene.today)?.let {
                    Text(it, color = colors.textMuted, style = MaterialTheme.typography.bodySmall)
                }
                Text(
                    text = goals.singleOrNull()
                        ?.let { stringResource(R.string.celebration_goal_met, stringResource(it.visuals.label)) }
                        ?: pluralStringResource(R.plurals.celebration_goals_met, goals.size, goals.size),
                    color = colors.text,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }
}
