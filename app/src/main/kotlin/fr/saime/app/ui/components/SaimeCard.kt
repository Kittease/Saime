package fr.saime.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import fr.saime.app.ui.theme.Dimens
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing

/** Carte. Avec [onClick], elle gagne une tranche et s'écrase à l'appui, comme un bouton. */
@Composable
fun SaimeCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(Spacing.lg),
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = SaimeTheme.colors
    val shape = MaterialTheme.shapes.large
    val spacing = Arrangement.spacedBy(Spacing.sm)
    if (onClick == null) {
        Column(
            modifier = modifier
                .clip(shape)
                .background(colors.surface)
                .border(Dimens.border, colors.outline, shape)
                .padding(contentPadding),
            verticalArrangement = spacing,
            content = content,
        )
    } else {
        PressableSurface(
            onClick = onClick,
            shape = shape,
            faceColor = colors.surface,
            edgeColor = colors.outline,
            borderColor = colors.outline,
            haptic = HapticFeedbackType.ContextClick,
            modifier = modifier,
        ) {
            Column(Modifier.padding(contentPadding), verticalArrangement = spacing, content = content)
        }
    }
}
