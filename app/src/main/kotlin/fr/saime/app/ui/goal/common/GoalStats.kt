package fr.saime.app.ui.goal.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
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
import fr.saime.app.ui.components.SaimeCard
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing
import fr.saime.domain.engine.streak.GoalStreak
import kotlin.math.roundToInt

private const val PERCENT = 100

/** Série, record et taux, toujours ensemble : une série rompue ne montre jamais un zéro tout seul (conception §3.2). */
@Composable
internal fun GoalStats(streak: GoalStreak, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Stat(stringResource(R.string.goal_stats_streak), "${streak.current}", days(streak.current))
        Stat(stringResource(R.string.goal_stats_best), "${streak.best}", days(streak.best))
        Stat(
            label = stringResource(R.string.goal_stats_rate),
            // Le premier jour, aucune journée n'est encore finie.
            value = streak.successRate?.let { stringResource(R.string.goal_stats_rate_value, (it * PERCENT).roundToInt()) }
                ?: stringResource(R.string.goal_no_value),
            unit = stringResource(R.string.goal_stats_rate_window),
        )
    }
}

@Composable
private fun days(count: Int) = pluralStringResource(R.plurals.goal_stats_days, count)

@Composable
private fun RowScope.Stat(label: String, value: String, unit: String) {
    val colors = SaimeTheme.colors
    SaimeCard(
        modifier = Modifier
            .weight(1f)
            .semantics(mergeDescendants = true) {},
        contentPadding = PaddingValues(Spacing.md),
    ) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, color = colors.textMuted, style = MaterialTheme.typography.labelMedium)
            Text(value, color = colors.text, style = MaterialTheme.typography.headlineMedium, maxLines = 1)
            Text(unit, color = colors.textMuted, style = MaterialTheme.typography.labelSmall)
        }
    }
}
