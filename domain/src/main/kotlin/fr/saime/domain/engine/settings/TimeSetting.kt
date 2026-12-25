package fr.saime.domain.engine.settings

import fr.saime.domain.model.Settings
import java.time.LocalTime

/** Une heure du rythme, acceptée de [earliest] à [latest] comprises ; la plage peut passer minuit. */
enum class TimeSetting(val earliest: LocalTime, val latest: LocalTime) {
    BEDTIME(earliest = LocalTime.of(20, 0), latest = LocalTime.of(3, 0)),
    WAKE(earliest = LocalTime.of(4, 0), latest = LocalTime.NOON),
    ;

    fun accepts(time: LocalTime): Boolean =
        if (earliest <= latest) time in earliest..latest else time >= earliest || time <= latest

    fun valueIn(settings: Settings): LocalTime = when (this) {
        BEDTIME -> settings.targets.bedtime
        WAKE -> settings.wakeTime
    }

    internal fun set(settings: Settings, time: LocalTime): Settings = when (this) {
        BEDTIME -> settings.copy(targets = settings.targets.copy(bedtime = time))
        WAKE -> settings.copy(wakeTime = time)
    }
}
