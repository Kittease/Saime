package fr.saime.app.ui.journey

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import fr.saime.app.sync.TodayStateHolder
import fr.saime.domain.engine.badge.BadgeResult
import fr.saime.domain.engine.day.shownStreak
import fr.saime.domain.engine.journey.CalendarMonth
import fr.saime.domain.engine.journey.CommitmentProgress
import fr.saime.domain.engine.journey.JourneyEngine
import fr.saime.domain.engine.recap.WeeklyRecap
import fr.saime.domain.engine.streak.GoalStreak
import fr.saime.domain.engine.streak.StreakResult
import fr.saime.domain.engine.xp.LevelProgress
import fr.saime.domain.model.DaySummary
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.MascotMood
import fr.saime.domain.model.Settings
import fr.saime.domain.repo.DayRepository
import fr.saime.domain.repo.SettingsRepository
import fr.saime.domain.usecase.RefreshResult
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn

/** Tout ce que l'écran Parcours affiche. */
data class JourneyState(
    val level: LevelProgress,
    val mood: MascotMood,
    val streak: StreakResult,
    /** `null` si le stock de gels est plein. */
    val daysToNextFreeze: Int?,
    val commitment: CommitmentProgress?,
    val calendar: CalendarMonth,
    /** Objectifs actifs, dans l'ordre de [GoalId]. */
    val goalStreaks: List<Pair<GoalId, GoalStreak>>,
    val badges: BadgeResult,
    /** Semaines terminées, la plus récente d'abord. */
    val recaps: List<WeeklyRecap>,
    /** Nom des applications suivies, par paquet. */
    val appLabels: Map<String, String>,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class JourneyViewModel @Inject constructor(
    today: TodayStateHolder,
    settings: SettingsRepository,
    private val days: DayRepository,
) : ViewModel() {

    /** Mois choisi ; `null` pour suivre le mois en cours. */
    private val month = MutableStateFlow<YearMonth?>(null)

    /** `null` tant que la journée n'a pas été rafraîchie une première fois. */
    val state: StateFlow<JourneyState?> =
        combine(today.state.filterNotNull(), settings.settings, ::Pair)
            // RefreshDay enregistre les journées avant de publier son résultat : l'historique lu ici est à jour.
            .mapLatest { (refresh, settings) ->
                val history = days.getRange(LocalDate.EPOCH..refresh.today.date)
                History(refresh, settings, history, JourneyEngine.pastRecaps(history, refresh.today.date))
            }
            .combine(month) { history, month -> history.toState(month) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_DELAY_MILLIS), null)

    fun showPreviousMonth() = moveBy(-1)

    fun showNextMonth() = moveBy(1)

    private fun moveBy(months: Long) {
        val calendar = state.value?.calendar ?: return
        if (if (months < 0) calendar.hasPrevious else calendar.hasNext) {
            month.value = calendar.month.plusMonths(months)
        }
    }

    private class History(
        val refresh: RefreshResult,
        val settings: Settings,
        val days: List<DaySummary>,
        val recaps: List<WeeklyRecap>,
    )

    private fun History.toState(month: YearMonth?): JourneyState {
        val today = refresh.today
        val streak = refresh.streak
        return JourneyState(
            level = refresh.level,
            mood = refresh.mascot.mood,
            streak = streak,
            daysToNextFreeze = JourneyEngine.daysToNextFreeze(streak),
            commitment = JourneyEngine.commitment(settings.streakCommitmentDays, streak),
            calendar = JourneyEngine.month(month ?: YearMonth.from(today.date), days, today.date),
            goalStreaks = today.goals.map { it.goal to today.shownStreak(it.goal, streak.goals.getValue(it.goal)) },
            badges = refresh.badges,
            recaps = recaps,
            appLabels = settings.trackedApps.associate { it.packageName to it.label },
        )
    }

    private companion object {
        const val STOP_DELAY_MILLIS = 5_000L
    }
}
