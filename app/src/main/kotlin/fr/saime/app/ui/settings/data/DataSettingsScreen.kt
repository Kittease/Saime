package fr.saime.app.ui.settings.data

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.saime.app.R
import fr.saime.app.ui.components.ButtonStyle
import fr.saime.app.ui.components.SaimeButton
import fr.saime.app.ui.components.SaimeCard
import fr.saime.app.ui.nav.AppNavigator
import fr.saime.app.ui.nav.PageScaffold
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing

private const val JSON = "application/json"

/** Un gestionnaire de fichiers ne reconnaît pas toujours un `.json` : il le dit alors texte, ou de type inconnu. */
private val READABLE_TYPES = arrayOf(JSON, "text/plain", "application/octet-stream")

/** Export et import de toutes les données, dans un fichier choisi avec le sélecteur du système. */
@Composable
fun DataSettingsScreen(navigator: AppNavigator) {
    val viewModel = hiltViewModel<DataSettingsViewModel>()
    val state by viewModel.state.collectAsStateWithLifecycle()
    // Sans fichier choisi, il n'y a rien à faire.
    val create = rememberLauncherForActivityResult(CreateDocument(JSON)) { it?.let(viewModel::export) }
    val open = rememberLauncherForActivityResult(OpenDocument()) { it?.let(viewModel::open) }

    PageScaffold(stringResource(R.string.settings_data_title), onBack = navigator::back) { padding ->
        DataSettingsContent(
            state = state,
            onExport = { create.launch(viewModel.fileName()) },
            onChooseFile = { open.launch(READABLE_TYPES) },
            modifier = Modifier.padding(padding),
        )
    }
    state.preview?.let { ImportSheet(it, viewModel::confirmImport, viewModel::cancelImport) }
}

@Composable
internal fun DataSettingsContent(
    state: DataSettingsState,
    onExport: () -> Unit,
    onChooseFile: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        DataCard(
            title = stringResource(R.string.data_export_title),
            explanation = stringResource(R.string.data_export_explanation),
            outcome = state.outcome?.takeIf { it.isExport },
        ) {
            SaimeButton(
                stringResource(R.string.data_export_action),
                onExport,
                Modifier.fillMaxWidth(),
                enabled = !state.busy,
            )
        }
        DataCard(
            title = stringResource(R.string.data_import_title),
            explanation = stringResource(R.string.data_import_explanation),
            outcome = state.outcome?.takeUnless { it.isExport },
        ) {
            SaimeButton(
                stringResource(R.string.data_import_action),
                onChooseFile,
                Modifier.fillMaxWidth(),
                style = ButtonStyle.SECONDARY,
                enabled = !state.busy,
            )
        }
    }
}

@Composable
private fun DataCard(title: String, explanation: String, outcome: DataOutcome?, button: @Composable () -> Unit) {
    val colors = SaimeTheme.colors
    SaimeCard(Modifier.fillMaxWidth()) {
        Text(title, color = colors.text, style = MaterialTheme.typography.titleMedium)
        Text(explanation, color = colors.textMuted, style = MaterialTheme.typography.bodyMedium)
        button()
        if (outcome != null) {
            Text(
                text = stringResource(outcome.message),
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                color = colors.text,
                style = MaterialTheme.typography.titleSmall,
            )
        }
    }
}

private val DataOutcome.isExport get() = this == DataOutcome.EXPORTED || this == DataOutcome.EXPORT_FAILED

@get:StringRes
private val DataOutcome.message: Int
    get() = when (this) {
        DataOutcome.EXPORTED -> R.string.data_exported
        DataOutcome.EXPORT_FAILED -> R.string.data_export_failed
        DataOutcome.IMPORTED -> R.string.data_imported
        DataOutcome.IMPORT_FAILED -> R.string.data_import_failed
        DataOutcome.UNREADABLE -> R.string.data_import_unreadable
        DataOutcome.NEWER_VERSION -> R.string.data_import_newer_version
    }
