package fr.saime.app.ui.settings.sport

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import fr.saime.app.R
import fr.saime.app.ui.components.SaimeCard
import fr.saime.app.ui.goal.sport.icon
import fr.saime.app.ui.goal.sport.label
import fr.saime.app.ui.journey.title
import fr.saime.app.ui.theme.Dimens
import fr.saime.app.ui.theme.PillShape
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing
import fr.saime.app.ui.theme.visuals
import fr.saime.domain.engine.sport.PlannedStep
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.SportStepType
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val DAYS_PER_ROW = 7
private val dayFormat = DateTimeFormatter.ofPattern("EEE d", Locale.FRENCH)

/** Une ligne par semaine, à partir d'aujourd'hui : chaque jour de la semaine garde sa colonne. */
@Composable
internal fun CyclePreview(days: List<PlannedStep>, modifier: Modifier = Modifier) {
    SaimeCard(modifier) {
        Muted(stringResource(R.string.sport_settings_preview_explanation))
        days.chunked(DAYS_PER_ROW).forEachIndexed { week, row ->
            Row(Modifier.padding(top = Spacing.sm)) {
                row.forEachIndexed { index, day ->
                    PreviewDay(day, isToday = week == 0 && index == 0, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun PreviewDay(day: PlannedStep, isToday: Boolean, modifier: Modifier) {
    val colors = SaimeTheme.colors
    val step = stringResource(day.step?.label ?: R.string.sport_settings_preview_pause)
    val description = stringResource(R.string.sport_settings_preview_day, day.date.title(), step)
    val isSession = day.step != null && day.step != SportStepType.REST
    Column(
        modifier.clearAndSetSemantics { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Text(
            day.date.format(dayFormat),
            color = if (isToday) colors.text else colors.textMuted,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
        )
        Box(
            Modifier
                .size(Dimens.iconLarge)
                .background(if (isSession) GoalId.SPORT.visuals.color else colors.outline, PillShape),
            contentAlignment = Alignment.Center,
        ) {
            day.step?.let {
                Icon(
                    painterResource(it.icon),
                    contentDescription = null,
                    Modifier.size(Dimens.icon),
                    tint = if (isSession) colors.onAccent else colors.textMuted,
                )
            }
        }
        Text(
            step.replaceFirstChar(Char::uppercase),
            color = if (isSession) colors.text else colors.textMuted,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
        )
    }
}
