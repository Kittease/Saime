package fr.saime.app.ui.goal.sleep

import android.content.res.Resources
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerSelectionMode
import androidx.compose.material3.TimePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import fr.saime.app.R
import fr.saime.app.ui.components.SaimeButton
import fr.saime.app.ui.components.SectionHeader
import fr.saime.app.ui.goal.common.duration
import fr.saime.app.ui.theme.Dimens
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing
import fr.saime.app.ui.theme.soft
import fr.saime.domain.engine.sleep.NightCheck
import fr.saime.domain.engine.sleep.NightInput
import java.time.LocalTime

/**
 * Saisie d'une nuit par ses heures de coucher et de réveil. Une nuit incohérente ne s'enregistre pas.
 *
 * @param counts à quels jours compte cette nuit.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NightEditorSheet(
    known: Boolean,
    counts: String,
    initial: NightInput,
    check: (NightInput) -> NightCheck,
    onSave: (NightInput) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        // Directement en entier : à moitié ouverte, le bouton serait caché.
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SaimeTheme.colors.surface,
        contentColor = SaimeTheme.colors.text,
    ) {
        NightEditor(known, counts, initial, check, onSave)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NightEditor(
    known: Boolean,
    counts: String,
    initial: NightInput,
    check: (NightInput) -> NightCheck,
    onSave: (NightInput) -> Unit,
) {
    // Les deux heures gardent leur valeur de départ, même si une synchro change la nuit pendant la saisie.
    val bedtime = rememberTimePickerState(initial.bedtime.hour, initial.bedtime.minute, is24Hour = true)
    val wake = rememberTimePickerState(initial.wake.hour, initial.wake.minute, is24Hour = true)
    var editingWake by rememberSaveable { mutableStateOf(false) }
    val input = NightInput(bedtime.time, wake.time)
    val result = check(input)
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(start = Spacing.xl, end = Spacing.xl, bottom = Spacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.lg),
    ) {
        SectionHeader(stringResource(if (known) R.string.sleep_editor_correct else R.string.sleep_editor_enter))
        Text(
            counts,
            Modifier.fillMaxWidth(),
            color = SaimeTheme.colors.textMuted,
            style = MaterialTheme.typography.bodyMedium,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            TimeTab(stringResource(R.string.sleep_bedtime), input.bedtime, !editingWake, Modifier.weight(1f)) {
                bedtime.selection = TimePickerSelectionMode.Hour
                editingWake = false
            }
            TimeTab(stringResource(R.string.sleep_wake), input.wake, editingWake, Modifier.weight(1f)) {
                wake.selection = TimePickerSelectionMode.Hour
                editingWake = true
            }
        }
        key(editingWake) { TimePicker(if (editingWake) wake else bedtime) }
        CheckLine(result)
        SaimeButton(
            stringResource(R.string.sleep_save),
            onClick = { onSave(input) },
            modifier = Modifier.fillMaxWidth(),
            enabled = result is NightCheck.Valid,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
private val TimePickerState.time: LocalTime get() = LocalTime.of(hour, minute)

@Composable
private fun TimeTab(label: String, time: LocalTime, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = SaimeTheme.colors
    val shape = MaterialTheme.shapes.medium
    Column(
        modifier
            .clip(shape)
            .selectable(selected, role = Role.Tab, onClick = onClick)
            .background(if (selected) colors.sprout.soft() else colors.surface)
            .border(Dimens.border, if (selected) colors.sprout else colors.outline, shape)
            .padding(Spacing.md),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(label, color = colors.textMuted, style = MaterialTheme.typography.labelMedium)
        Text(LocalResources.current.time(time), color = colors.text, style = MaterialTheme.typography.titleLarge)
    }
}

/** La durée obtenue, ou ce qui empêche d'enregistrer. */
@Composable
private fun CheckLine(result: NightCheck) {
    Row(
        Modifier
            .heightIn(min = Dimens.icon)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (result is NightCheck.Invalid) {
            Icon(Icons.Rounded.Warning, contentDescription = null, Modifier.size(Dimens.icon), SaimeTheme.colors.coral)
        }
        Text(
            LocalResources.current.checkText(result),
            color = SaimeTheme.colors.text,
            style = MaterialTheme.typography.titleSmall,
        )
    }
}

private fun Resources.checkText(result: NightCheck): String = when (result) {
    is NightCheck.Valid -> getString(R.string.sleep_editor_duration, duration(result.sleepMinutes))
    NightCheck.Invalid.WAKE_BEFORE_BEDTIME -> getString(R.string.sleep_error_order)
    NightCheck.Invalid.TOO_LONG -> getString(R.string.sleep_error_too_long, NightInput.MAX_NIGHT.toHours())
    NightCheck.Invalid.NOT_OVER -> getString(R.string.sleep_error_not_over)
}
