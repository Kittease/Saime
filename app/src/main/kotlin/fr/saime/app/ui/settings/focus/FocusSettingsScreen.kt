package fr.saime.app.ui.settings.focus

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import fr.saime.app.R
import fr.saime.app.focus.FocusCenter
import fr.saime.app.ui.components.SaimeCard
import fr.saime.app.ui.components.SectionHeader
import fr.saime.app.ui.goal.common.duration
import fr.saime.app.ui.nav.AppNavigator
import fr.saime.app.ui.nav.PageScaffold
import fr.saime.app.ui.settings.goals.Explanation
import fr.saime.app.ui.settings.goals.StepperRow
import fr.saime.app.ui.settings.goals.SwitchRow
import fr.saime.app.ui.theme.Spacing
import fr.saime.domain.engine.focus.FocusNumber
import fr.saime.domain.model.FocusSettings
import fr.saime.domain.repo.SettingsRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class FocusSettingsViewModel @Inject constructor(
    settings: SettingsRepository,
    private val center: FocusCenter,
) : ViewModel() {
    /** `null` le temps de lire les réglages. */
    val state: StateFlow<FocusSettings?> = settings.settings
        .map { it.focus }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), null)

    fun edit(transform: (FocusSettings) -> FocusSettings) {
        viewModelScope.launch { center.edit(transform) }
    }

    private companion object {
        const val STOP_AFTER_MILLIS = 5_000L
    }
}

/** Durées, enchaînement, son et écran du minuteur. Chaque changement s'enregistre aussitôt. */
@Composable
fun FocusSettingsScreen(navigator: AppNavigator) {
    val viewModel = hiltViewModel<FocusSettingsViewModel>()
    val state by viewModel.state.collectAsStateWithLifecycle()
    PageScaffold(stringResource(R.string.focus_title), onBack = navigator::back) { padding ->
        state?.let { FocusSettingsContent(it, viewModel::edit, Modifier.padding(padding)) }
    }
}

@Composable
internal fun FocusSettingsContent(
    settings: FocusSettings,
    onEdit: ((FocusSettings) -> FocusSettings) -> Unit,
    modifier: Modifier = Modifier,
) {
    val card = Modifier.fillMaxWidth()
    val section = Modifier.padding(top = Spacing.md)
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        SectionHeader(stringResource(R.string.focus_durations_title))
        SaimeCard(card) {
            FocusNumber.entries.forEach { NumberRow(it, settings, onEdit) }
            Explanation(stringResource(R.string.focus_settings_explanation))
        }

        SectionHeader(stringResource(R.string.focus_settings_chain_title), section)
        SaimeCard(card) {
            SwitchRow(
                stringResource(R.string.focus_settings_chain_break),
                settings.autoStartBreak,
                onChange = { on -> onEdit { it.copy(autoStartBreak = on) } },
            )
            Explanation(stringResource(R.string.focus_settings_chain_break_explanation))
            SwitchRow(
                stringResource(R.string.focus_settings_chain_focus),
                settings.autoStartFocus,
                onChange = { on -> onEdit { it.copy(autoStartFocus = on) } },
            )
            Explanation(stringResource(R.string.focus_settings_chain_focus_explanation))
        }

        SectionHeader(stringResource(R.string.focus_settings_end_title), section)
        SaimeCard(card) {
            SwitchRow(
                stringResource(R.string.focus_settings_end_sound),
                settings.endSound,
                onChange = { on -> onEdit { it.copy(endSound = on) } },
            )
            SwitchRow(
                stringResource(R.string.focus_settings_end_vibration),
                settings.endVibration,
                onChange = { on -> onEdit { it.copy(endVibration = on) } },
            )
            Explanation(stringResource(R.string.focus_settings_end_explanation))
        }

        SectionHeader(stringResource(R.string.focus_settings_screen_title), section)
        SaimeCard(card) {
            SwitchRow(
                stringResource(R.string.focus_settings_screen_on),
                settings.keepScreenOn,
                onChange = { on -> onEdit { it.copy(keepScreenOn = on) } },
            )
            Explanation(stringResource(R.string.focus_settings_screen_on_explanation))
        }
    }
}

@Composable
private fun NumberRow(
    number: FocusNumber,
    settings: FocusSettings,
    onEdit: ((FocusSettings) -> FocusSettings) -> Unit,
) {
    val value = number.valueIn(settings)
    val (label, subject) = number.labels
    StepperRow(
        label = stringResource(label),
        subject = stringResource(subject),
        value = if (number == FocusNumber.FOCUSES_PER_CYCLE) {
            stringResource(R.string.focus_settings_focuses, value)
        } else {
            LocalResources.current.duration(value)
        },
        canLower = number.below(settings) != null,
        canRaise = number.above(settings) != null,
        onStep = { up ->
            // Relu au moment d'enregistrer : deux appuis rapides font deux crans.
            onEdit { saved -> (if (up) number.above(saved) else number.below(saved))?.let { number.set(saved, it) } ?: saved }
        },
    )
}

/** Libellé de la ligne, et ce qu'elle règle quand on l'entend seule. */
private val FocusNumber.labels: Pair<Int, Int>
    get() = when (this) {
        FocusNumber.FOCUS_MINUTES -> R.string.focus_kind_focus to R.string.focus_kind_focus
        FocusNumber.SHORT_BREAK_MINUTES -> R.string.focus_kind_short_break to R.string.focus_kind_short_break
        FocusNumber.LONG_BREAK_MINUTES -> R.string.focus_kind_long_break to R.string.focus_kind_long_break
        FocusNumber.FOCUSES_PER_CYCLE ->
            R.string.focus_settings_long_break_every to R.string.focus_settings_long_break_every_subject
    }
