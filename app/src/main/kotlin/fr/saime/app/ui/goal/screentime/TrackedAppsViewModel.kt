package fr.saime.app.ui.goal.screentime

import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import fr.saime.app.data.usage.InstalledApp
import fr.saime.app.data.usage.InstalledApps
import fr.saime.domain.engine.screentime.AppLimit
import fr.saime.domain.model.TrackedApp
import fr.saime.domain.repo.SettingsRepository
import fr.saime.domain.usecase.TrackedAppActions
import java.text.Normalizer
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Les applications du téléphone, suivies ou non. */
data class AppChoices(
    val tracked: List<TrackedApp>,
    /** Celles qu'on peut encore suivre ; `null` pendant leur lecture. */
    val others: List<InstalledApp>?,
) {
    private val sharedLabels: Set<String> by lazy {
        (tracked.map { it.label } + others.orEmpty().map { it.label })
            .groupingBy { it }.eachCount().filterValues { it > 1 }.keys
    }

    /** Plusieurs applications portent ce nom (une version modifiée, deux agendas) : il ne suffit pas à les distinguer. */
    fun isShared(label: String): Boolean = label in sharedLabels

    /** Celles dont le nom contient [query], sans tenir compte des accents ni des majuscules. */
    fun matching(query: String): AppChoices {
        val wanted = query.trim().simplified()
        if (wanted.isEmpty()) return this
        return AppChoices(
            tracked.filter { wanted in it.label.simplified() },
            others?.filter { wanted in it.label.simplified() },
        )
    }

    fun isTracked(packageName: String): Boolean = tracked.any { it.packageName == packageName }

    /** L'application avec sa limite, ou celle qu'on lui propose si elle n'est pas encore suivie. */
    fun find(packageName: String): TrackedApp? =
        tracked.find { it.packageName == packageName }
            ?: others?.find { it.packageName == packageName }
                ?.let { TrackedApp(it.packageName, it.label, AppLimit.DEFAULT) }
}

private val ACCENTS = Regex("\\p{Mn}+")

private fun String.simplified(): String =
    Normalizer.normalize(this, Normalizer.Form.NFD).replace(ACCENTS, "").lowercase()

@HiltViewModel
class TrackedAppsViewModel @Inject constructor(
    settings: SettingsRepository,
    installedApps: InstalledApps,
    private val actions: TrackedAppActions,
    private val icons: AppIcons,
) : ViewModel() {

    private val installed = flow {
        emit(null)
        emit(installedApps.launchable())
    }

    /** `null` pendant la lecture des réglages. */
    val choices: StateFlow<AppChoices?> = combine(settings.settings, installed) { settings, installed ->
        val tracked = settings.trackedApps.map { it.packageName }.toSet()
        AppChoices(settings.trackedApps, installed?.filterNot { it.packageName in tracked })
    }.stateIn(viewModelScope, SharingStarted.Lazily, null)

    fun track(app: TrackedApp) {
        viewModelScope.launch { actions.track(app) }
    }

    fun untrack(packageName: String) {
        viewModelScope.launch { actions.untrack(packageName) }
    }

    suspend fun icon(packageName: String): ImageBitmap? = icons.load(packageName)
}
