package fr.saime.app.ui.goal.sport

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import fr.saime.app.R
import fr.saime.app.ui.components.ButtonStyle
import fr.saime.app.ui.components.SaimeButton
import fr.saime.app.ui.components.SaimeChip
import fr.saime.app.ui.components.SectionHeader
import fr.saime.app.ui.goal.common.duration
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing
import fr.saime.domain.engine.sport.SessionInput
import fr.saime.domain.model.SportStepType

/** Saisie d'une séance : son type et, si on veut, sa durée. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SessionEditorSheet(initialType: SportStepType, onSave: (SessionInput) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SaimeTheme.colors.surface,
        contentColor = SaimeTheme.colors.text,
    ) {
        SessionEditor(initialType, onSave)
    }
}

@Composable
internal fun SessionEditor(initialType: SportStepType, onSave: (SessionInput) -> Unit) {
    var type by rememberSaveable { mutableStateOf(initialType) }
    var minutes by rememberSaveable { mutableIntStateOf(0) }
    val input = SessionInput(type, minutes)
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(start = Spacing.xl, end = Spacing.xl, bottom = Spacing.xl),
        verticalArrangement = Arrangement.spacedBy(Spacing.lg),
    ) {
        SectionHeader(stringResource(R.string.sport_editor_title))
        TypeChips(type, onChoose = { type = it })
        Text(
            stringResource(R.string.sport_editor_duration),
            color = SaimeTheme.colors.text,
            style = MaterialTheme.typography.titleMedium,
        )
        DurationStepper(input, onChange = { minutes = it.durationMinutes })
        SaimeButton(
            stringResource(R.string.sport_editor_save),
            onClick = { onSave(input) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** Cardio ou renfo. */
@Composable
internal fun TypeChips(selected: SportStepType, onChoose: (SportStepType) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        listOf(SportStepType.CARDIO, SportStepType.STRENGTH).forEach { type ->
            SaimeChip(
                stringResource(type.label).replaceFirstChar(Char::uppercase),
                icon = painterResource(type.icon),
                selected = type == selected,
                onClick = { onChoose(type) },
            )
        }
    }
}

@Composable
private fun DurationStepper(input: SessionInput, onChange: (SessionInput) -> Unit) {
    val resources = LocalResources.current
    val minutes = input.durationMinutes
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SaimeButton(
            stringResource(R.string.sport_editor_shorter, SessionInput.STEP),
            onClick = { onChange(input.shorter()) },
            style = ButtonStyle.SECONDARY,
            enabled = input.canShorten,
        )
        Text(
            if (minutes == 0) stringResource(R.string.sport_editor_no_duration) else resources.duration(minutes),
            Modifier
                .weight(1f)
                .semantics { liveRegion = LiveRegionMode.Polite },
            color = SaimeTheme.colors.text,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        SaimeButton(
            stringResource(R.string.sport_editor_longer, SessionInput.STEP),
            onClick = { onChange(input.longer()) },
            style = ButtonStyle.SECONDARY,
            enabled = input.canLengthen,
        )
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        SessionInput.SHORTCUTS.forEach { shortcut ->
            SaimeChip(
                resources.duration(shortcut),
                selected = shortcut == minutes,
                onClick = { onChange(input.copy(durationMinutes = shortcut)) },
            )
        }
    }
}
