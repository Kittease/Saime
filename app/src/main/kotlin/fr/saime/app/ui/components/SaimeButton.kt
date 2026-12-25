package fr.saime.app.ui.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.text.style.TextAlign
import fr.saime.app.ui.theme.Dimens
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing

enum class ButtonStyle {
    /** L'action attendue. Une seule par carte ou par écran. */
    PRIMARY,

    /** Une autre action possible. */
    SECONDARY,

    /** Action en retrait, sans tranche : annuler, plus tard. */
    QUIET,
}

/** Bouton de l'application : tranche qui s'écrase à l'appui et retour haptique. */
@Composable
fun SaimeButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: ButtonStyle = ButtonStyle.PRIMARY,
    enabled: Boolean = true,
    icon: Painter? = null,
) {
    val colors = SaimeTheme.colors
    if (style == ButtonStyle.QUIET) {
        QuietButton(text, onClick, enabled, icon, modifier)
        return
    }
    val primary = style == ButtonStyle.PRIMARY
    val face = when {
        !enabled -> colors.outline
        primary -> colors.sprout
        else -> colors.surface
    }
    PressableSurface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        faceColor = face,
        edgeColor = if (primary && enabled) colors.sproutDeep else colors.outline,
        borderColor = if (primary) face else colors.outline,
        haptic = if (primary) HapticFeedbackType.Confirm else HapticFeedbackType.ContextClick,
        modifier = modifier,
        enabled = enabled,
    ) {
        ButtonLabel(
            text = text,
            icon = icon,
            color = when {
                !enabled -> colors.textMuted
                primary -> colors.onAccent
                else -> colors.text
            },
        )
    }
}

@Composable
private fun QuietButton(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean,
    icon: Painter?,
    modifier: Modifier,
) {
    val colors = SaimeTheme.colors
    val interactions = remember { MutableInteractionSource() }
    val depth by pressDepth(interactions)
    Box(
        modifier = modifier
            .clickableWithHaptic(interactions, enabled, HapticFeedbackType.ContextClick, onClick)
            .drawBehind {
                drawRoundRect(
                    color = colors.outline,
                    cornerRadius = CornerRadius(Dimens.buttonCorner.toPx()),
                    alpha = depth.coerceIn(0f, 1f),
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        ButtonLabel(text, icon, color = if (enabled) colors.text else colors.textMuted)
    }
}

@Composable
private fun ButtonLabel(text: String, icon: Painter?, color: Color) {
    Row(
        modifier = Modifier
            .defaultMinSize(minHeight = Dimens.buttonHeight)
            .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, contentDescription = null, Modifier.size(Dimens.icon), tint = color)
        Text(text, color = color, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
    }
}
