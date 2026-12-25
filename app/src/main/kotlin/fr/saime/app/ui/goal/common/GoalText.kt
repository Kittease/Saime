package fr.saime.app.ui.goal.common

import android.content.res.Resources
import androidx.annotation.StringRes
import fr.saime.app.R
import fr.saime.domain.engine.day.volumeText
import fr.saime.domain.engine.history.GoalDay
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalProgress
import fr.saime.domain.model.GoalStatus
import fr.saime.domain.time.minutesToBedtime
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private const val MINUTES_PER_HOUR = 60

private val Resources.locale: Locale get() = configuration.locales[0]

/** Une valeur ou une cible avec son unité : « 6 200 pas », « 7 h 50 », « 1,25 L ». */
fun Resources.goalValue(goal: GoalId, value: Double): String {
    val rounded = value.roundToInt()
    return when (goal) {
        GoalId.STEPS -> getQuantityString(R.plurals.goal_value_steps, rounded, rounded)
        // Minutes entamées non comptées, comme dans le Bien-être numérique du téléphone.
        GoalId.SCREEN_TIME -> duration(value.toInt())
        GoalId.SLEEP_DURATION -> duration(rounded)
        GoalId.READING -> getQuantityString(R.plurals.goal_value_chapters, rounded, rounded)
        GoalId.SPORT -> getQuantityString(R.plurals.goal_value_sessions, rounded, rounded)
        GoalId.BEDTIME -> minutesToBedtime(rounded).let { getString(R.string.goal_value_time, it.hour, it.minute) }
        GoalId.WATER -> volume(value)
    }
}

/** « 45 min », « 1 h 05 ». */
fun Resources.duration(minutes: Int): String =
    if (minutes < MINUTES_PER_HOUR) {
        getString(R.string.goal_value_minutes, minutes)
    } else {
        getString(R.string.goal_value_time, minutes / MINUTES_PER_HOUR, minutes % MINUTES_PER_HOUR)
    }

/** « 75 cL », « 1,25 L », insécable : le nombre et son unité ne se séparent pas en fin de ligne. */
@Suppress("UnusedReceiverParameter")
fun Resources.volume(ml: Double): String = volumeText(ml).replace(' ', '\u00A0')

/** Valeur au centre de l'anneau. L'unité est dans [ringTarget] quand elle prendrait trop de place. */
internal fun Resources.ringValue(goal: GoalId, day: GoalDay): String {
    val value = day.value ?: return getString(R.string.goal_no_value)
    return when (goal) {
        GoalId.SPORT if day.isRest -> getString(R.string.goal_rest)
        GoalId.STEPS, GoalId.READING, GoalId.SPORT -> NumberFormat.getIntegerInstance(locale).format(value.roundToInt())
        else -> goalValue(goal, value)
    }
}

/** Cible sous la valeur de l'anneau : « sur 2 L », « limite 15 min ». */
internal fun Resources.ringTarget(goal: GoalId, day: GoalDay): String? {
    val progress = day.progress ?: return null
    if (day.isRest) return getString(R.string.goal_rest_target)
    val target = goalValue(goal, progress.target)
    return when (goal) {
        GoalId.SCREEN_TIME -> getString(R.string.goal_target_limit, target)
        GoalId.BEDTIME -> getString(R.string.goal_target_before, target)
        else -> getString(R.string.goal_target_of, target)
    }
}

/** Le détail d'un jour de la courbe : « 8 937 pas · cible 10 000 pas ». Un coucher à venir ne montre que l'heure visée. */
internal fun Resources.dayDetail(goal: GoalId, day: GoalDay): String {
    val progress = day.progress ?: return getString(R.string.goal_day_untracked)
    val value = day.value ?: return missingValue(progress)
    if (day.isRest) return if (value > 0) goalValue(goal, value) else getString(R.string.goal_rest)
    return getString(R.string.goal_day_value, goalValue(goal, value), goalValue(goal, progress.target))
}

/** Ce qui remplace une valeur absente : l'heure visée si le coucher peut encore arriver. */
internal fun Resources.missingValue(progress: GoalProgress): String = if (progress.openBedtime) {
    getString(R.string.goal_bedtime_aim, goalValue(progress.goal, progress.target))
} else {
    getString(R.string.goal_day_not_received)
}

/**
 * L'état d'un objectif sans résultat. Le coucher d'aujourd'hui n'est pas « en cours » : il est à venir. Celui d'hier attend sa
 * nuit (conception §3.3).
 */
@get:StringRes
internal val GoalProgress.openLabel: Int
    get() = when {
        status == GoalStatus.UNKNOWN && goal == GoalId.BEDTIME -> R.string.goal_status_awaiting_night
        status == GoalStatus.UNKNOWN -> R.string.goal_status_unknown
        goal == GoalId.BEDTIME -> R.string.goal_status_upcoming
        else -> R.string.goal_status_pending
    }

private val GoalProgress.openBedtime: Boolean
    get() = goal == GoalId.BEDTIME && (status == GoalStatus.PENDING || status == GoalStatus.UNKNOWN)

/** Sport : un jour de repos n'a pas de cible. */
private val GoalDay.isRest: Boolean get() = progress?.let { it.goal == GoalId.SPORT && it.target <= 0 } == true

/** « Mardi 22 décembre », ou « Mardi 22 décembre au soir » pour un coucher. */
internal fun Resources.dayTitle(goal: GoalId, date: LocalDate): String =
    dayTitle(date).let { if (goal == GoalId.BEDTIME) getString(R.string.goal_chart_evening, it) else it }

/** « Mardi 22 décembre ». */
internal fun Resources.dayTitle(date: LocalDate): String = date
    .format(DateTimeFormatter.ofPattern("EEEE d MMMM", locale))
    .replaceFirstChar { it.titlecase(locale) }

/** Repère sous la courbe : « mar. » sur une semaine, « 22/12 » sur un mois. */
internal fun Resources.axisLabel(date: LocalDate, range: ChartRange): String =
    date.format(DateTimeFormatter.ofPattern(if (range == ChartRange.WEEK) "EEE" else "dd/MM", locale))
