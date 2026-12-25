package fr.saime.app.ui.settings.goals

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.saime.app.R
import fr.saime.app.ui.components.SaimeCard
import fr.saime.app.ui.components.SavedTextField
import fr.saime.app.ui.components.SectionHeader
import fr.saime.app.ui.goal.sleep.time
import fr.saime.app.ui.nav.AppNavigator
import fr.saime.app.ui.nav.PageScaffold
import fr.saime.app.ui.nav.Route
import fr.saime.app.ui.theme.Spacing
import fr.saime.domain.engine.day.activeGoals
import fr.saime.domain.engine.settings.GoalsEdit
import fr.saime.domain.engine.settings.NumberSetting
import fr.saime.domain.engine.settings.TimeSetting
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.Settings

private const val MAX_NAME_LENGTH = 30

/** Objectifs, cibles, seuil, rythme et pause. Chaque changement s'enregistre aussitôt. */
@Composable
fun GoalsSettingsScreen(navigator: AppNavigator) {
    val viewModel = hiltViewModel<GoalsSettingsViewModel>()
    val state by viewModel.state.collectAsStateWithLifecycle()
    PageScaffold(
        stringResource(R.string.settings_goals_title),
        // La page se réduit au-dessus du clavier, pour que le champ du prénom reste visible.
        modifier = Modifier.imePadding(),
        onBack = navigator::back,
    ) { padding ->
        state?.let { GoalsSettingsContent(it, viewModel::edit, navigator::open, Modifier.padding(padding)) }
    }
}

@Composable
internal fun GoalsSettingsContent(
    state: GoalsSettingsState,
    onEdit: (GoalsEdit) -> Unit,
    onOpen: (Route) -> Unit,
    modifier: Modifier = Modifier,
) {
    val settings = state.settings
    val fullWidth = Modifier.fillMaxWidth()
    var picking by rememberSaveable { mutableStateOf<TimeSetting?>(null) }
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        SectionHeader(stringResource(R.string.goals_settings_goals_title))
        GoalId.entries.forEach { goal ->
            GoalSettingCard(goal, settings, onEdit, onOpen, onPickTime = { picking = it }, fullWidth)
        }

        SectionHeader(stringResource(R.string.goals_settings_threshold_title), Modifier.padding(top = Spacing.md))
        ThresholdCard(settings, onEdit, fullWidth)

        SectionHeader(stringResource(R.string.goals_settings_rhythm_title), Modifier.padding(top = Spacing.md))
        RhythmCard(settings, onEdit, onPickTime = { picking = it }, fullWidth)

        SectionHeader(stringResource(R.string.goals_settings_pause_title), Modifier.padding(top = Spacing.md))
        PauseCard(state, onEdit, fullWidth)
    }
    picking?.let { setting ->
        TimeSheet(
            setting = setting,
            initial = setting.valueIn(settings),
            onSave = {
                picking = null
                onEdit(GoalsEdit.SetTime(setting, it))
            },
            onDismiss = { picking = null },
        )
    }
}

/** Le seuil et la règle qu'il fixe (conception §3). */
@Composable
internal fun ThresholdCard(settings: Settings, onEdit: (GoalsEdit) -> Unit, modifier: Modifier) {
    SaimeCard(modifier) {
        NumberRow(NumberSetting.THRESHOLD, settings, onEdit)
        Explanation(
            LocalResources.current.getQuantityString(
                R.plurals.goals_settings_threshold_explanation,
                settings.activeGoals.size,
                settings.activeGoals.size,
            ),
        )
    }
}

@Composable
private fun RhythmCard(
    settings: Settings,
    onEdit: (GoalsEdit) -> Unit,
    onPickTime: (TimeSetting) -> Unit,
    modifier: Modifier,
) {
    SaimeCard(modifier) {
        EditRow(
            label = stringResource(R.string.goals_settings_wake),
            value = LocalResources.current.time(settings.wakeTime),
            onEdit = { onPickTime(TimeSetting.WAKE) },
        )
        Explanation(stringResource(R.string.goals_settings_wake_explanation))
        FirstNameField(settings.firstName, onEdit, Modifier.fillMaxWidth())
    }
}

@Composable
internal fun FirstNameField(firstName: String, onEdit: (GoalsEdit) -> Unit, modifier: Modifier = Modifier) {
    SavedTextField(
        saved = firstName,
        state = rememberTextFieldState(firstName),
        onSave = { onEdit(GoalsEdit.SetFirstName(it)) },
        label = stringResource(R.string.goals_settings_name),
        placeholder = stringResource(R.string.goals_settings_name_placeholder),
        clearDescription = stringResource(R.string.goals_settings_name_clear),
        maxLength = MAX_NAME_LENGTH,
        modifier = modifier,
        capitalization = KeyboardCapitalization.Words,
    )
}
