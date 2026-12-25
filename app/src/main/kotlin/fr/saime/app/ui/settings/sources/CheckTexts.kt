package fr.saime.app.ui.settings.sources

import android.content.res.Resources
import androidx.annotation.StringRes
import fr.saime.app.R
import fr.saime.app.ui.components.ChipTone
import fr.saime.app.ui.journey.dayAndMonth
import fr.saime.domain.engine.checkup.CheckIssue
import fr.saime.domain.engine.checkup.CheckItem
import fr.saime.domain.engine.checkup.CheckResult
import fr.saime.domain.engine.checkup.CheckState
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

internal enum class CheckSection(@param:StringRes val title: Int, val items: List<CheckItem>) {
    WATCH(R.string.sources_section_watch, listOf(CheckItem.MI_FITNESS)),
    HEALTH(
        R.string.sources_section_health,
        listOf(CheckItem.STEPS, CheckItem.SLEEP, CheckItem.EXERCISE, CheckItem.HEALTH_BACKGROUND),
    ),
    PHONE(
        R.string.sources_section_phone,
        listOf(CheckItem.USAGE_STATS, CheckItem.NOTIFICATIONS, CheckItem.EXACT_ALARMS),
    ),
    BACKGROUND(
        R.string.sources_section_background,
        listOf(CheckItem.AUTOSTART, CheckItem.BATTERY, CheckItem.LIVE_WATCH),
    ),
}

@get:StringRes
internal val CheckItem.title: Int
    get() = when (this) {
        CheckItem.MI_FITNESS -> R.string.sources_mi_fitness_title
        CheckItem.STEPS -> R.string.sources_steps_title
        CheckItem.SLEEP -> R.string.sources_sleep_title
        CheckItem.EXERCISE -> R.string.sources_exercise_title
        CheckItem.HEALTH_BACKGROUND -> R.string.sources_background_title
        CheckItem.USAGE_STATS -> R.string.sources_usage_title
        CheckItem.NOTIFICATIONS -> R.string.sources_notifications_title
        CheckItem.EXACT_ALARMS -> R.string.sources_alarms_title
        CheckItem.AUTOSTART -> R.string.sources_autostart_title
        CheckItem.BATTERY -> R.string.sources_battery_title
        CheckItem.LIVE_WATCH -> R.string.sources_live_watch_title
    }

@get:StringRes
internal val CheckState.label: Int
    get() = when (this) {
        CheckState.OK -> R.string.sources_state_ok
        CheckState.LATE -> R.string.sources_state_late
        CheckState.TO_FIX -> R.string.sources_state_to_fix
        CheckState.UNVERIFIABLE -> R.string.sources_state_unverifiable
        CheckState.OFF -> R.string.sources_state_off
    }

internal val CheckState.tone: ChipTone
    get() = when (this) {
        CheckState.OK -> ChipTone.SPROUT
        CheckState.LATE -> ChipTone.SUN
        CheckState.TO_FIX -> ChipTone.CORAL
        CheckState.UNVERIFIABLE, CheckState.OFF -> ChipTone.NEUTRAL
    }

/** Ce que signifie cet état, et quoi faire s'il est mauvais ; `null` si la dernière donnée suffit. */
@StringRes
internal fun CheckResult.explanation(): Int? = when (issue) {
    CheckIssue.ACCESS_MISSING -> when (item) {
        CheckItem.STEPS -> R.string.sources_steps_missing
        CheckItem.SLEEP -> R.string.sources_sleep_missing
        CheckItem.EXERCISE -> R.string.sources_exercise_missing
        CheckItem.HEALTH_BACKGROUND -> R.string.sources_background_missing
        CheckItem.USAGE_STATS -> R.string.sources_usage_missing
        CheckItem.NOTIFICATIONS -> R.string.sources_notifications_missing
        CheckItem.EXACT_ALARMS -> R.string.sources_alarms_missing
        CheckItem.BATTERY -> R.string.sources_battery_missing
        CheckItem.MI_FITNESS, CheckItem.AUTOSTART, CheckItem.LIVE_WATCH -> null
    }
    CheckIssue.HEALTH_CONNECT_UNAVAILABLE -> R.string.sources_health_unavailable
    CheckIssue.STEPS_NOT_COUNTED -> R.string.sources_steps_not_counted
    CheckIssue.READ_FAILED -> R.string.sources_read_failed
    CheckIssue.NOT_INSTALLED -> R.string.sources_mi_fitness_not_installed
    CheckIssue.NOT_CONNECTED -> R.string.sources_mi_fitness_not_connected
    CheckIssue.CHANNEL_MUTED -> R.string.sources_notifications_muted
    CheckIssue.STOPPED -> R.string.sources_live_watch_stopped
    CheckIssue.FREEZABLE -> R.string.sources_live_watch_freezable
    null -> when (item) {
        CheckItem.MI_FITNESS -> when (state) {
            CheckState.LATE -> R.string.sources_mi_fitness_late
            CheckState.UNVERIFIABLE -> R.string.sources_mi_fitness_unreadable
            else -> null
        }
        CheckItem.STEPS, CheckItem.SLEEP, CheckItem.EXERCISE, CheckItem.USAGE_STATS -> null
        CheckItem.HEALTH_BACKGROUND -> R.string.sources_background_ok
        CheckItem.NOTIFICATIONS -> R.string.sources_notifications_ok
        CheckItem.EXACT_ALARMS -> R.string.sources_alarms_ok
        CheckItem.AUTOSTART -> R.string.sources_autostart_advice
        CheckItem.BATTERY -> R.string.sources_battery_ok
        CheckItem.LIVE_WATCH ->
            if (state == CheckState.OFF) R.string.sources_live_watch_off else R.string.sources_live_watch_ok
    }
}

/** La dernière donnée d'une source, ou son absence ; `null` si l'élément n'en reçoit pas. */
internal fun Resources.lastData(result: CheckResult, now: LocalDateTime, zone: ZoneId): String? {
    val at = result.lastDataAt?.atZone(zone)?.toLocalDateTime()?.let { moment(it, now) }
    return when (result.item) {
        CheckItem.MI_FITNESS -> when {
            at != null -> getString(R.string.sources_mi_fitness_received, at)
            result.state == CheckState.LATE -> getString(R.string.sources_mi_fitness_none)
            else -> null
        }
        CheckItem.STEPS, CheckItem.SLEEP, CheckItem.EXERCISE -> when {
            at != null -> getString(R.string.sources_last_data, at)
            result.state == CheckState.OK -> getString(R.string.sources_no_data)
            else -> null
        }
        CheckItem.USAGE_STATS -> at?.let { getString(R.string.sources_last_measure, it) }
        else -> null
    }
}

/** « aujourd'hui à 8 h 05 », « hier à 22 h 30 », « le 22 décembre à 9 h 00 ». */
private fun Resources.moment(at: LocalDateTime, now: LocalDateTime): String {
    val time = time(at.toLocalTime())
    return when (at.toLocalDate()) {
        now.toLocalDate() -> getString(R.string.sources_moment_today, time)
        now.toLocalDate().minusDays(1) -> getString(R.string.sources_moment_yesterday, time)
        else -> getString(R.string.sources_moment_date, at.toLocalDate().dayAndMonth(), time)
    }
}

internal fun Resources.time(time: LocalTime): String = getString(R.string.goal_value_time, time.hour, time.minute)

/** Le bouton de cet élément. [healthRefused] : la demande de Santé Connect vient d'être refusée. */
@StringRes
internal fun CheckResult.action(healthRefused: Boolean): Int? = when {
    item == CheckItem.MI_FITNESS -> R.string.sources_action_mi_fitness.takeIf { issue != CheckIssue.NOT_INSTALLED }
    issue == CheckIssue.STOPPED -> R.string.sources_action_restart
    issue == CheckIssue.READ_FAILED -> R.string.sources_action_retry
    issue == CheckIssue.ACCESS_MISSING && item in CheckItem.HEALTH ->
        if (healthRefused) R.string.sources_action_health_connect else R.string.sources_action_allow
    issue == CheckIssue.ACCESS_MISSING && item == CheckItem.NOTIFICATIONS -> R.string.sources_action_allow
    issue != null && item in CheckItem.HEALTH -> R.string.sources_action_health_connect
    state == CheckState.OK || state == CheckState.OFF -> R.string.sources_action_open
    else -> R.string.sources_action_settings
}
