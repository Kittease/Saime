package fr.saime.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import fr.saime.app.ui.theme.Dimens
import fr.saime.app.ui.theme.SaimeTheme
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/**
 * Une face posée sur une tranche : à l'appui, la face descend et recouvre la tranche. [content] occupe toute
 * la face.
 */
@Composable
internal fun PressableSurface(
    onClick: () -> Unit,
    shape: Shape,
    faceColor: Color,
    edgeColor: Color,
    borderColor: Color,
    haptic: HapticFeedbackType,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val interactions = remember { MutableInteractionSource() }
    val depth = pressDepth(interactions)
    Box(
        modifier = modifier.clickableWithHaptic(interactions, enabled, haptic, onClick),
        propagateMinConstraints = true,
    ) {
        Box(
            Modifier
                .matchParentSize()
                .padding(top = Dimens.edge)
                .background(edgeColor, shape),
        )
        Box(
            modifier = Modifier
                .padding(bottom = Dimens.edge)
                .offset { IntOffset(x = 0, y = (depth.value * Dimens.edge.toPx()).roundToInt()) }
                .background(faceColor, shape)
                .border(Dimens.border, borderColor, shape),
            propagateMinConstraints = true,
            content = content,
        )
    }
}

@Composable
internal fun Modifier.clickableWithHaptic(
    interactions: MutableInteractionSource,
    enabled: Boolean,
    haptic: HapticFeedbackType,
    onClick: () -> Unit,
): Modifier {
    val haptics = LocalHapticFeedback.current
    return clickable(
        interactionSource = interactions,
        indication = null,
        enabled = enabled,
        role = Role.Button,
    ) {
        haptics.performHapticFeedback(haptic)
        onClick()
    }
}

/**
 * Enfoncement de 0 (relevé) à 1 (à fond). La descente va toujours à son terme avant la remontée, pour
 * qu'un tap très bref se voie quand même.
 */
@Composable
internal fun pressDepth(interactions: InteractionSource): State<Float> {
    val motion = SaimeTheme.motion
    val depth = remember { Animatable(0f) }
    LaunchedEffect(interactions, motion) {
        interactions.interactions.collect { interaction ->
            when (interaction) {
                is PressInteraction.Press -> depth.animateTo(1f, motion.press())
                is PressInteraction.Release, is PressInteraction.Cancel ->
                    launch { depth.animateTo(0f, motion.release()) }
            }
        }
    }
    return depth.asState()
}
