package fr.saime.app.ui.journey.badges

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import fr.saime.app.R
import fr.saime.app.ui.components.BadgeMedal
import fr.saime.app.ui.components.ChipTone
import fr.saime.app.ui.components.SaimeCard
import fr.saime.app.ui.components.SaimeChip
import fr.saime.app.ui.components.SectionHeader
import fr.saime.app.ui.journey.dayAndMonth
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing
import fr.saime.domain.engine.badge.BadgeResult
import fr.saime.domain.engine.badge.definition
import fr.saime.domain.model.BadgeId

private const val COLUMNS = 3
private val MedalSize = 64.dp

/** Section Badges de l'écran Parcours : les 18 badges, obtenus ou non, toujours à la même place. */
@Composable
fun BadgesSection(badges: BadgeResult) {
    var open by rememberSaveable { mutableStateOf<BadgeId?>(null) }
    val earned = badges.earned.associate { it.badge to it.date }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        SectionHeader(stringResource(R.string.badges_title)) {
            SaimeChip(stringResource(R.string.badges_count, earned.size, BadgeId.entries.size), tone = ChipTone.SUN)
        }
        BadgeId.entries.chunked(COLUMNS).forEach { row ->
            Row(
                modifier = Modifier.height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                row.forEach { badge ->
                    BadgeCard(
                        badge = badge,
                        earned = badge in earned,
                        // Sous le nom : la date, ou ce qui est déjà fait.
                        caption = earned[badge]?.dayAndMonth() ?: badges.progress.getValue(badge).label,
                        onClick = { open = badge },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                }
                repeat(COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
    open?.let { BadgeSheet(it, earned[it], badges.progress[it], onDismiss = { open = null }) }
}

@Composable
private fun BadgeCard(
    badge: BadgeId,
    earned: Boolean,
    caption: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = SaimeTheme.colors
    val state = stringResource(if (earned) R.string.badges_state_earned else R.string.badges_state_locked)
    SaimeCard(
        modifier = modifier.semantics { stateDescription = state },
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = Spacing.xs, vertical = Spacing.md),
    ) {
        BadgeMedal(badge, MedalSize, Modifier.align(Alignment.CenterHorizontally), earned)
        Text(
            text = badge.definition.name,
            modifier = Modifier.fillMaxWidth(),
            color = if (earned) colors.text else colors.textMuted,
            style = MaterialTheme.typography.titleSmall,
            textAlign = TextAlign.Center,
        )
        Text(
            text = caption,
            modifier = Modifier.fillMaxWidth(),
            color = colors.textMuted,
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center,
        )
    }
}
