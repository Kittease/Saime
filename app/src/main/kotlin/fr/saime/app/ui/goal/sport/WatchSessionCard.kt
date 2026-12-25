package fr.saime.app.ui.goal.sport

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import fr.saime.app.R
import fr.saime.app.ui.components.ButtonStyle
import fr.saime.app.ui.components.GoalIcon
import fr.saime.app.ui.components.SaimeButton
import fr.saime.app.ui.components.SaimeCard
import fr.saime.app.ui.goal.common.duration
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.SportStepType
import fr.saime.domain.model.Suggestion
import java.time.LocalDate

/**
 * Une séance vue par la montre, comme sur l'écran Aujourd'hui, mais dont on peut corriger le type : Mi Fitness range en
 * « autre » aussi bien des exercices de salle que du vélo collectif.
 */
@Composable
internal fun WatchSessionCard(
    suggestion: Suggestion,
    today: LocalDate,
    onAccept: (SportStepType) -> Unit,
    onDismiss: () -> Unit,
) {
    var type by rememberSaveable(suggestion.id) { mutableStateOf(suggestion.type) }
    val duration = LocalResources.current.duration(suggestion.durationMinutes)
    val session = suggestion.activity?.takeIf { it.isNotBlank() }
        ?.let { stringResource(R.string.today_suggestion_activity, it.replaceFirstChar(Char::uppercase), duration) }
        ?: stringResource(R.string.today_suggestion_no_activity, duration)
    val question = stringResource(
        if (type == SportStepType.STRENGTH) R.string.today_suggestion_strength else R.string.today_suggestion_cardio,
    )
    val title = if (suggestion.date < today) R.string.today_suggestion_title_yesterday else R.string.today_suggestion_title
    val colors = SaimeTheme.colors
    SaimeCard(Modifier.fillMaxWidth()) {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            GoalIcon(GoalId.SPORT, icon = type.icon)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Text(stringResource(title), color = colors.text, style = MaterialTheme.typography.titleMedium)
                Text("$session $question", color = colors.text, style = MaterialTheme.typography.bodyMedium)
                TypeChips(type, onChoose = { type = it })
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SaimeButton(stringResource(R.string.today_suggestion_accept), onClick = { onAccept(type) })
                    SaimeButton(
                        stringResource(R.string.today_suggestion_dismiss),
                        onDismiss,
                        style = ButtonStyle.QUIET,
                    )
                }
            }
        }
    }
}
