package fr.saime.app.ui.settings.notifications

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import fr.saime.app.R
import fr.saime.app.ui.components.SaimeButton
import fr.saime.app.ui.components.SectionHeader
import fr.saime.app.ui.goal.sleep.time
import fr.saime.app.ui.theme.Dimens
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing
import fr.saime.domain.engine.notif.QuietHours
import fr.saime.domain.engine.notif.QuietStartCheck
import java.time.LocalTime

/** Choix du début du silence. Une heure incohérente ne s'enregistre pas. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun QuietStartSheet(
    initial: LocalTime,
    wakeTime: LocalTime,
    onSave: (LocalTime) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        // Directement en entier : à moitié ouverte, le bouton serait caché.
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SaimeTheme.colors.surface,
        contentColor = SaimeTheme.colors.text,
    ) {
        QuietStartEditor(initial, wakeTime, onSave)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun QuietStartEditor(initial: LocalTime, wakeTime: LocalTime, onSave: (LocalTime) -> Unit) {
    val picker = rememberTimePickerState(initial.hour, initial.minute, is24Hour = true)
    val start = LocalTime.of(picker.hour, picker.minute)
    val check = QuietHours.check(start, wakeTime)
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(start = Spacing.xl, end = Spacing.xl, bottom = Spacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.lg),
    ) {
        SectionHeader(stringResource(R.string.notif_settings_quiet_start_title))
        TimePicker(picker)
        CheckLine(check, start, wakeTime)
        SaimeButton(
            stringResource(R.string.notif_settings_save),
            onClick = { onSave(start) },
            modifier = Modifier.fillMaxWidth(),
            enabled = check == QuietStartCheck.VALID,
        )
    }
}

/** Le silence obtenu, ou ce qui empêche d'enregistrer. */
@Composable
private fun CheckLine(check: QuietStartCheck, start: LocalTime, wakeTime: LocalTime) {
    val resources = LocalResources.current
    Row(
        Modifier
            .heightIn(min = Dimens.icon)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (check != QuietStartCheck.VALID) {
            Icon(Icons.Rounded.Warning, contentDescription = null, Modifier.size(Dimens.icon), SaimeTheme.colors.coral)
        }
        Text(
            when (check) {
                QuietStartCheck.VALID ->
                    stringResource(R.string.notif_settings_quiet_range, resources.time(start), resources.time(wakeTime))
                QuietStartCheck.SAME_AS_WAKE ->
                    stringResource(R.string.notif_settings_quiet_same, resources.time(wakeTime))
                QuietStartCheck.OUT_OF_RANGE -> stringResource(
                    R.string.notif_settings_quiet_out_of_range,
                    resources.time(QuietHours.EARLIEST_START),
                    resources.time(QuietHours.LATEST_START),
                )
            },
            color = SaimeTheme.colors.text,
            style = MaterialTheme.typography.titleSmall,
        )
    }
}
