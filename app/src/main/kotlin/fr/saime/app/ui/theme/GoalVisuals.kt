package fr.saime.app.ui.theme

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import fr.saime.app.R
import fr.saime.domain.model.GoalId

/**
 * Apparence d'un objectif. La couleur, la même dans les deux thèmes, sert aux anneaux, icônes et fonds
 * teintés, jamais au texte : elle n'est pas assez contrastée.
 */
@Immutable
data class GoalVisuals(
    val color: Color,
    @param:DrawableRes val icon: Int,
    @param:StringRes val label: Int,
)

private val visualsByGoal = GoalId.entries.associateWith { goal ->
    when (goal) {
        GoalId.STEPS -> GoalVisuals(Color(0xFF4CAF6A), R.drawable.ic_goal_steps, R.string.goal_steps)
        GoalId.SCREEN_TIME -> GoalVisuals(Color(0xFFFF6B5E), R.drawable.ic_goal_screen_time, R.string.goal_screen_time)
        GoalId.READING -> GoalVisuals(Color(0xFFF2A541), R.drawable.ic_goal_reading, R.string.goal_reading)
        GoalId.SPORT -> GoalVisuals(Color(0xFFFF8A3D), R.drawable.ic_goal_sport, R.string.goal_sport)
        GoalId.SLEEP_DURATION -> GoalVisuals(Color(0xFF7B6CF6), R.drawable.ic_goal_sleep, R.string.goal_sleep_duration)
        GoalId.BEDTIME -> GoalVisuals(Color(0xFF5567D8), R.drawable.ic_goal_bedtime, R.string.goal_bedtime)
        GoalId.WATER -> GoalVisuals(Color(0xFF4DB6F5), R.drawable.ic_goal_water, R.string.goal_water)
    }
}

val GoalId.visuals: GoalVisuals get() = visualsByGoal.getValue(this)
