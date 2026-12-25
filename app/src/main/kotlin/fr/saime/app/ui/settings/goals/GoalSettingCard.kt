package fr.saime.app.ui.settings.goals

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import fr.saime.app.R
import fr.saime.app.ui.components.GoalIcon
import fr.saime.app.ui.components.SaimeCard
import fr.saime.app.ui.goal.common.duration
import fr.saime.app.ui.goal.common.goalValue
import fr.saime.app.ui.goal.common.volume
import fr.saime.app.ui.goal.sleep.time
import fr.saime.app.ui.nav.Route
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing
import fr.saime.app.ui.theme.visuals
import fr.saime.domain.engine.settings.GoalsEdit
import fr.saime.domain.engine.settings.NumberSetting
import fr.saime.domain.engine.settings.TimeSetting
import fr.saime.domain.engine.settings.canDisable
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.Settings

/** Un objectif : son interrupteur et, s'il est actif, ce qu'il vise. */
@Composable
internal fun GoalSettingCard(
    goal: GoalId,
    settings: Settings,
    onEdit: (GoalsEdit) -> Unit,
    onOpen: (Route) -> Unit,
    onPickTime: (TimeSetting) -> Unit,
    modifier: Modifier = Modifier,
) {
    val enabled = goal in settings.enabledGoals
    val last = enabled && !settings.canDisable(goal)
    SaimeCard(modifier) {
        // Dans la carte, pour que son contour suive le contenu.
        Column(
            Modifier.animateContentSize(SaimeTheme.motion.release()),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            SwitchRow(
                title = stringResource(goal.visuals.label),
                checked = enabled,
                onChange = { onEdit(GoalsEdit.SetEnabled(goal, it)) },
                enabled = !last,
                icon = { GoalIcon(goal) },
            )
            if (last) Explanation(stringResource(R.string.goals_settings_last_goal))
            if (enabled) GoalTargets(goal, settings, onEdit, onOpen, onPickTime)
        }
    }
}

@Composable
private fun GoalTargets(
    goal: GoalId,
    settings: Settings,
    onEdit: (GoalsEdit) -> Unit,
    onOpen: (Route) -> Unit,
    onPickTime: (TimeSetting) -> Unit,
) {
    when (goal) {
        GoalId.STEPS -> NumberRow(NumberSetting.STEPS, settings, onEdit)
        GoalId.SCREEN_TIME -> EditRow(
            label = stringResource(R.string.goals_settings_apps),
            value = settings.trackedApps.takeIf { it.isNotEmpty() }?.joinToString { it.label }
                ?: stringResource(R.string.goals_settings_apps_none),
            onEdit = { onOpen(Route.AppsSettings) },
            action = stringResource(R.string.goals_settings_open),
        )
        GoalId.READING -> NumberRow(NumberSetting.CHAPTERS, settings, onEdit)
        GoalId.SPORT -> EditRow(
            label = stringResource(R.string.goals_settings_cycle),
            value = LocalResources.current.getQuantityString(
                R.plurals.goals_settings_cycle_steps,
                settings.sportCycle.steps.size,
                settings.sportCycle.steps.size,
            ),
            onEdit = { onOpen(Route.SportSettings) },
            action = stringResource(R.string.goals_settings_open),
        )
        GoalId.SLEEP_DURATION -> NumberRow(NumberSetting.SLEEP_MINUTES, settings, onEdit)
        GoalId.BEDTIME -> {
            EditRow(
                label = stringResource(R.string.goals_settings_bedtime),
                value = LocalResources.current.time(settings.targets.bedtime),
                onEdit = { onPickTime(TimeSetting.BEDTIME) },
            )
            NumberRow(NumberSetting.BEDTIME_TOLERANCE, settings, onEdit)
        }
        GoalId.WATER -> {
            NumberRow(NumberSetting.WATER_ML, settings, onEdit)
            NumberRow(NumberSetting.GLASS_ML, settings, onEdit)
        }
    }
}

@Composable
internal fun NumberRow(setting: NumberSetting, settings: Settings, onEdit: (GoalsEdit) -> Unit) {
    val resources = LocalResources.current
    val value = setting.valueIn(settings)
    val (label, subject) = setting.labels
    StepperRow(
        label = stringResource(label),
        subject = stringResource(subject),
        value = when (setting) {
            NumberSetting.STEPS -> resources.goalValue(GoalId.STEPS, value.toDouble())
            NumberSetting.CHAPTERS -> resources.goalValue(GoalId.READING, value.toDouble())
            NumberSetting.SLEEP_MINUTES, NumberSetting.BEDTIME_TOLERANCE -> resources.duration(value)
            NumberSetting.WATER_ML, NumberSetting.GLASS_ML -> resources.volume(value.toDouble())
            NumberSetting.THRESHOLD ->
                resources.getQuantityString(R.plurals.goals_settings_threshold_value, value, value)
        },
        canLower = setting.below(settings) != null,
        canRaise = setting.above(settings) != null,
        onStep = { up -> onEdit(GoalsEdit.Step(setting, up)) },
    )
}

/** Libellé de la ligne, et ce qu'elle règle quand on l'entend hors de sa carte. */
private val NumberSetting.labels: Pair<Int, Int>
    get() = when (this) {
        NumberSetting.STEPS -> R.string.goals_settings_per_day to R.string.goal_steps
        NumberSetting.CHAPTERS -> R.string.goals_settings_per_day to R.string.goal_reading
        NumberSetting.SLEEP_MINUTES -> R.string.goals_settings_per_night to R.string.goal_sleep_duration
        NumberSetting.BEDTIME_TOLERANCE -> R.string.goals_settings_tolerance to R.string.goals_settings_tolerance
        NumberSetting.WATER_ML -> R.string.goals_settings_per_day to R.string.goal_water
        NumberSetting.GLASS_ML -> R.string.goals_settings_glass to R.string.goals_settings_glass
        NumberSetting.THRESHOLD -> R.string.goals_settings_threshold to R.string.goals_settings_threshold_subject
    }
