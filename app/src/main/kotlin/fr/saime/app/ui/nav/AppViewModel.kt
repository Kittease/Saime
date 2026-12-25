package fr.saime.app.ui.nav

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import fr.saime.domain.repo.SettingsRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

@HiltViewModel
class AppViewModel @Inject constructor(settings: SettingsRepository) : ViewModel() {

    /** `null` tant que les réglages ne sont pas lus. */
    val onboardingDone: StateFlow<Boolean?> = settings.settings
        .map { it.onboardingDone }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _pendingLink = MutableStateFlow<Route?>(null)

    /** Lien reçu et pas encore suivi. */
    val pendingLink: StateFlow<Route?> = _pendingLink.asStateFlow()

    fun requestLink(route: Route) {
        _pendingLink.value = route
    }

    fun linkHandled() {
        _pendingLink.value = null
    }
}
