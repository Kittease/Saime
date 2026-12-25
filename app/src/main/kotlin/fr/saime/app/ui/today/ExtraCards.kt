package fr.saime.app.ui.today

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import fr.saime.app.R
import fr.saime.app.ui.components.ButtonStyle
import fr.saime.app.ui.components.GoalIcon
import fr.saime.app.ui.components.SaimeButton
import fr.saime.app.ui.components.SaimeCard
import fr.saime.app.ui.goal.common.duration
import fr.saime.app.ui.goal.sport.icon
import fr.saime.app.ui.theme.Dimens
import fr.saime.app.ui.theme.PillShape
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing
import fr.saime.domain.engine.recap.WeeklyPlan
import fr.saime.domain.model.Chest
import fr.saime.domain.model.ChestReward
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.SportStepType
import fr.saime.domain.model.Suggestion
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** La journée ne compte pas : la série n'avance pas et ne casse pas (conception §3.1). */
@Composable
internal fun PauseCard(until: LocalDate?, onResume: () -> Unit, modifier: Modifier = Modifier) {
    ExtraCard(
        title = stringResource(R.string.today_pause_title),
        text = if (until == null) {
            stringResource(R.string.today_pause)
        } else {
            val format = DateTimeFormatter.ofPattern("d MMMM", LocalConfiguration.current.locales[0])
            stringResource(R.string.today_pause_until, format.format(until))
        },
        icon = { PauseIcon() },
        modifier = modifier,
    ) {
        SaimeButton(stringResource(R.string.today_pause_resume), onResume, style = ButtonStyle.SECONDARY)
    }
}

@Composable
private fun PauseIcon() {
    Box(
        Modifier
            .size(Dimens.iconLarge)
            .background(SaimeTheme.colors.outline, PillShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painterResource(R.drawable.ic_pause),
            contentDescription = null,
            modifier = Modifier.size(Dimens.icon),
            tint = SaimeTheme.colors.text,
        )
    }
}

/** Un coffre à ouvrir, puis son contenu une fois ouvert. */
@Composable
internal fun ChestCard(chest: Chest, onOpen: () -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val reward = chest.reward
    ExtraCard(
        title = stringResource(if (reward == null) R.string.today_chest_title else R.string.today_chest_opened_title),
        text = when (reward) {
            null -> {
                val format = DateTimeFormatter.ofPattern("d MMMM", LocalConfiguration.current.locales[0])
                stringResource(R.string.today_chest_earned, format.format(chest.earnedOn))
            }
            is ChestReward.Xp -> stringResource(R.string.today_chest_xp, reward.amount)
            ChestReward.Freeze -> stringResource(R.string.today_chest_freeze)
        },
        icon = { ChestIcon() },
        modifier = modifier,
    ) {
        if (reward == null) {
            SaimeButton(stringResource(R.string.today_chest_open), onOpen)
        } else {
            SaimeButton(stringResource(R.string.today_chest_close), onClose, style = ButtonStyle.SECONDARY)
        }
    }
}

@Composable
private fun ChestIcon() {
    val colors = SaimeTheme.colors
    Box(
        Modifier
            .size(Dimens.iconLarge)
            .background(colors.sun, PillShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painterResource(R.drawable.ic_chest),
            contentDescription = null,
            modifier = Modifier.size(Dimens.icon),
            tint = colors.onAccent,
        )
    }
}

/** Une séance vue par la montre : jamais validée sans l'accord de l'utilisateur (conception §2.2). */
@Composable
internal fun SuggestionCard(
    suggestion: Suggestion,
    today: LocalDate,
    onAccept: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val duration = LocalResources.current.duration(suggestion.durationMinutes)
    val session = suggestion.activity?.takeIf { it.isNotBlank() }
        ?.let { stringResource(R.string.today_suggestion_activity, it.replaceFirstChar(Char::uppercase), duration) }
        ?: stringResource(R.string.today_suggestion_no_activity, duration)
    val question = stringResource(
        if (suggestion.type == SportStepType.STRENGTH) {
            R.string.today_suggestion_strength
        } else {
            R.string.today_suggestion_cardio
        },
    )
    ExtraCard(
        title = stringResource(
            if (suggestion.date < today) R.string.today_suggestion_title_yesterday else R.string.today_suggestion_title,
        ),
        text = "$session $question",
        icon = { GoalIcon(GoalId.SPORT, icon = suggestion.type.icon) },
        modifier = modifier,
    ) {
        SaimeButton(stringResource(R.string.today_suggestion_accept), onAccept)
        SaimeButton(stringResource(R.string.today_suggestion_dismiss), onDismiss, style = ButtonStyle.QUIET)
    }
}

/** Le lundi, le plan choisi dans le bilan de la semaine passée. */
@Composable
internal fun PlanCard(plan: WeeklyPlan, modifier: Modifier = Modifier) {
    ExtraCard(
        title = stringResource(R.string.today_plan_title),
        text = plan.text,
        icon = { GoalIcon(plan.goal) },
        modifier = modifier,
    )
}

@Composable
private fun ExtraCard(
    title: String,
    text: String,
    icon: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    actions: (@Composable () -> Unit)? = null,
) {
    val colors = SaimeTheme.colors
    SaimeCard(modifier.fillMaxWidth()) {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            icon()
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Text(title, color = colors.text, style = MaterialTheme.typography.titleMedium)
                Text(text, color = colors.text, style = MaterialTheme.typography.bodyMedium)
                if (actions != null) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                        itemVerticalAlignment = Alignment.CenterVertically,
                    ) { actions() }
                }
            }
        }
    }
}
