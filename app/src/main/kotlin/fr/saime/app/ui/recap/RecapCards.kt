package fr.saime.app.ui.recap

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import fr.saime.app.R
import fr.saime.app.ui.components.ChipTone
import fr.saime.app.ui.components.GoalIcon
import fr.saime.app.ui.components.SaimeCard
import fr.saime.app.ui.components.SaimeChip
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing
import fr.saime.app.ui.theme.visuals
import fr.saime.domain.engine.recap.DayCount
import fr.saime.domain.engine.recap.GoalRecap
import fr.saime.domain.engine.recap.WeeklyRecap
import fr.saime.domain.model.GoalId
import kotlin.math.abs

/** Journées validées, journées parfaites et XP de la semaine. */
@Composable
internal fun WeekCard(recap: WeeklyRecap, inProgress: Boolean) {
    SaimeCard(Modifier.fillMaxWidth()) {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            WeekStat(
                value = recap.validated.text(),
                label = pluralStringResource(R.plurals.recap_validated, recap.validated.reached),
                change = recap.validated.change,
                modifier = Modifier.weight(1f),
            )
            WeekStat(
                value = recap.perfect.reached.toString(),
                label = pluralStringResource(R.plurals.recap_perfect, recap.perfect.reached),
                change = recap.perfect.change,
                modifier = Modifier.weight(1f),
            )
            WeekStat(
                value = stringResource(R.string.recap_xp_value, recap.xp),
                label = stringResource(R.string.recap_xp),
                change = null,
                modifier = Modifier.weight(1f),
            )
        }
        when {
            inProgress -> Caption(stringResource(R.string.recap_in_progress))
            recap.awaitsBedtime -> Caption(stringResource(R.string.recap_awaits_bedtime))
        }
    }
}

@Composable
private fun WeekStat(value: String, label: String, change: Int?, modifier: Modifier = Modifier) {
    val colors = SaimeTheme.colors
    Column(
        modifier = modifier.semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Text(value, color = colors.text, style = MaterialTheme.typography.titleLarge)
        Text(label, color = colors.textMuted, style = MaterialTheme.typography.labelMedium)
        ChangeChip(change)
    }
}

/** Le meilleur progrès et l'objectif le plus faible. */
@Composable
internal fun HighlightsCard(recap: WeeklyRecap) {
    val days = recap.goals.associate { it.goal to it.days }
    SaimeCard(Modifier.fillMaxWidth()) {
        recap.bestProgress?.let { goal ->
            val change = days.getValue(goal).change ?: 0
            Highlight(
                goal = goal,
                title = stringResource(R.string.recap_best_progress),
                detail = pluralStringResource(R.plurals.recap_change_up, change, change),
            )
        }
        recap.weakest?.let { goal ->
            Highlight(goal, stringResource(R.string.recap_weakest), days.getValue(goal).sentence())
        }
    }
}

@Composable
private fun Highlight(goal: GoalId, title: String, detail: String) {
    val colors = SaimeTheme.colors
    Row(
        modifier = Modifier.semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GoalIcon(goal)
        Column(Modifier.weight(1f)) {
            Text(title, color = colors.textMuted, style = MaterialTheme.typography.labelMedium)
            Text(stringResource(goal.visuals.label), color = colors.text, style = MaterialTheme.typography.titleMedium)
            Caption(detail)
        }
    }
}

/** Une ligne par objectif : jours réussis, et évolution par rapport à la semaine précédente. */
@Composable
internal fun GoalsCard(goals: List<GoalRecap>) {
    SaimeCard(Modifier.fillMaxWidth()) {
        goals.forEach { GoalRow(it) }
        // Sans cette précision, un écart qui n'est pas la différence des deux totaux passerait pour une erreur.
        if (goals.any { it.days.change != null }) Caption(stringResource(R.string.recap_change_caption))
    }
}

@Composable
private fun GoalRow(recap: GoalRecap) {
    Row(
        modifier = Modifier.semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GoalIcon(recap.goal)
        Column(Modifier.weight(1f)) {
            Text(
                text = stringResource(recap.goal.visuals.label),
                color = SaimeTheme.colors.text,
                style = MaterialTheme.typography.titleSmall,
            )
            Caption(recap.days.sentence())
        }
        ChangeChip(recap.days.change)
    }
}

/** Flèche et nombre de jours gagnés ou perdus ; rien sans comparaison possible. */
@Composable
private fun ChangeChip(change: Int?) {
    if (change == null) return
    val count = abs(change)
    val description = when {
        change > 0 -> pluralStringResource(R.plurals.recap_change_up, count, count)
        change < 0 -> pluralStringResource(R.plurals.recap_change_down, count, count)
        else -> stringResource(R.string.recap_change_same)
    }
    SaimeChip(
        text = if (change == 0) stringResource(R.string.recap_change_equal) else count.toString(),
        modifier = Modifier.clearAndSetSemantics { contentDescription = description },
        tone = when {
            change > 0 -> ChipTone.SPROUT
            change < 0 -> ChipTone.CORAL
            else -> ChipTone.NEUTRAL
        },
        icon = when {
            change > 0 -> painterResource(R.drawable.ic_recap_up)
            change < 0 -> painterResource(R.drawable.ic_recap_down)
            else -> null
        },
    )
}

@Composable
private fun DayCount.text(): String =
    if (counted == 0) stringResource(R.string.goal_no_value) else stringResource(R.string.recap_count, reached, elapsed)

@Composable
private fun DayCount.sentence(): String =
    if (counted == 0) {
        stringResource(R.string.recap_no_result)
    } else {
        pluralStringResource(R.plurals.recap_days, reached, reached, elapsed)
    }
