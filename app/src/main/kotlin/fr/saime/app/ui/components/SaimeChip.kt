package fr.saime.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import fr.saime.app.ui.theme.Dimens
import fr.saime.app.ui.theme.PillShape
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing
import fr.saime.app.ui.theme.soft

enum class ChipTone { NEUTRAL, SPROUT, CORAL, SUN }

/** Puce : un état court (« Atteint »), ou un choix parmi plusieurs avec [onClick] et [selected]. */
@Composable
fun SaimeChip(
    text: String,
    modifier: Modifier = Modifier,
    tone: ChipTone = ChipTone.NEUTRAL,
    icon: Painter? = null,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val colors = SaimeTheme.colors
    val accent = when (tone) {
        ChipTone.NEUTRAL, ChipTone.SPROUT -> colors.sprout
        ChipTone.CORAL -> colors.coral
        ChipTone.SUN -> colors.sun
    }
    val container = when {
        selected -> accent
        tone == ChipTone.NEUTRAL -> colors.outline
        else -> accent.soft()
    }
    val contentColor = if (selected) colors.onAccent else colors.text
    val interactions = remember { MutableInteractionSource() }
    val clickable = if (onClick == null) {
        Modifier
    } else {
        Modifier
            .minimumInteractiveComponentSize()
            .clickableWithHaptic(interactions, enabled = true, HapticFeedbackType.ContextClick, onClick)
            .semantics { this.selected = selected }
    }
    Row(
        modifier = modifier
            .then(clickable)
            .background(container, PillShape)
            .defaultMinSize(minHeight = Dimens.chipHeight)
            .padding(horizontal = Spacing.md, vertical = Spacing.xs),
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, Modifier.size(Dimens.iconSmall), tint = contentColor)
        }
        Text(text, color = contentColor, style = MaterialTheme.typography.labelMedium, maxLines = 1)
    }
}
