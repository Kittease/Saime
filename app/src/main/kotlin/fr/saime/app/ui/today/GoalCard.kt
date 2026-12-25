package fr.saime.app.ui.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import fr.saime.app.R
import fr.saime.app.ui.components.ButtonStyle
import fr.saime.app.ui.components.ChipTone
import fr.saime.app.ui.components.ProgressRing
import fr.saime.app.ui.components.SaimeButton
import fr.saime.app.ui.components.SaimeCard
import fr.saime.app.ui.components.SaimeChip
import fr.saime.app.ui.goal.common.MissedChip
import fr.saime.app.ui.theme.Dimens
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing
import fr.saime.app.ui.theme.visuals
import fr.saime.domain.engine.day.QuickAction
import fr.saime.domain.engine.day.isAchieved
import fr.saime.domain.engine.day.quickAction
import fr.saime.domain.engine.day.ringFill
import fr.saime.domain.engine.streak.GoalStreak
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalProgress
import fr.saime.domain.model.GoalStatus
import fr.saime.domain.model.Settings

/**
 * Un objectif du jour : anneau, valeur et cible, état, série, action rapide. Un tap ouvre son détail.
 *
 * [onRestoreAccess] : fourni si la mesure est arrêtée, faute d'autorisation. La dernière valeur compte encore, mais la
 * carte le dit au lieu de rassurer.
 *
 * [lastBedtime] : pour la carte du coucher, celui d'hier. La carte elle-même parle de ce soir.
 */
@Composable
internal fun GoalCard(
    progress: GoalProgress,
    streak: GoalStreak,
    settings: Settings,
    onOpen: () -> Unit,
    onQuickAction: (QuickAction) -> Unit,
    modifier: Modifier = Modifier,
    onRestoreAccess: (() -> Unit)? = null,
    lastBedtime: GoalProgress? = null,
) {
    SaimeCard(modifier.fillMaxWidth(), onClick = onOpen) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GoalRing(progress)
            // Le bouton passe sous le texte quand la police agrandie ne laisse plus la place aux deux.
            FlowRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                GoalText(progress, streak, settings, accessLost = onRestoreAccess != null, lastBedtime, Modifier.weight(1f))
                progress.quickAction?.let { action ->
                    SaimeButton(
                        text = LocalResources.current.quickActionLabel(action, settings),
                        onClick = { onQuickAction(action) },
                        style = if (progress.isAchieved) ButtonStyle.SECONDARY else ButtonStyle.PRIMARY,
                    )
                }
                onRestoreAccess?.let {
                    SaimeButton(stringResource(R.string.today_action_access), it, style = ButtonStyle.SECONDARY)
                }
            }
        }
    }
}

/** Raté, il est plein et gris. */
@Composable
private fun GoalRing(progress: GoalProgress) {
    val visuals = progress.goal.visuals
    val missed = progress.status == GoalStatus.MISSED
    val color = if (missed) SaimeTheme.colors.textMuted else visuals.color
    ProgressRing(
        progress = progress.ringFill,
        color = color,
    ) {
        Icon(painterResource(visuals.icon), contentDescription = null, Modifier.size(Dimens.icon), tint = color)
    }
}

@Composable
private fun GoalText(
    progress: GoalProgress,
    streak: GoalStreak,
    settings: Settings,
    accessLost: Boolean,
    lastBedtime: GoalProgress?,
    modifier: Modifier,
) {
    val colors = SaimeTheme.colors
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Text(
            text = stringResource(progress.goal.visuals.label),
            color = colors.text,
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            text = LocalResources.current.goalAmount(progress, settings),
            color = colors.text,
            style = MaterialTheme.typography.bodyMedium,
        )
        if (progress.goal == GoalId.READING && settings.currentBook.isNotBlank()) {
            Text(
                text = stringResource(R.string.today_book, settings.currentBook),
                color = colors.textMuted,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (progress.status != GoalStatus.PENDING || progress.goal == GoalId.BEDTIME || accessLost || streak.best > 0) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                // Une limite déjà dépassée le reste, accès ou non.
                if (accessLost && progress.status != GoalStatus.MISSED) {
                    SaimeChip(stringResource(R.string.today_status_no_access), tone = ChipTone.CORAL)
                } else {
                    StatusChip(progress)
                }
                GoalStreakLabel(streak)
            }
        }
        // Après « Ce soir », qui parle de la cible au-dessus.
        if (lastBedtime != null) {
            Text(
                text = LocalResources.current.lastBedtimeText(lastBedtime),
                color = colors.textMuted,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun StatusChip(progress: GoalProgress) {
    when (progress.status) {
        GoalStatus.PENDING -> if (progress.goal == GoalId.BEDTIME) SaimeChip(stringResource(R.string.today_status_tonight))
        GoalStatus.MET -> SaimeChip(
            stringResource(R.string.today_status_met),
            tone = ChipTone.SPROUT,
            icon = rememberVectorPainter(Icons.Rounded.Check),
        )
        GoalStatus.ON_TRACK -> SaimeChip(stringResource(R.string.today_status_on_track), tone = ChipTone.SPROUT)
        GoalStatus.MISSED -> MissedChip(progress)
        GoalStatus.UNKNOWN -> SaimeChip(
            stringResource(
                // Le temps d'écran vient du téléphone, pas de la montre.
                if (progress.goal == GoalId.SCREEN_TIME) {
                    R.string.today_status_not_measured
                } else {
                    R.string.today_status_waiting_watch
                },
            ),
        )
    }
}

/** Série en cours ; rompue, le record à la place, pour ne jamais montrer un zéro seul (conception §3.2). */
@Composable
private fun GoalStreakLabel(streak: GoalStreak) {
    if (streak.best <= 0) return
    val colors = SaimeTheme.colors
    val style = MaterialTheme.typography.labelMedium
    if (streak.current <= 0) {
        Text(stringResource(R.string.today_goal_best, streak.best), color = colors.textMuted, style = style)
        return
    }
    val description = pluralStringResource(R.plurals.streak_badge_description, streak.current, streak.current)
    Row(
        modifier = Modifier.clearAndSetSemantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(Dimens.iconSmall)) {
            Icon(painterResource(R.drawable.ic_flame_outer), contentDescription = null, tint = colors.coral)
            Icon(painterResource(R.drawable.ic_flame_inner), contentDescription = null, tint = colors.sun)
        }
        Text(stringResource(R.string.today_goal_streak, streak.current), color = colors.textMuted, style = style)
    }
}
