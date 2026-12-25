package fr.saime.app.ui.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import fr.saime.app.R
import fr.saime.app.ui.components.ButtonStyle
import fr.saime.app.ui.components.ChipTone
import fr.saime.app.ui.components.SaimeCard
import fr.saime.app.ui.components.SaimeChip
import fr.saime.app.ui.components.XpBar
import fr.saime.app.ui.goal.sleep.time
import fr.saime.app.ui.nav.Route
import fr.saime.app.ui.settings.goals.EditRow
import fr.saime.app.ui.settings.goals.Explanation
import fr.saime.app.ui.settings.goals.FirstNameField
import fr.saime.app.ui.settings.goals.GoalSettingCard
import fr.saime.app.ui.settings.goals.ThresholdCard
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing
import fr.saime.domain.engine.day.activeGoals
import fr.saime.domain.engine.settings.GoalsEdit
import fr.saime.domain.engine.settings.NumberSetting
import fr.saime.domain.engine.settings.TimeSetting
import fr.saime.domain.engine.xp.XpEngine
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.MascotMood
import fr.saime.domain.model.Settings
import fr.saime.domain.usecase.OnboardingActions

@Composable
internal fun WelcomeStep(settings: Settings, onEdit: (GoalsEdit) -> Unit, onNext: () -> Unit) {
    val focus = LocalFocusManager.current
    StepPage(
        title = stringResource(R.string.onboarding_welcome_title),
        line = stringResource(R.string.onboarding_welcome_line),
        actions = listOf(
            StepAction(stringResource(R.string.onboarding_start)) {
                // Enregistre le prénom et referme le clavier avant de passer à la suite.
                focus.clearFocus()
                onNext()
            },
        ),
    ) {
        Explanation(stringResource(R.string.onboarding_welcome_text))
        FirstNameField(settings.firstName, onEdit, Modifier.fillMaxWidth())
    }
}

@Composable
internal fun GoalsStep(
    settings: Settings,
    onEdit: (GoalsEdit) -> Unit,
    onOpen: (Route) -> Unit,
    onPickTime: (TimeSetting) -> Unit,
    onNext: () -> Unit,
) = StepPage(
    title = stringResource(R.string.goals_settings_goals_title),
    line = greeting(settings.firstName, R.string.onboarding_goals_line, R.string.onboarding_goals_line_named),
    actions = listOf(StepAction(stringResource(R.string.onboarding_continue), onClick = onNext)),
) {
    val fullWidth = Modifier.fillMaxWidth()
    GoalId.entries.forEach { goal -> GoalSettingCard(goal, settings, onEdit, onOpen, onPickTime, fullWidth) }
    ThresholdCard(settings, onEdit, fullWidth)
}

@Composable
internal fun RhythmStep(settings: Settings, onPickTime: (TimeSetting) -> Unit, onNext: () -> Unit) = StepPage(
    title = stringResource(R.string.goals_settings_rhythm_title),
    line = stringResource(R.string.onboarding_rhythm_line),
    actions = listOf(StepAction(stringResource(R.string.onboarding_continue), onClick = onNext)),
) {
    val resources = LocalResources.current
    SaimeCard(Modifier.fillMaxWidth()) {
        EditRow(
            label = stringResource(R.string.goals_settings_wake),
            value = resources.time(settings.wakeTime),
            onEdit = { onPickTime(TimeSetting.WAKE) },
        )
        Explanation(stringResource(R.string.goals_settings_wake_explanation))
    }
    // Sans l'objectif Coucher, cette heure ne sert à rien.
    if (GoalId.BEDTIME in settings.activeGoals) {
        SaimeCard(Modifier.fillMaxWidth()) {
            EditRow(
                label = stringResource(R.string.goals_settings_bedtime),
                value = resources.time(settings.targets.bedtime),
                onEdit = { onPickTime(TimeSetting.BEDTIME) },
            )
            Explanation(stringResource(R.string.onboarding_rhythm_bedtime))
        }
    }
}

@Composable
internal fun CommitmentStep(settings: Settings, onCommit: (Int?) -> Unit) {
    var days by rememberSaveable {
        mutableIntStateOf(settings.streakCommitmentDays ?: OnboardingActions.COMMITMENTS.first())
    }
    val threshold = NumberSetting.THRESHOLD.valueIn(settings)
    StepPage(
        title = stringResource(R.string.onboarding_commitment_title),
        line = greeting(
            settings.firstName,
            R.string.onboarding_commitment_line,
            R.string.onboarding_commitment_line_named,
        ),
        actions = listOf(
            StepAction(stringResource(R.string.onboarding_commitment_accept)) { onCommit(days) },
            StepAction(stringResource(R.string.onboarding_commitment_skip), ButtonStyle.QUIET) { onCommit(null) },
        ),
    ) {
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            OnboardingActions.COMMITMENTS.forEach { choice ->
                CommitmentCard(choice, selected = days == choice, onSelect = { days = choice })
            }
        }
        Explanation(pluralStringResource(R.plurals.onboarding_commitment_rule, threshold, threshold))
    }
}

@Composable
private fun CommitmentCard(days: Int, selected: Boolean, onSelect: () -> Unit) {
    val colors = SaimeTheme.colors
    SaimeCard(
        Modifier
            .fillMaxWidth()
            .semantics {
                this.selected = selected
                role = Role.RadioButton
            },
        onClick = onSelect,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    pluralStringResource(R.plurals.onboarding_commitment_days, days, days),
                    color = colors.text,
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(
                    stringResource(
                        when (days) {
                            7 -> R.string.onboarding_commitment_week
                            14 -> R.string.onboarding_commitment_two_weeks
                            else -> R.string.onboarding_commitment_month
                        },
                    ),
                    color = colors.textMuted,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            RadioButton(selected, onClick = null)
        }
    }
}

@Composable
internal fun SeedPlantedStep(firstName: String, onFinish: () -> Unit) = StepPage(
    title = stringResource(R.string.onboarding_seed_title),
    line = greeting(firstName, R.string.onboarding_seed_line, R.string.onboarding_seed_line_named),
    actions = listOf(StepAction(stringResource(R.string.onboarding_seed_finish), onClick = onFinish)),
    mood = MascotMood.RADIANT,
) {
    val level = XpEngine.levelProgress(XpEngine.SEED_PLANTED_XP)
    SaimeCard(Modifier.fillMaxWidth()) {
        SaimeChip(stringResource(R.string.onboarding_seed_xp, XpEngine.SEED_PLANTED_XP), tone = ChipTone.SUN)
        XpBar(level.level, level.xpInLevel, level.xpForNextLevel, Modifier.fillMaxWidth())
        Explanation(stringResource(R.string.onboarding_seed_text))
    }
}

/** La même phrase avec ou sans le prénom, facultatif. */
@Composable
private fun greeting(firstName: String, plain: Int, named: Int): String =
    if (firstName.isBlank()) stringResource(plain) else stringResource(named, firstName)
