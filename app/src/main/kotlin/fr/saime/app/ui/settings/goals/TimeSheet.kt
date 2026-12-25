package fr.saime.app.ui.settings.goals

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.text.style.TextAlign
import fr.saime.app.R
import fr.saime.app.ui.components.SaimeButton
import fr.saime.app.ui.components.SectionHeader
import fr.saime.app.ui.goal.sleep.time
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing
import fr.saime.domain.engine.settings.TimeSetting
import java.time.LocalTime

/** Choix d'une heure du rythme. Une heure hors de la plage acceptée ne s'enregistre pas. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TimeSheet(
    setting: TimeSetting,
    initial: LocalTime,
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
        TimeEditor(setting, initial, onSave)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TimeEditor(setting: TimeSetting, initial: LocalTime, onSave: (LocalTime) -> Unit) {
    val resources = LocalResources.current
    val picker = rememberTimePickerState(initial.hour, initial.minute, is24Hour = true)
    val time = LocalTime.of(picker.hour, picker.minute)
    val accepted = setting.accepts(time)
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(start = Spacing.xl, end = Spacing.xl, bottom = Spacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.lg),
    ) {
        SectionHeader(
            stringResource(
                when (setting) {
                    TimeSetting.BEDTIME -> R.string.goals_settings_bedtime_title
                    TimeSetting.WAKE -> R.string.goals_settings_wake_title
                },
            ),
        )
        TimePicker(picker)
        Text(
            stringResource(
                R.string.goals_settings_time_range,
                resources.time(setting.earliest),
                resources.time(setting.latest),
            ),
            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            color = if (accepted) SaimeTheme.colors.textMuted else SaimeTheme.colors.text,
            style = if (accepted) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.titleSmall,
            textAlign = TextAlign.Center,
        )
        SaimeButton(
            stringResource(R.string.goals_settings_save),
            onClick = { onSave(time) },
            modifier = Modifier.fillMaxWidth(),
            enabled = accepted,
        )
    }
}
