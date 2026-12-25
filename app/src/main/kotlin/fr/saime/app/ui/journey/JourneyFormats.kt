package fr.saime.app.ui.journey

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import fr.saime.app.R
import fr.saime.domain.engine.day.measured
import fr.saime.domain.engine.journey.CalendarStatus
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalProgress
import fr.saime.domain.model.PlantStage
import fr.saime.domain.model.ProgressDetail
import fr.saime.domain.time.minutesToBedtime
import java.text.NumberFormat
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private const val MINUTES_PER_HOUR = 60
private const val ML_PER_LITRE = 1_000.0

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
        CalendarStatus.UPCOMING -> R.string.journey_day_upcoming
        CalendarStatus.UNTRACKED -> R.string.journey_day_untracked
    }

/** La valeur du jour et sa cible, en toutes lettres. */
@Composable
internal fun GoalProgress.valueText(appLabels: Map<String, String>): String {
    if (!measured) return stringResource(R.string.journey_value_none)
    val value = value.roundToInt()
    val target = target.roundToInt()
    return when (goal) {
        GoalId.STEPS -> stringResource(R.string.journey_value_steps, value, target)
        GoalId.SCREEN_TIME -> {
            val app = appLabels[detail[ProgressDetail.WORST_PACKAGE]]
            if (app == null) {
                stringResource(R.string.journey_value_screen_time, value, target)
            } else {
                stringResource(R.string.journey_value_screen_time_app, app, value, target)
            }
        }
        GoalId.READING -> pluralStringResource(R.plurals.journey_value_reading, value, value, target)
        GoalId.SPORT -> when {
            value > 0 -> pluralStringResource(R.plurals.journey_value_sport, value, value)
            target == 0 -> stringResource(R.string.journey_value_sport_rest)
            else -> stringResource(R.string.journey_value_sport_none)
        }
        GoalId.SLEEP_DURATION -> stringResource(R.string.journey_value_sleep, duration(value), duration(target))
        GoalId.BEDTIME -> stringResource(
            R.string.journey_value_bedtime,
            timeText(minutesToBedtime(value)),
            timeText(minutesToBedtime(target)),
        )
        GoalId.WATER -> stringResource(R.string.journey_value_water, litres(this.value), litres(this.target))
    }
}

@Composable
private fun duration(minutes: Int): String =
    stringResource(R.string.journey_hours_minutes, minutes / MINUTES_PER_HOUR, minutes % MINUTES_PER_HOUR)

@Composable
private fun timeText(time: LocalTime): String =
    stringResource(R.string.journey_hours_minutes, time.hour, time.minute)

private fun litres(millilitres: Double): String =
    NumberFormat.getNumberInstance(Locale.FRENCH).apply { maximumFractionDigits = 2 }.format(millilitres / ML_PER_LITRE)
