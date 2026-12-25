package fr.saime.app.ui.settings.sport

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.saime.app.R
import fr.saime.app.ui.components.SaimeCard
import fr.saime.app.ui.components.SaimeChip
import fr.saime.app.ui.components.SectionHeader
import fr.saime.app.ui.goal.sport.icon
import fr.saime.app.ui.goal.sport.label
import fr.saime.app.ui.nav.AppNavigator
import fr.saime.app.ui.nav.PageScaffold
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing
import fr.saime.domain.engine.sport.CycleEdit
import fr.saime.domain.engine.sport.canRemoveStep
import fr.saime.domain.model.SportStepType

/** Éditeur du cycle de sport : ses étapes, celle due aujourd'hui et ce que cela donne. Tout s'enregistre aussitôt. */
@Composable
fun SportSettingsScreen(navigator: AppNavigator) {
    val viewModel = hiltViewModel<SportSettingsViewModel>()
    val state by viewModel.state.collectAsStateWithLifecycle()
    PageScaffold(stringResource(R.string.settings_sport_title), onBack = navigator::back) { padding ->
        state?.let { SportSettingsContent(it, viewModel::edit, Modifier.padding(padding)) }
    }
}

@Composable
internal fun SportSettingsContent(
    state: SportSettingsState,
    onEdit: (CycleEdit) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Muted(stringResource(R.string.sport_settings_explanation))
        SaimeCard(Modifier.fillMaxWidth()) {
            CycleStepList(state.day, onEdit)
            if (!state.day.canRemoveStep) Muted(stringResource(R.string.sport_settings_last_step))
        }

        SectionHeader(stringResource(R.string.sport_settings_add), Modifier.padding(top = Spacing.md))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            SportStepType.entries.forEach { type ->
                SaimeChip(
                    stringResource(type.label).replaceFirstChar(Char::uppercase),
                    icon = painterResource(type.icon),
                    onClick = { onEdit(CycleEdit.Add(type)) },
                )
            }
        }

        SectionHeader(stringResource(R.string.sport_settings_preview_title), Modifier.padding(top = Spacing.md))
        CyclePreview(state.preview, Modifier.fillMaxWidth())
    }
}

@Composable
internal fun Muted(text: String) {
    Text(text, color = SaimeTheme.colors.textMuted, style = MaterialTheme.typography.bodyMedium)
}
