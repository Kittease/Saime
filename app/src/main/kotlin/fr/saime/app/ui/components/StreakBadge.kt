package fr.saime.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import fr.saime.app.R
import fr.saime.app.ui.theme.Dimens
import fr.saime.app.ui.theme.PillShape
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing
import fr.saime.app.ui.theme.soft

/** Pastille de série : la flamme et le nombre de jours, en gris tant que la journée n'est pas validée. */
@Composable
fun StreakBadge(
    days: Int,
    /** La journée en cours est validée. */
    lit: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = SaimeTheme.colors
    val description = pluralStringResource(R.plurals.streak_badge_description, days, days)
    Row(
        modifier = modifier
            .clearAndSetSemantics { contentDescription = description }
            .background(if (lit) colors.sun.soft() else colors.outline, PillShape)
            .padding(start = Spacing.sm, end = Spacing.md, top = Spacing.xs, bottom = Spacing.xs),
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(Dimens.icon)) {
            Icon(
                painter = painterResource(R.drawable.ic_flame_outer),
                contentDescription = null,
                tint = if (lit) colors.coral else colors.textMuted,
            )
            Icon(
                painter = painterResource(R.drawable.ic_flame_inner),
                contentDescription = null,
                tint = if (lit) colors.sun else colors.outline,
            )
        }
        Text(
            text = days.toString(),
            color = if (lit) colors.text else colors.textMuted,
            style = MaterialTheme.typography.titleMedium,
        )
    }
}
