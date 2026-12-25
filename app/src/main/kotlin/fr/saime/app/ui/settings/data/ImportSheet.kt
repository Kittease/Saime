package fr.saime.app.ui.settings.data

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import fr.saime.app.R
import fr.saime.app.ui.components.ButtonStyle
import fr.saime.app.ui.components.SaimeButton
import fr.saime.app.ui.components.SectionHeader
import fr.saime.app.ui.journey.dayAndMonth
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing
import fr.saime.domain.backup.BackupPreview
import java.time.LocalDate

/** Ce que contient le fichier choisi, et la confirmation avant de remplacer les données. Fermer revient à annuler. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ImportSheet(preview: BackupPreview, onConfirm: () -> Unit, onCancel: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onCancel,
        // Directement en entier : à moitié ouverte, les boutons seraient cachés.
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SaimeTheme.colors.surface,
        contentColor = SaimeTheme.colors.text,
    ) {
        ImportPreview(preview, onConfirm, onCancel)
    }
}

@Composable
internal fun ImportPreview(preview: BackupPreview, onConfirm: () -> Unit, onCancel: () -> Unit) {
    val colors = SaimeTheme.colors
    val exportedOn = preview.exportedOn.withYear()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(start = Spacing.xl, end = Spacing.xl, bottom = Spacing.xl),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        SectionHeader(stringResource(R.string.data_preview_title))
        PreviewRow(stringResource(R.string.data_preview_exported), exportedOn)
        PreviewRow(
            stringResource(R.string.data_preview_period),
            preview.period?.let {
                stringResource(R.string.data_preview_period_value, it.start.withYear(), it.endInclusive.withYear())
            } ?: stringResource(R.string.data_preview_period_empty),
        )
        PreviewRow(
            stringResource(R.string.data_preview_streak),
            pluralStringResource(R.plurals.data_preview_days, preview.streak, preview.streak),
        )
        PreviewRow(stringResource(R.string.data_preview_level), preview.level.toString())
        PreviewRow(
            stringResource(R.string.data_preview_content),
            stringResource(
                R.string.data_preview_content_value,
                pluralStringResource(R.plurals.data_preview_days, preview.dayCount, preview.dayCount),
                pluralStringResource(R.plurals.data_preview_entries, preview.entryCount, preview.entryCount),
            ),
        )
        Text(
            stringResource(R.string.data_preview_warning),
            color = colors.text,
            style = MaterialTheme.typography.titleSmall,
        )
        if (preview.isOutdated) {
            Text(
                stringResource(R.string.data_preview_outdated, exportedOn),
                color = colors.textMuted,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        SaimeButton(stringResource(R.string.data_preview_confirm), onConfirm, Modifier.fillMaxWidth())
        SaimeButton(
            stringResource(R.string.data_preview_cancel),
            onCancel,
            Modifier.fillMaxWidth(),
            style = ButtonStyle.QUIET,
        )
    }
}

@Composable
private fun PreviewRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
    ) {
        Text(label, color = SaimeTheme.colors.textMuted, style = MaterialTheme.typography.bodyMedium)
        Text(
            text = value,
            modifier = Modifier.weight(1f),
            color = SaimeTheme.colors.text,
            textAlign = TextAlign.End,
            style = MaterialTheme.typography.titleSmall,
        )
    }
}

/** « 24 décembre 2026 » : un export peut dater de l'année d'avant. */
private fun LocalDate.withYear(): String = "${dayAndMonth()} $year"
