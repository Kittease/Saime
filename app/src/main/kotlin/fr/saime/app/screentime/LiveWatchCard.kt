package fr.saime.app.screentime

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import fr.saime.app.R
import fr.saime.app.sync.DaySync
import fr.saime.app.ui.components.SaimeCard
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing
import fr.saime.domain.repo.SettingsRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class LiveWatchViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val sync: DaySync,
) : ViewModel() {
    /** `null` le temps de lire les réglages. */
    val enabled: StateFlow<Boolean?> = settings.settings.map { it.notifications.liveWatch }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)

    fun setEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settings.update { it.copy(notifications = it.notifications.copy(liveWatch = enabled)) }
            // Le service s'arrête seul ; pour le relancer, il faut un rafraîchissement.
            sync.run("veille en direct ${if (enabled) "activée" else "coupée"}")
        }
    }
}

/** Le réglage de la veille en direct, à poser dans les réglages de notifications. */
@Composable
fun LiveWatchCard(modifier: Modifier = Modifier) {
    val viewModel: LiveWatchViewModel = hiltViewModel()
    val enabled by viewModel.enabled.collectAsStateWithLifecycle()
    LiveWatchCard(enabled, viewModel::setEnabled, modifier)
}

@Composable
internal fun LiveWatchCard(enabled: Boolean?, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    SaimeCard(modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.toggleable(
                value = enabled == true,
                enabled = enabled != null,
                role = Role.Switch,
                onValueChange = onChange,
            ),
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text(
                    text = stringResource(R.string.watch_setting_title),
                    color = SaimeTheme.colors.text,
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = stringResource(R.string.watch_setting_summary),
                    color = SaimeTheme.colors.textMuted,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Switch(checked = enabled == true, onCheckedChange = null, enabled = enabled != null)
        }
    }
}
