package fr.saime.app.ui.today

import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import fr.saime.app.data.usage.UsageAccess
import fr.saime.app.data.usage.UsageSource
import fr.saime.app.sync.DaySync
import fr.saime.app.sync.TodayStateHolder
import fr.saime.app.sync.goalsWithoutAccess
import fr.saime.app.ui.mascot.MascotVoice
import fr.saime.app.ui.settings.goals.GoalsEditor
import fr.saime.domain.engine.day.QuickAction
import fr.saime.domain.engine.day.TodayBoard
import fr.saime.domain.engine.day.oldestEditableDate
import fr.saime.domain.engine.mascot.MascotLine
import fr.saime.domain.engine.recap.WeeklyPlan
import fr.saime.domain.engine.recap.WeeklyPlanEngine
import fr.saime.domain.engine.settings.GoalsEdit
import fr.saime.domain.model.Chest
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.Settings
import fr.saime.domain.model.Suggestion
import fr.saime.domain.repo.SettingsRepository
import fr.saime.domain.repo.SuggestionRepository
import fr.saime.domain.source.SourceResult
import fr.saime.domain.usecase.ReadingActions
import fr.saime.domain.usecase.RefreshResult
import fr.saime.domain.usecase.RewardActions
import fr.saime.domain.usecase.SportActions
import fr.saime.domain.usecase.WaterActions
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TodayUiState(
    val day: RefreshResult,
    /** Ce que dit la mascotte : change à chaque retour sur l'écran, pas pendant qu'on le regarde. */
    val line: MascotLine,
    val board: TodayBoard,
    /** Pour les libellés seulement : nom des applications suivies, livre en cours, taille du verre. */
    val settings: Settings,
    val suggestions: List<Suggestion>,
    /** Coffres ouverts depuis cet écran, dont le contenu est encore affiché. */
    val openedChests: List<Chest>,
    /** L'accès aux statistiques d'usage manque : le temps d'écran n'est plus mesuré. */
    val usageAccessLost: Boolean = false,
    /** Objectifs qui attendent une mesure que Santé Connect ne laisse pas lire. */
    val healthAccessLost: Set<GoalId> = emptySet(),
    /** Plan choisi dans le dernier bilan, à rappeler aujourd'hui ; `null` les autres jours que le lundi. */
    val plan: WeeklyPlan? = null,
)

/** Assemble ce que l'écran affiche et transmet les gestes aux cas d'usage ; ne calcule rien. */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class TodayViewModel @Inject constructor(
    todayState: TodayStateHolder,
    settings: SettingsRepository,
    suggestions: SuggestionRepository,
    private val water: WaterActions,
    private val reading: ReadingActions,
    private val sport: SportActions,
    private val rewards: RewardActions,
    private val daySync: DaySync,
    private val usageAccess: UsageAccess,
    private val goalsEditor: GoalsEditor,
    private val mascotVoice: MascotVoice,
) : ViewModel() {

    private val day = todayState.state.filterNotNull()

    private val pendingSuggestions = day
        .map { it.today.oldestEditableDate }
        .distinctUntilChanged()
        .flatMapLatest(suggestions::observePending)

    private val justOpened = MutableStateFlow(emptySet<LocalDate>())

    /** `null` tant que ce processus n'a pas rafraîchi la journée et montré l'écran. */
    val uiState: StateFlow<TodayUiState?> =
        combine(
            day,
            mascotVoice.line.filterNotNull(),
            settings.settings,
            pendingSuggestions,
            justOpened,
        ) { day, line, settings, pending, justOpened ->
            TodayUiState(
                day = day,
                line = line,
                board = TodayBoard.of(day.today, day.player.chests),
                settings = settings,
                suggestions = pending,
                openedChests = day.player.chests.filter { it.reward != null && it.earnedOn in justOpened },
                usageAccessLost = day.sources[UsageSource.ID] == SourceResult.Unavailable,
                healthAccessLost = day.goalsWithoutAccess - GoalId.SCREEN_TIME,
                plan = WeeklyPlanEngine.reminder(day.player.weeklyPlans, day.today),
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), null)

    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    /** Le passage en cours sur l'écran, numéroté ; `null` quand il est caché. Un geste de rafraîchissement en ouvre un. */
    private val visit = MutableStateFlow<Int?>(null)
    private var visits = 0

    init {
        viewModelScope.launch {
            var answered: Int? = null
            combine(day, visit, _refreshing, ::Triple).collect { (day, visit, refreshing) ->
                // Cachée, elle ne dit rien : une réplique que personne ne lit serait perdue pour ce tour. Pendant un
                // geste de rafraîchissement, elle attend la fin pour ne changer qu'une fois.
                if (visit == null || refreshing) return@collect
                if (visit != answered) mascotVoice.speak(day.mascot) else mascotVoice.follow(day.mascot)
                answered = visit
            }
        }
    }

    fun onShown() {
        visit.value = ++visits
    }

    fun onHidden() {
        visit.value = null
    }

    fun refresh() {
        if (!_refreshing.compareAndSet(expect = false, update = true)) return
        viewModelScope.launch {
            try {
                // Trop bref, l'indicateur ne verrait pas passer le changement et resterait affiché.
                val shown = launch { delay(MIN_REFRESH_MILLIS) }
                daySync.run("geste")
                shown.join()
            } finally {
                if (visit.value != null) onShown()
                _refreshing.value = false
            }
        }
    }

    fun onQuickAction(action: QuickAction) {
        viewModelScope.launch {
            when (action) {
                QuickAction.ADD_GLASS -> water.addGlass()
                QuickAction.ADD_CHAPTER -> reading.addChapter()
                QuickAction.COMPLETE_SESSION -> sport.completeDueSession()
            }
        }
    }

    fun endPause() = goalsEditor.edit(GoalsEdit.Resume)

    fun usageAccessSettings(): Intent = usageAccess.settingsIntent()

    fun openChest(earnedOn: LocalDate) {
        justOpened.update { it + earnedOn }
        viewModelScope.launch { rewards.openChest(earnedOn) }
    }

    fun closeChest(earnedOn: LocalDate) = justOpened.update { it - earnedOn }

    fun acceptSuggestion(id: String) {
        viewModelScope.launch { sport.acceptSuggestion(id) }
    }

    fun dismissSuggestion(id: String) {
        viewModelScope.launch { sport.dismissSuggestion(id) }
    }

    private companion object {
        const val STOP_AFTER_MILLIS = 5_000L
        const val MIN_REFRESH_MILLIS = 500L
    }
}
