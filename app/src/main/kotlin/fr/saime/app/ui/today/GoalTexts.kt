package fr.saime.app.ui.today

import android.content.res.Resources
import fr.saime.app.R
import fr.saime.app.ui.goal.common.goalValue
import fr.saime.app.ui.goal.common.volume
import fr.saime.domain.engine.day.QuickAction
import fr.saime.domain.engine.day.customGlassMl
import fr.saime.domain.engine.day.measured
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalProgress
import fr.saime.domain.model.GoalStatus
import fr.saime.domain.model.ProgressDetail
import fr.saime.domain.model.Settings
import fr.saime.domain.model.SportStepType
import kotlin.math.floor
import kotlin.math.roundToInt

/** Valeur et cible d'un objectif, en toutes lettres. Une donnée pas encore reçue ne montre que sa cible. */
internal fun Resources.goalAmount(progress: GoalProgress, settings: Settings): String {
    val value = progress.value.roundToInt()
    val target = progress.target.roundToInt()
    return when (progress.goal) {
        GoalId.SPORT -> getString(sportText(progress, sessions = value))
        GoalId.SCREEN_TIME -> {
            val worst = progress.detail[ProgressDetail.WORST_PACKAGE]
            val label = settings.trackedApps.find { it.packageName == worst }?.label ?: worst.orEmpty()
            if (progress.measured) {
                // Minutes entamées non comptées, comme dans le Bien-être numérique du téléphone.
                getString(R.string.today_screen_time, label, floor(progress.value).toInt(), target)
            } else {
                getString(R.string.today_screen_time_limit, label, target)
            }
        }
        GoalId.BEDTIME -> {
            val aim = unbroken(progress.goal, progress.target)
            if (progress.measured) {
                getString(R.string.today_bedtime, unbroken(progress.goal, progress.value), aim)
            } else {
                getString(R.string.goal_bedtime_aim, aim)
            }
        }
        GoalId.STEPS, GoalId.READING, GoalId.SLEEP_DURATION, GoalId.WATER -> {
            val aim = unbroken(progress.goal, progress.target)
            when {
                !progress.measured -> getString(R.string.today_target, aim)
                // L'unité se lit sur la cible : « 6 200 / 10 000 pas », « 0 / 2 L ».
                progress.goal == GoalId.STEPS || progress.goal == GoalId.READING || value == 0 ->
                    getString(R.string.today_amount, getString(R.string.today_count, value), aim)
                else -> getString(R.string.today_amount, unbroken(progress.goal, progress.value), aim)
            }
        }
    }
}

/** « Hier : 2 h 45, raté ». Le coucher d'hier est celui de la nuit qui vient de finir, connu ce matin ou encore attendu. */
internal fun Resources.lastBedtimeText(yesterday: GoalProgress): String = when {
    yesterday.status == GoalStatus.UNKNOWN -> getString(R.string.today_last_bedtime_awaited)
    !yesterday.measured -> getString(R.string.today_last_bedtime_not_received)
    else -> getString(
        if (yesterday.status == GoalStatus.MET) R.string.today_last_bedtime_met else R.string.today_last_bedtime_missed,
        unbroken(yesterday.goal, yesterday.value),
    )
}

/** Le bouton d'une action rapide. Un verre d'une autre taille que d'habitude la dit : « +1 verre (33 cL) ». */
internal fun Resources.quickActionLabel(action: QuickAction, settings: Settings): String = when (action) {
    QuickAction.ADD_GLASS -> settings.customGlassMl
        ?.let { getString(R.string.today_action_glass_size, volume(it.toDouble())) }
        ?: getString(R.string.today_action_glass)
    QuickAction.ADD_CHAPTER -> getString(R.string.today_action_chapter)
    QuickAction.COMPLETE_SESSION -> getString(R.string.today_action_session)
}

/** La valeur et son unité restent sur la même ligne. */
private fun Resources.unbroken(goal: GoalId, value: Double): String = goalValue(goal, value).replace(' ', '\u00A0')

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
