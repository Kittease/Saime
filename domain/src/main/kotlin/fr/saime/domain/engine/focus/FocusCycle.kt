package fr.saime.domain.engine.focus

import fr.saime.domain.model.FocusSegmentKind
import fr.saime.domain.model.FocusSettings

/** Un segment du cycle à venir, pour en montrer les proportions. */
data class PlannedFocusSegment(val kind: FocusSegmentKind, val minutes: Int)

/** Tout le cycle que ces réglages donnent, dans l'ordre : il commence par un focus et finit par la pause longue. */
fun FocusSettings.plannedCycle(): List<PlannedFocusSegment> = with(bounded()) {
    List(focusesPerCycle) { index ->
        val last = index == focusesPerCycle - 1
        listOf(
            PlannedFocusSegment(FocusSegmentKind.FOCUS, focusMinutes),
            if (last) {
                PlannedFocusSegment(FocusSegmentKind.LONG_BREAK, longBreakMinutes)
            } else {
                PlannedFocusSegment(FocusSegmentKind.SHORT_BREAK, shortBreakMinutes)
            },
        )
    }.flatten()
}
