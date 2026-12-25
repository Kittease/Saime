package fr.saime.domain.usecase

import fr.saime.domain.engine.recap.WeekPhase
import fr.saime.domain.engine.recap.WeeklyPlanEngine
import fr.saime.domain.engine.recap.WeeklyPlans
import fr.saime.domain.engine.recap.WeeklyRecapEngine
import fr.saime.domain.model.ChosenPlan
import fr.saime.domain.repo.PlayerRepository
import fr.saime.domain.time.Clock
import java.time.LocalDate

class RecapActions(
    private val clock: Clock,
    private val player: PlayerRepository,
    private val gesture: UserGesture,
) {
    /**
     * Retient le plan [planId] dans le bilan de la semaine qui contient [date], à la place de celui qui y était. Refusé
     * si la semaine n'a pas commencé, ou si celle où suivre le plan est passée.
     */
    suspend fun choosePlan(date: LocalDate, planId: String): ActionResult {
        requireNotNull(WeeklyPlans.byId(planId)) { "plan inconnu : $planId" }
        val today = clock.today()
        val week = WeeklyRecapEngine.mondayOf(date)
        if (WeeklyRecapEngine.phase(week, today) == WeekPhase.UPCOMING) {
            return ActionResult.Refused(Refusal.DAY_IN_FUTURE)
        }
        if (!WeeklyPlanEngine.isOpen(week, today)) return ActionResult.Refused(Refusal.DAY_LOCKED)
        return gesture.perform {
            val choice = ChosenPlan(week, planId)
            var changed = false
            player.update { state ->
                changed = choice !in state.weeklyPlans
                if (!changed) return@update state
                val others = state.weeklyPlans.filter { it.recapWeek != week }
                state.copy(weeklyPlans = (others + choice).sortedBy { it.recapWeek })
            }
            changed
        }
    }
}
