package fr.saime.app.ui.settings.notifications

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import fr.saime.app.R
import fr.saime.app.ui.components.ButtonStyle
import fr.saime.app.ui.components.SaimeButton
import fr.saime.app.ui.components.SaimeCard
import fr.saime.app.ui.goal.sleep.time
import fr.saime.app.ui.theme.Dimens
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing
import fr.saime.app.ui.theme.visuals
import fr.saime.domain.engine.notif.goal
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.NotificationIntensity
import fr.saime.domain.model.NotificationKind
import fr.saime.domain.model.Settings
import fr.saime.domain.usecase.CONFIGURABLE_KINDS
import java.time.LocalTime

/** Le téléphone n'affichera pas tout ou partie des rappels, et comment y remédier. */
@Composable
internal fun BlockedCard(block: SystemBlock, onAllow: () -> Unit, onOpenPhoneSettings: () -> Unit) {
    SaimeCard(Modifier.fillMaxWidth()) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Warning, contentDescription = null, Modifier.size(Dimens.icon), SaimeTheme.colors.coral)
            Title(
                stringResource(
                    when (block) {
                        SystemBlock.All -> R.string.notif_settings_blocked_title
                        is SystemBlock.Channels -> R.string.notif_settings_channels_blocked_title
                    },
                ),
            )
        }
        when (block) {
            SystemBlock.All -> {
                Explanation(stringResource(R.string.notif_settings_blocked_text))
                SaimeButton(stringResource(R.string.notif_settings_allow), onAllow, Modifier.fillMaxWidth())
                SaimeButton(
                    stringResource(R.string.notif_settings_open_phone_settings),
                    onOpenPhoneSettings,
                    Modifier.fillMaxWidth(),
                    style = ButtonStyle.QUIET,
                )
            }
            is SystemBlock.Channels -> {
                val names = block.channels.map { stringResource(it.label) }.joinToString()
                Explanation(stringResource(R.string.notif_settings_channels_blocked_text, names))
                SaimeButton(
                    stringResource(R.string.notif_settings_open_phone_settings),
                    onOpenPhoneSettings,
                    Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
internal fun IntensityOptions(chosen: NotificationIntensity, onChoose: (NotificationIntensity) -> Unit) {
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        NotificationIntensity.entries.forEach { intensity ->
            val selected = intensity == chosen
            SaimeCard(
                Modifier
                    .fillMaxWidth()
                    .semantics(mergeDescendants = true) {
                        role = Role.RadioButton
                        this.selected = selected
                    },
                onClick = { onChoose(intensity) },
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // L'appui est celui de la carte entière.
                    RadioButton(selected, onClick = null)
                    Column {
                        Title(
                            stringResource(
                                R.string.notif_settings_intensity_name,
                                stringResource(intensity.label),
                                intensity.dailyBudget,
                            ),
                        )
                        Explanation(stringResource(intensity.explanation))
                    }
                }
            }
        }
    }
    Explanation(stringResource(R.string.notif_settings_intensity_note))
}

/** Aperçu : change avec chaque réglage de la page. */
@Composable
internal fun TypicalDayCard(day: TypicalDay?) {
    SaimeCard(Modifier.fillMaxWidth()) {
        Explanation(stringResource(R.string.notif_settings_preview_explanation))
        if (day == null) return@SaimeCard
        Column(
            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            if (day.slots.isEmpty()) {
                Title(
                    stringResource(
                        if (day.paused) R.string.notif_settings_preview_paused else R.string.notif_settings_preview_empty,
                    ),
                )
            }
            day.slots.forEach { slot ->
                Row(
                    Modifier.semantics(mergeDescendants = true) {},
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                    Title(LocalResources.current.time(slot.at))
                    Text(
                        stringResource(slot.kind.label),
                        color = SaimeTheme.colors.text,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
        }
    }
}

/** Le silence, et le rythme dont il dépend. Lever et coucher se changent sur la page Objectifs et rythme. */
@Composable
internal fun QuietCard(settings: Settings, onEditStart: () -> Unit, onEditRhythm: () -> Unit) {
    SaimeCard(Modifier.fillMaxWidth()) {
        TimeRow(R.string.notif_settings_quiet_start, settings.notifications.quietStart, onEditStart)
        TimeRow(R.string.notif_settings_quiet_end, settings.wakeTime, onEditRhythm)
        TimeRow(R.string.notif_settings_bedtime, settings.targets.bedtime, onEditRhythm)
        Explanation(
            stringResource(
                if (GoalId.BEDTIME in settings.enabledGoals) {
                    R.string.notif_settings_quiet_explanation
                } else {
                    R.string.notif_settings_quiet_explanation_no_bedtime
                },
            ),
        )
    }
}

@Composable
private fun TimeRow(@StringRes label: Int, time: LocalTime, onEdit: () -> Unit) {
    val name = stringResource(label)
    val description = stringResource(R.string.notif_settings_change_description, name)
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            Modifier
                .weight(1f)
                .semantics(mergeDescendants = true) {},
        ) {
            Text(name, color = SaimeTheme.colors.textMuted, style = MaterialTheme.typography.labelMedium)
            Text(
                LocalResources.current.time(time),
                color = SaimeTheme.colors.text,
                style = MaterialTheme.typography.titleLarge,
            )
        }
        SaimeButton(
            stringResource(R.string.notif_settings_change),
            onEdit,
            Modifier.semantics { contentDescription = description },
            style = ButtonStyle.SECONDARY,
        )
    }
}

@Composable
internal fun KindsCard(settings: Settings, onChange: (NotificationKind, Boolean) -> Unit) {
    SaimeCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.lg)) {
            CONFIGURABLE_KINDS.forEach { kind ->
                val goalOff = kind.goal?.takeIf { it !in settings.enabledGoals }
                KindRow(
                    kind = kind,
                    explanation = if (goalOff == null) {
                        stringResource(kind.explanation)
                    } else {
                        stringResource(R.string.notif_settings_kind_goal_off, stringResource(goalOff.visuals.label))
                    },
                    checked = goalOff == null && kind !in settings.notifications.disabledKinds,
                    enabled = goalOff == null,
                    onChange = { onChange(kind, it) },
                )
            }
        }
    }
}

/** Toute la ligne bascule. */
@Composable
private fun KindRow(
    kind: NotificationKind,
    explanation: String,
    checked: Boolean,
    enabled: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(checked, enabled, Role.Switch, onValueChange = onChange),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Title(stringResource(kind.label))
            Explanation(explanation)
        }
        Switch(checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
private fun Title(text: String) =
    Text(text, color = SaimeTheme.colors.text, style = MaterialTheme.typography.titleMedium)

@Composable
private fun Explanation(text: String) =
    Text(text, color = SaimeTheme.colors.textMuted, style = MaterialTheme.typography.bodyMedium)

private val NotificationIntensity.label: Int
    @StringRes get() = when (this) {
        NotificationIntensity.GENTLE -> R.string.notif_settings_gentle
        NotificationIntensity.STANDARD -> R.string.notif_settings_standard
        NotificationIntensity.INTENSE -> R.string.notif_settings_intense
    }

private val NotificationIntensity.explanation: Int
    @StringRes get() = when (this) {
        NotificationIntensity.GENTLE -> R.string.notif_settings_gentle_explanation
        NotificationIntensity.STANDARD -> R.string.notif_settings_standard_explanation
        NotificationIntensity.INTENSE -> R.string.notif_settings_intense_explanation
    }

internal val NotificationKind.label: Int
    @StringRes get() = when (this) {
        NotificationKind.MORNING_BRIEF -> R.string.notif_settings_kind_morning_brief
        NotificationKind.ANCHOR_READING -> R.string.notif_settings_kind_reading
        NotificationKind.ANCHOR_SPORT -> R.string.notif_settings_kind_sport
        NotificationKind.BEHIND_WATER -> R.string.notif_settings_kind_water
        NotificationKind.BEHIND_STEPS -> R.string.notif_settings_kind_steps
        NotificationKind.STREAK_SAVER -> R.string.notif_settings_kind_streak
        NotificationKind.WIND_DOWN -> R.string.notif_settings_kind_wind_down
        NotificationKind.WEEKLY_RECAP -> R.string.notif_settings_kind_recap
        NotificationKind.FRESH_START -> R.string.notif_settings_kind_fresh_start
        NotificationKind.FAREWELL -> R.string.notif_settings_kind_farewell
    }

private val NotificationKind.explanation: Int
    @StringRes get() = when (this) {
        NotificationKind.MORNING_BRIEF -> R.string.notif_settings_kind_morning_brief_explanation
        NotificationKind.ANCHOR_READING -> R.string.notif_settings_kind_reading_explanation
        NotificationKind.ANCHOR_SPORT -> R.string.notif_settings_kind_sport_explanation
        NotificationKind.BEHIND_WATER -> R.string.notif_settings_kind_water_explanation
        NotificationKind.BEHIND_STEPS -> R.string.notif_settings_kind_steps_explanation
        NotificationKind.STREAK_SAVER -> R.string.notif_settings_kind_streak_explanation
        NotificationKind.WIND_DOWN -> R.string.notif_settings_kind_wind_down_explanation
        NotificationKind.WEEKLY_RECAP -> R.string.notif_settings_kind_recap_explanation
        NotificationKind.FRESH_START -> R.string.notif_settings_kind_fresh_start_explanation
        NotificationKind.FAREWELL -> error("Ce type ne se règle pas : CONFIGURABLE_KINDS")
    }
