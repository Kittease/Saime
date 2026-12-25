package fr.saime.app.ui.journey

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import fr.saime.app.R
import fr.saime.app.ui.components.ChipTone
import fr.saime.app.ui.components.ProgressBar
import fr.saime.app.ui.components.SaimeCard
import fr.saime.app.ui.components.SaimeChip
import fr.saime.app.ui.theme.Dimens
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing
import fr.saime.domain.engine.journey.CommitmentProgress
import fr.saime.domain.engine.streak.StreakEngine
import fr.saime.domain.engine.streak.StreakResult

/** Série en cours, record, gels et engagement. Après une rupture, elle ne parle que de la suite. */
@Composable
internal fun StreakCard(
    streak: StreakResult,
    daysToNextFreeze: Int?,
    commitment: CommitmentProgress?,
    modifier: Modifier = Modifier,
) {
    val colors = SaimeTheme.colors
    SaimeCard(modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.semantics(mergeDescendants = true) {},
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Flame(lit = streak.current > 0 && !streak.atRisk)
            Column {
                Text(
                    text = pluralStringResource(R.plurals.journey_days, streak.current, streak.current),
                    color = colors.text,
                    style = MaterialTheme.typography.headlineMedium,
                )
                Text(
                    text = stringResource(R.string.journey_streak_current),
                    color = colors.textMuted,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
        if (streak.current == 0 && streak.best > 0) {
            Text(
                text = stringResource(R.string.journey_streak_restart),
                color = colors.text,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.lg)) {
            Stat(
                icon = R.drawable.ic_flame_outer,
                tint = colors.sun,
                value = pluralStringResource(R.plurals.journey_days, streak.best, streak.best),
                label = stringResource(R.string.journey_streak_best),
                modifier = Modifier.weight(1f),
            )
            Stat(
                icon = R.drawable.ic_journey_freeze,
                tint = FreezeColor,
                value = stringResource(R.string.journey_freezes_value, streak.freezeStock, StreakEngine.MAX_FREEZES),
                label = stringResource(R.string.journey_freezes),
                modifier = Modifier.weight(1f),
            )
        }
        Text(
            text = if (daysToNextFreeze == null) {
                stringResource(R.string.journey_freezes_full)
            } else {
                pluralStringResource(R.plurals.journey_next_freeze, daysToNextFreeze, daysToNextFreeze)
            },
            color = colors.textMuted,
            style = MaterialTheme.typography.bodyMedium,
        )
        if (commitment != null) Commitment(commitment)
    }
}

/** Comme dans `StreakBadge`, grise tant que la journée n'est pas validée. */
@Composable
private fun Flame(lit: Boolean) {
    val colors = SaimeTheme.colors
    Box(contentAlignment = Alignment.Center) {
        Icon(
            painter = painterResource(R.drawable.ic_flame_outer),
            contentDescription = null,
            modifier = Modifier.size(Dimens.iconLarge),
            tint = if (lit) colors.coral else colors.textMuted,
        )
        Icon(
            painter = painterResource(R.drawable.ic_flame_inner),
            contentDescription = null,
            modifier = Modifier.size(Dimens.iconLarge),
            tint = if (lit) colors.sun else colors.outline,
        )
    }
}

@Composable
private fun Stat(
    @DrawableRes icon: Int,
    tint: Color,
    value: String,
    label: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(icon), contentDescription = null, Modifier.size(Dimens.icon), tint = tint)
        Column {
            Text(value, color = SaimeTheme.colors.text, style = MaterialTheme.typography.titleMedium)
            Text(label, color = SaimeTheme.colors.textMuted, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun Commitment(commitment: CommitmentProgress) {
    val colors = SaimeTheme.colors
    Row(
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.journey_commitment, commitment.targetDays),
            modifier = Modifier.weight(1f),
            color = colors.text,
            style = MaterialTheme.typography.titleSmall,
        )
        if (commitment.kept) {
            SaimeChip(stringResource(R.string.journey_commitment_kept), tone = ChipTone.SPROUT)
        } else {
            Text(
                text = stringResource(
                    R.string.journey_commitment_progress,
                    commitment.reachedDays,
                    commitment.targetDays,
                ),
                color = colors.textMuted,
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
    ProgressBar(commitment.ratio, colors.sprout)
}
