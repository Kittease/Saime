package fr.saime.app.ui.journey

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fr.saime.app.R
import fr.saime.app.ui.components.ProgressBar
import fr.saime.app.ui.components.SaimeCard
import fr.saime.app.ui.mascot.Mascot
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing
import fr.saime.domain.engine.xp.LevelProgress
import fr.saime.domain.model.MascotMood

private val MascotSize = 112.dp

/** La plante, son stade et le chemin jusqu'au niveau suivant. */
@Composable
internal fun LevelCard(level: LevelProgress, mood: MascotMood, modifier: Modifier = Modifier) {
    val colors = SaimeTheme.colors
    SaimeCard(modifier.fillMaxWidth()) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Mascot(level.stage, mood, Modifier.size(MascotSize))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text(
                    text = stringResource(level.stage.label),
                    color = colors.text,
                    style = MaterialTheme.typography.headlineSmall,
                )
                Text(
                    text = stringResource(R.string.journey_level, level.level),
                    color = colors.textMuted,
                    style = MaterialTheme.typography.titleSmall,
                )
            }
        }
        // Au passage de niveau, la barre repart de zéro au lieu de reculer.
        key(level.level) { ProgressBar(level.ratio, colors.sun) }
        Text(
            text = stringResource(R.string.journey_xp_remaining, level.xpRemaining, level.level + 1),
            color = colors.textMuted,
            style = MaterialTheme.typography.labelMedium,
        )
    }
}
