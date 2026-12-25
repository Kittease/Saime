package fr.saime.app.ui.focus

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import fr.saime.app.R
import fr.saime.app.focus.FocusCenter
import fr.saime.app.ui.components.PressableSurface
import fr.saime.app.ui.theme.Dimens
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing
import fr.saime.domain.engine.focus.FocusPhase
import fr.saime.domain.engine.focus.FocusStatus
import fr.saime.domain.model.FocusSegmentKind
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

@HiltViewModel
class FocusEntryViewModel @Inject constructor(center: FocusCenter) : ViewModel() {
    /** À part de l'état d'Aujourd'hui : seul ce bouton se redessine chaque seconde. */
    val status: StateFlow<FocusStatus?> =
        center.status.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), null)

    private companion object {
        const val STOP_AFTER_MILLIS = 5_000L
    }
}

/** L'entrée du minuteur sur Aujourd'hui : son nom, ou le segment en cours et le temps qui lui reste. */
@Composable
fun FocusEntry(onOpen: () -> Unit) {
    val viewModel = hiltViewModel<FocusEntryViewModel>()
    val status by viewModel.status.collectAsStateWithLifecycle()
    // Même place avant la lecture du minuteur : le bouton ne surgit pas.
    FocusEntryButton(status, onOpen)
}

@Composable
internal fun FocusEntryButton(status: FocusStatus?, onOpen: () -> Unit) {
    val colors = SaimeTheme.colors
    val active = status != null && status.phase != FocusPhase.IDLE
    PressableSurface(
        onClick = onOpen,
        shape = MaterialTheme.shapes.medium,
        faceColor = colors.surface,
        edgeColor = if (active) colors.sproutDeep else colors.outline,
        borderColor = if (active) colors.sproutDeep else colors.outline,
        haptic = HapticFeedbackType.ContextClick,
    ) {
        Row(
            Modifier
                .defaultMinSize(minHeight = Dimens.buttonHeight)
                .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(R.drawable.ic_focus), contentDescription = null, Modifier.size(Dimens.icon), colors.sprout)
            Text(entryText(status), color = colors.text, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun entryText(status: FocusStatus?): String {
    val step = status?.step ?: return stringResource(R.string.focus_title)
    return when (status.phase) {
        FocusPhase.IDLE -> stringResource(R.string.focus_title)
        FocusPhase.RUNNING ->
            stringResource(R.string.focus_entry_running, stringResource(step.kind.label), status.countdown)
        FocusPhase.PAUSED -> stringResource(R.string.focus_entry_suspended, status.countdown)
        FocusPhase.WAITING -> stringResource(
            when (step.kind) {
                FocusSegmentKind.FOCUS -> R.string.focus_entry_waiting_focus
                FocusSegmentKind.SHORT_BREAK -> R.string.focus_entry_waiting_short_break
                FocusSegmentKind.LONG_BREAK -> R.string.focus_entry_waiting_long_break
            },
        )
    }
}
