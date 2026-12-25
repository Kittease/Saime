package fr.saime.app.ui.journey

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import fr.saime.app.R
import fr.saime.app.ui.components.GoalIcon
import fr.saime.app.ui.components.SaimeCard
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing
import fr.saime.app.ui.theme.visuals
import fr.saime.domain.engine.streak.GoalStreak
import fr.saime.domain.model.GoalId
import kotlin.math.roundToInt

private const val PERCENT = 100

/** Série de chaque objectif, toujours à côté de son record et de son taux : une rupture n'est jamais un zéro seul. */
@Composable
internal fun GoalStreaksCard(streaks: List<Pair<GoalId, GoalStreak>>, modifier: Modifier = Modifier) {
    SaimeCard(modifier.fillMaxWidth()) {
        streaks.forEach { (goal, streak) -> GoalStreakRow(goal, streak) }
    }
}

@Composable
private fun GoalStreakRow(goal: GoalId, streak: GoalStreak) {
    val colors = SaimeTheme.colors
    val rate = streak.successRate
    Row(
        modifier = Modifier.semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GoalIcon(goal)
        Column(Modifier.weight(1f)) {
            Text(
                text = stringResource(goal.visuals.label),
                color = colors.text,
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                text = if (rate == null) {
                    stringResource(R.string.journey_goal_record, streak.best)
                } else {
                    stringResource(R.string.journey_goal_record_rate, streak.best, (rate * PERCENT).roundToInt())
                },
                color = colors.textMuted,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        Text(
            text = pluralStringResource(R.plurals.journey_days, streak.current, streak.current),
            color = colors.text,
            style = MaterialTheme.typography.titleMedium,
        )
    }
}
