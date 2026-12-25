package fr.saime.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import fr.saime.app.R
import fr.saime.app.ui.theme.Dimens
import fr.saime.app.ui.theme.PillShape
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing

/** Niveau, barre d'XP et « Plus que X XP ». */
@Composable
fun XpBar(
    level: Int,
    /** XP gagné depuis le début du niveau. */
    xpInLevel: Int,
    /** XP nécessaire pour passer du niveau en cours au suivant. */
    xpForNextLevel: Int,
    modifier: Modifier = Modifier,
) {
    val colors = SaimeTheme.colors
    val levelDescription = stringResource(R.string.xp_bar_level, level)
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(Dimens.iconLarge)
                .background(colors.sun, PillShape)
                .clearAndSetSemantics { contentDescription = levelDescription },
            contentAlignment = Alignment.Center,
        ) {
            Text(level.toString(), color = colors.onAccent, style = MaterialTheme.typography.titleMedium)
        }
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            // Au passage de niveau, la barre repart de zéro au lieu de reculer.
            key(level) {
                ProgressBar(progress = xpInLevel.toFloat() / xpForNextLevel.coerceAtLeast(1), color = colors.sun)
            }
            Text(
                text = stringResource(R.string.xp_bar_remaining, (xpForNextLevel - xpInLevel).coerceAtLeast(0)),
                color = colors.textMuted,
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}
