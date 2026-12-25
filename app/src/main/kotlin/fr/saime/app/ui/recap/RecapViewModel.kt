package fr.saime.app.ui.recap

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import fr.saime.app.sync.TodayStateHolder
import fr.saime.domain.engine.recap.PlanChoice
import fr.saime.domain.engine.recap.WeekPhase
import fr.saime.domain.engine.recap.WeeklyPlan
import fr.saime.domain.engine.recap.WeeklyPlanEngine
import fr.saime.domain.engine.recap.WeeklyRecap
import fr.saime.domain.engine.recap.WeeklyRecapEngine
import fr.saime.domain.model.MascotMood
import fr.saime.domain.model.PlantStage
import fr.saime.domain.repo.DayRepository
import fr.saime.domain.usecase.RecapActions
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class RecapState(
    val recap: WeeklyRecap,
    val phase: WeekPhase,
    /** `null` s'il n'y a pas de plan à proposer ni à relire. */
    val plan: PlanChoice?,
    val stage: PlantStage,
    val mood: MascotMood,
)

/** Le bilan de la semaine qui contient [date] : un lien peut donner un autre jour que le lundi. */
@HiltViewModel(assistedFactory = RecapViewModel.Factory::class)
class RecapViewModel @AssistedInject constructor(
    @Assisted private val date: LocalDate,
    today: TodayStateHolder,
    private val days: DayRepository,
    private val actions: RecapActions,
) : ViewModel() {

    @AssistedFactory
    fun interface Factory {
        fun create(date: LocalDate): RecapViewModel
    }

    /** `null` tant que la journée n'a pas été rafraîchie une première fois. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<RecapState?> = today.state.filterNotNull()
        // RefreshDay enregistre les journées avant de publier son résultat : celles lues ici sont à jour.
        .mapLatest { refresh ->
            val recap = WeeklyRecapEngine.recap(date, days.getRange(WeeklyRecapEngine.daysNeeded(date)))
            RecapState(
                recap = recap,
                phase = WeeklyRecapEngine.phase(date, refresh.today.date),
                plan = WeeklyPlanEngine.choice(recap, refresh.player.weeklyPlans, refresh.today.date),
                stage = refresh.mascot.stage,
                mood = refresh.mascot.mood,
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_DELAY_MILLIS), null)

    fun choosePlan(plan: WeeklyPlan) {
        viewModelScope.launch { actions.choosePlan(date, plan.id) }
    }

    private companion object {
        const val STOP_DELAY_MILLIS = 5_000L
    }
}
