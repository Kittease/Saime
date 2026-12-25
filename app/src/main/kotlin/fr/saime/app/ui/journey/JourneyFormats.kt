package fr.saime.app.ui.journey

import android.content.res.Resources
import androidx.annotation.StringRes
import fr.saime.app.R
import fr.saime.app.ui.goal.common.goalValue
import fr.saime.app.ui.goal.common.missingValue
import fr.saime.domain.engine.day.measured
import fr.saime.domain.engine.journey.CalendarStatus
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalProgress
import fr.saime.domain.model.PlantStage
import fr.saime.domain.model.ProgressDetail
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val monthFormat = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.FRENCH)
private val weekdayFormat = DateTimeFormatter.ofPattern("EEEE", Locale.FRENCH)
private val dayMonthFormat = DateTimeFormatter.ofPattern("d MMMM", Locale.FRENCH)
private val firstDayMonthFormat = DateTimeFormatter.ofPattern("d'er' MMMM", Locale.FRENCH)

/** « Décembre 2026 ». */
internal fun YearMonth.title(): String = format(monthFormat).replaceFirstChar { it.titlecase(Locale.FRENCH) }

/** « 24 décembre », « 1er décembre ». */
internal fun LocalDate.dayAndMonth(): String = format(if (dayOfMonth == 1) firstDayMonthFormat else dayMonthFormat)

/** « Jeudi 24 décembre ». */
internal fun LocalDate.title(): String =
    "${format(weekdayFormat).replaceFirstChar { it.titlecase(Locale.FRENCH) }} ${dayAndMonth()}"

@get:StringRes
internal val PlantStage.label: Int
    get() = when (this) {
        PlantStage.SEED -> R.string.journey_stage_seed
        PlantStage.SPROUT -> R.string.journey_stage_sprout
        PlantStage.SHOOT -> R.string.journey_stage_shoot
        PlantStage.SEEDLING -> R.string.journey_stage_seedling
        PlantStage.SHRUB -> R.string.journey_stage_shrub
        PlantStage.YOUNG_TREE -> R.string.journey_stage_young_tree
        PlantStage.BLOOMING_TREE -> R.string.journey_stage_blooming_tree
    }

@get:StringRes
internal val CalendarStatus.label: Int
    get() = when (this) {
        CalendarStatus.PERFECT -> R.string.journey_day_perfect
        CalendarStatus.VALIDATED -> R.string.journey_day_validated
        CalendarStatus.FROZEN -> R.string.journey_day_frozen
        CalendarStatus.REPAIRED -> R.string.journey_day_repaired
        CalendarStatus.PAUSED -> R.string.journey_day_paused
        CalendarStatus.MISSED -> R.string.journey_day_missed
        CalendarStatus.IN_PROGRESS -> R.string.journey_day_in_progress
        CalendarStatus.AWAITING_NIGHT -> R.string.goal_status_awaiting_night
        CalendarStatus.UPCOMING -> R.string.journey_day_upcoming
        CalendarStatus.UNTRACKED -> R.string.journey_day_untracked
    }

/** La valeur du jour et sa cible : « 8 937 pas · cible 10 000 pas ». */
internal fun Resources.valueText(progress: GoalProgress, appLabels: Map<String, String>): String {
    val goal = progress.goal
    if (!progress.measured) return missingValue(progress)
    val value = goalValue(goal, progress.value)
    // Un jour de repos n'a pas de cible.
    if (goal == GoalId.SPORT && progress.target <= 0) {
        return if (progress.value > 0) value else getString(R.string.goal_rest)
    }
    val text = getString(R.string.goal_day_value, value, goalValue(goal, progress.target))
    val app = appLabels[progress.detail[ProgressDetail.WORST_PACKAGE]] ?: return text
    return getString(R.string.journey_value_app, app, text)
}
