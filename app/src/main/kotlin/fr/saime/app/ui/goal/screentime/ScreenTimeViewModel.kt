package fr.saime.app.ui.goal.screentime

import android.content.Intent
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import fr.saime.app.data.usage.UsageAccess
import fr.saime.app.data.usage.UsageSource
import fr.saime.app.sync.TodayStateHolder
import fr.saime.domain.engine.screentime.AppScreenTime
import fr.saime.domain.engine.screentime.LostScreenTime
import fr.saime.domain.model.DaySummary
import fr.saime.domain.repo.EntryRepository
import fr.saime.domain.repo.SettingsRepository
import fr.saime.domain.source.SourceResult
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class ScreenTimeState(
    /** Les applications suivies, la plus proche de sa limite d'abord. */
    val apps: List<AppScreenTime>,
    val today: DaySummary,
    /** L'accès aux statistiques d'usage manque : le temps d'écran n'est plus mesuré. */
    val accessLost: Boolean,
) {
    val lost: LostScreenTime? get() = LostScreenTime.of(today)
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ScreenTimeViewModel @Inject constructor(
    todayState: TodayStateHolder,
    entries: EntryRepository,
    settings: SettingsRepository,
    private val usageAccess: UsageAccess,
    private val icons: AppIcons,
) : ViewModel() {

    private val day = todayState.state.filterNotNull()

    private val todayEntries = day.map { it.today.date }.distinctUntilChanged().flatMapLatest(entries::observeDay)

    /** `null` tant que ce processus n'a pas rafraîchi la journée. */
    val state: StateFlow<ScreenTimeState?> = combine(day, todayEntries, settings.settings) { day, entries, settings ->
        ScreenTimeState(
            apps = AppScreenTime.of(settings.trackedApps, entries),
            today = day.today,
            accessLost = day.sources[UsageSource.ID] == SourceResult.Unavailable,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), null)

    fun accessSettings(): Intent = usageAccess.settingsIntent()

    suspend fun icon(packageName: String): ImageBitmap? = icons.load(packageName)

    private companion object {
        const val STOP_AFTER_MILLIS = 5_000L
    }
}
