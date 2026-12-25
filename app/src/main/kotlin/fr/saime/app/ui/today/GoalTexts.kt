package fr.saime.app.ui.today

import android.content.res.Resources
import fr.saime.app.R
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalProgress
import fr.saime.domain.model.GoalStatus
import fr.saime.domain.model.ProgressDetail
import fr.saime.domain.model.Settings
import fr.saime.domain.model.SportStepType
import fr.saime.domain.time.minutesToBedtime
import java.text.NumberFormat
import java.time.LocalTime
import kotlin.math.roundToInt

private const val ML_PER_LITER = 1_000
private const val ML_PER_CENTILITER = 10.0
private const val MINUTES_PER_HOUR = 60

/** Valeur et cible d'un objectif, en toutes lettres. Une donnée pas encore reçue ne montre que sa cible. */
internal fun Resources.goalAmount(progress: GoalProgress, settings: Settings): String {
    val unknown = progress.status == GoalStatus.UNKNOWN
    val value = progress.value.roundToInt()
    val target = progress.target.roundToInt()
    fun amount(value: String, target: String) =
        if (unknown) getString(R.string.today_target, target) else getString(R.string.today_amount, value, target)
    return when (progress.goal) {
        GoalId.STEPS ->
            if (unknown) {
                getString(R.string.today_target, getQuantityString(R.plurals.today_steps_target, target, target))
            } else {
                getString(R.string.today_amount, steps(value), steps(target))
            }
        GoalId.READING ->
            amount(value.toString(), getQuantityString(R.plurals.today_chapters, target, target))
        GoalId.WATER -> amount(if (value == 0) "0" else volume(value), volume(target))
        GoalId.SLEEP_DURATION -> amount(duration(value), duration(target))
        GoalId.BEDTIME -> {
            val aim = time(minutesToBedtime(target))
            if (unknown) {
                getString(R.string.today_bedtime_target, aim)
            } else {
                getString(R.string.today_bedtime, time(minutesToBedtime(value)), aim)
            }
        }
        GoalId.SCREEN_TIME -> {
            val worst = progress.detail[ProgressDetail.WORST_PACKAGE]
            val label = settings.trackedApps.find { it.packageName == worst }?.label ?: worst.orEmpty()
            if (unknown) {
                getString(R.string.today_screen_time_limit, label, target)
            } else {
                getString(R.string.today_screen_time, label, value, target)
            }
        }
        GoalId.SPORT -> getString(sportText(progress, sessions = value))
    }
}

private fun sportText(progress: GoalProgress, sessions: Int): Int {
    val dueStep = progress.detail[ProgressDetail.DUE_STEP]
    return when {
        dueStep == SportStepType.REST.name && sessions > 0 -> R.string.today_sport_rest_bonus
        dueStep == SportStepType.REST.name -> R.string.today_sport_rest
        sessions > 0 -> R.string.today_sport_done
        dueStep == SportStepType.STRENGTH.name -> R.string.today_sport_strength
        else -> R.string.today_sport_cardio
    }
}

private fun Resources.steps(count: Int): String = getString(R.string.today_steps, count)

/** « 25 cL » sous le litre, « 1,25 L » à partir de là. */
internal fun Resources.volume(milliliters: Int): String =
    if (milliliters < ML_PER_LITER) {
        getString(R.string.today_centiliters, decimal(milliliters / ML_PER_CENTILITER))
    } else {
        getString(R.string.today_liters, decimal(milliliters.toDouble() / ML_PER_LITER))
    }

private fun Resources.decimal(value: Double): String =
    NumberFormat.getInstance(configuration.locales[0]).apply { maximumFractionDigits = 2 }.format(value)

/** « 45 min », « 7 h », « 7 h 05 ». */
internal fun Resources.duration(minutes: Int): String {
    val hours = minutes / MINUTES_PER_HOUR
    val rest = minutes % MINUTES_PER_HOUR
    return when {
        hours == 0 -> getString(R.string.today_minutes, rest)
        rest == 0 -> getString(R.string.today_hours, hours)
        else -> getString(R.string.today_hours_minutes, hours, rest)
    }
}

/** « 0 h 30 », « 23 h ». */
private fun Resources.time(time: LocalTime): String =
    if (time.minute == 0) {
        getString(R.string.today_hours, time.hour)
    } else {
        getString(R.string.today_hours_minutes, time.hour, time.minute)
    }
