package fr.saime.app.ui.goal.screentime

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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import fr.saime.app.R
import fr.saime.app.ui.components.ButtonStyle
import fr.saime.app.ui.components.SaimeButton
import fr.saime.app.ui.components.SaimeChip
import fr.saime.app.ui.goal.common.duration
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing
import fr.saime.domain.engine.screentime.AppLimit
import fr.saime.domain.model.TrackedApp

/** Limite d'une application : commencer à la suivre, changer sa limite ou ne plus la suivre. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LimitSheet(
    app: TrackedApp,
    tracked: Boolean,
    last: Boolean,
    loadIcon: suspend (String) -> ImageBitmap?,
    onSave: (Int) -> Unit,
    onUntrack: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        // Directement en entier : à moitié ouverte, les boutons seraient cachés.
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SaimeTheme.colors.surface,
        contentColor = SaimeTheme.colors.text,
    ) {
        LimitEditor(app, tracked, last, loadIcon, onSave, onUntrack)
    }
}

@Composable
internal fun LimitEditor(
    app: TrackedApp,
    tracked: Boolean,
    /** C'est la seule application suivie. */
    last: Boolean,
    loadIcon: suspend (String) -> ImageBitmap?,
    onSave: (Int) -> Unit,
    onUntrack: () -> Unit,
) {
    var limit by rememberSaveable(app.packageName) { mutableIntStateOf(app.limitMinutes) }
    val colors = SaimeTheme.colors
    val type = MaterialTheme.typography
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(start = Spacing.xl, end = Spacing.xl, bottom = Spacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.lg),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppIcon(app.packageName, loadIcon)
            Text(app.label, Modifier.weight(1f), color = colors.text, style = type.titleLarge)
        }
        LimitStepper(limit, onChange = { limit = it })
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            AppLimit.PRESETS.forEach { preset ->
                SaimeChip(
                    LocalResources.current.duration(preset),
                    selected = limit == preset,
                    onClick = { limit = preset },
                )
            }
        }
        SaimeButton(
            stringResource(if (tracked) R.string.tracked_apps_save else R.string.tracked_apps_start),
            onClick = { onSave(limit) },
            modifier = Modifier.fillMaxWidth(),
        )
        if (tracked) {
            if (last) {
                Text(
                    stringResource(R.string.tracked_apps_last),
                    color = colors.textMuted,
                    style = type.bodyMedium,
                    textAlign = TextAlign.Center,
                )
            }
            SaimeButton(
                stringResource(R.string.tracked_apps_stop),
                onClick = onUntrack,
                modifier = Modifier.fillMaxWidth(),
                style = ButtonStyle.QUIET,
            )
        }
    }
}

@Composable
private fun LimitStepper(limit: Int, onChange: (Int) -> Unit) {
    val type = MaterialTheme.typography
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SaimeButton(
            stringResource(R.string.tracked_apps_less, AppLimit.STEP),
            onClick = { onChange(AppLimit.below(limit)) },
            style = ButtonStyle.SECONDARY,
            enabled = limit > AppLimit.RANGE.first,
        )
        Column(
            Modifier
                .weight(1f)
                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                stringResource(R.string.tracked_apps_limit_label),
                color = SaimeTheme.colors.textMuted,
                style = type.labelMedium,
            )
            Text(
                LocalResources.current.duration(limit),
                color = SaimeTheme.colors.text,
                style = type.headlineMedium,
                maxLines = 1,
            )
        }
        SaimeButton(
            stringResource(R.string.tracked_apps_more, AppLimit.STEP),
            onClick = { onChange(AppLimit.above(limit)) },
            style = ButtonStyle.SECONDARY,
            enabled = limit < AppLimit.RANGE.last,
        )
    }
}
