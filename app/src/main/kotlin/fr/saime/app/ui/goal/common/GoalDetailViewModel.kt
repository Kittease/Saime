package fr.saime.app.ui.goal.common

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import fr.saime.app.sync.TodayStateHolder
import fr.saime.app.sync.unfedGoals
import fr.saime.domain.engine.day.awaitsMeasure
import fr.saime.domain.engine.day.shownStreak
import fr.saime.domain.engine.history.GoalDay
import fr.saime.domain.engine.history.GoalHistory
import fr.saime.domain.engine.history.GoalHistoryEngine
import fr.saime.domain.engine.streak.GoalStreak
import fr.saime.domain.model.GoalId
import fr.saime.domain.repo.DayRepository
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

/** Étendue de la courbe. */
enum class ChartRange(val days: Int) { WEEK(7), MONTH(GoalHistoryEngine.HISTORY_DAYS) }

/** Ce que montre le détail d'un objectif. */
data class GoalDetailState(
    /** Les 30 derniers jours. */
    val history: GoalHistory,
    val streak: GoalStreak,
    val range: ChartRange,
    /** Journée affichée par l'anneau et modifiée par la saisie : aujourd'hui ou hier. */
    val day: GoalDay,
    /** Journée détaillée sous la courbe ; toujours dans [chart]. */
    val chartDay: GoalDay,
    /** L'objectif ne reçoit plus de mesure, faute d'autorisation. */
    val sourceLost: Boolean = false,
) {
    val goal: GoalId get() = history.goal

    /** Date à passer aux actions de saisie (`WaterActions.addGlass(state.date)`…). */
    val date: LocalDate get() = day.date
    val isToday: Boolean get() = date == history.today.date
    val chart: GoalHistory get() = history.lastDays(range.days)

    /**
     * La journée affichée attend une mesure qui n'arrivera pas : à dire au lieu de rassurer, comme sur Aujourd'hui. Hier n'en
     * attend plus, sauf son coucher.
     */
    val accessLost: Boolean
        get() = sourceLost && (isToday || goal == GoalId.BEDTIME) && day.progress?.awaitsMeasure == true
}

/** Historique et statistiques d'un objectif, quel qu'il soit. La saisie revient au modèle de vue de chaque objectif. */
@HiltViewModel(assistedFactory = GoalDetailViewModel.Factory::class)
class GoalDetailViewModel @AssistedInject constructor(
    @Assisted private val goal: GoalId,
    private val today: TodayStateHolder,
    private val days: DayRepository,
) : ViewModel() {

    @AssistedFactory
    fun interface Factory {
        fun create(goal: GoalId): GoalDetailViewModel
    }

    private data class Choices(
        val range: ChartRange = ChartRange.WEEK,
        val yesterday: Boolean = false,
        /** `null` : la courbe suit la journée de la saisie. */
        val chartDate: LocalDate? = null,
    )

    private val choices = MutableStateFlow(Choices())

    /** `null` tant que la journée n'a pas été rafraîchie dans ce processus. */
    val state: StateFlow<GoalDetailState?> = combine(history(), choices) { (history, streak, sourceLost), choices ->
        val day = history.yesterday?.takeIf { choices.yesterday && history.yesterdayEditable } ?: history.today
        val chart = history.lastDays(choices.range.days)
        GoalDetailState(
            history = history,
            streak = streak,
            range = choices.range,
            day = day,
            chartDay = choices.chartDate?.let(chart::day) ?: day,
            sourceLost = sourceLost,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    /**
     * Les journées viennent du dépôt et non de l'état du jour, qui ne porte pas le détail des journées passées : une
     * saisie pour hier doit se voir tout de suite.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun history(): Flow<Triple<GoalHistory, GoalStreak, Boolean>> {
        val results = today.state.filterNotNull()
        return results.map { it.today.date }.distinctUntilChanged().flatMapLatest { date ->
            combine(
                days.observeRange(GoalHistoryEngine.window(date)),
                results.filter { it.today.date == date },
            ) { saved, result ->
                val firstDay = result.streak.days.first().date
                Triple(
                    GoalHistoryEngine.history(goal, saved, firstDay, date),
                    result.today.shownStreak(goal, result.streak.goals.getValue(goal)),
                    goal in result.unfedGoals,
                )
            }
        }
    }

    fun showRange(range: ChartRange) = choices.update { it.copy(range = range) }

    /** Choisit la journée à saisir ; la courbe la détaille aussi. */
    fun editYesterday(yesterday: Boolean) = choices.update { it.copy(yesterday = yesterday, chartDate = null) }

    fun showDay(date: LocalDate) = choices.update { it.copy(chartDate = date) }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
