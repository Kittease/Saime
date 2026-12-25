package fr.saime.app.ui.focus

import android.content.res.Resources
import androidx.annotation.StringRes
import fr.saime.app.R
import fr.saime.domain.model.FocusSegmentKind
import fr.saime.domain.model.FocusStep
import java.time.Instant
import java.time.ZoneId

@get:StringRes
internal val FocusSegmentKind.label: Int
    get() = when (this) {
        FocusSegmentKind.FOCUS -> R.string.focus_kind_focus
        FocusSegmentKind.SHORT_BREAK -> R.string.focus_kind_short_break
        FocusSegmentKind.LONG_BREAK -> R.string.focus_kind_long_break
    }

@get:StringRes
internal val FocusSegmentKind.startLabel: Int
    get() = when (this) {
        FocusSegmentKind.FOCUS -> R.string.focus_start_focus
        FocusSegmentKind.SHORT_BREAK -> R.string.focus_start_short_break
        FocusSegmentKind.LONG_BREAK -> R.string.focus_start_long_break
    }

@get:StringRes
internal val FocusSegmentKind.skipLabel: Int
    get() = when (this) {
        FocusSegmentKind.FOCUS -> R.string.focus_skip
        FocusSegmentKind.SHORT_BREAK -> R.string.focus_skip_short_break
        FocusSegmentKind.LONG_BREAK -> R.string.focus_skip_long_break
    }

@get:StringRes
internal val FocusSegmentKind.suspendedLabel: Int
    get() = when (this) {
        FocusSegmentKind.FOCUS -> R.string.focus_suspended_focus
        FocusSegmentKind.SHORT_BREAK -> R.string.focus_suspended_short_break
        FocusSegmentKind.LONG_BREAK -> R.string.focus_suspended_long_break
    }

/** « Focus 2 sur 4 », « Pause courte ». */
internal fun Resources.stepTitle(step: FocusStep, cycleLength: Int): String =
    if (step.kind == FocusSegmentKind.FOCUS) {
        getString(R.string.focus_step, step.focusNumber, cycleLength)
    } else {
        getString(step.kind.label)
    }

/** « Focus 2 terminé », « Pause courte terminée ». */
internal fun Resources.endedTitle(step: FocusStep): String = when (step.kind) {
    FocusSegmentKind.FOCUS -> getString(R.string.focus_ended_focus, step.focusNumber)
    FocusSegmentKind.SHORT_BREAK -> getString(R.string.focus_ended_short_break)
    FocusSegmentKind.LONG_BREAK -> getString(R.string.focus_ended_long_break)
}

/** « 14 h 25 ». */
internal fun Resources.endTime(at: Instant, zone: ZoneId): String =
    at.atZone(zone).let { getString(R.string.goal_value_time, it.hour, it.minute) }
