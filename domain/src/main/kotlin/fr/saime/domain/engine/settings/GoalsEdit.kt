package fr.saime.domain.engine.settings

import fr.saime.domain.engine.day.activeGoals
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.PausePeriod
import fr.saime.domain.model.Settings
import java.time.LocalDate
import java.time.LocalTime

/** Un changement des objectifs, du rythme ou de la pause (conception §2 et §3). */
sealed interface GoalsEdit {
    data class SetEnabled(val goal: GoalId, val enabled: Boolean) : GoalsEdit

    /** Un cran de plus ou de moins : deux appuis rapprochés comptent toujours pour deux. */
    data class Step(val setting: NumberSetting, val up: Boolean) : GoalsEdit

    data class SetTime(val setting: TimeSetting, val time: LocalTime) : GoalsEdit

    /** Vide pour ne plus avoir de prénom. */
    data class SetFirstName(val name: String) : GoalsEdit

    /** Commence une pause aujourd'hui, ou change la fin de celle en cours ; sans [until], elle dure jusqu'à [Resume]. */
    data class Pause(val until: LocalDate? = null) : GoalsEdit

    /** Termine la pause : la journée en cours compte de nouveau. */
    data object Resume : GoalsEdit

    /** Les réglages après ce changement ; les mêmes s'il est refusé. */
    fun applyTo(settings: Settings, today: LocalDate): Settings = when (this) {
        is SetEnabled -> when {
            enabled -> settings.copy(enabledGoals = settings.enabledGoals + goal)
            settings.canDisable(goal) -> settings.copy(enabledGoals = settings.enabledGoals - goal)
            else -> settings
        }
        is Step -> (if (up) setting.above(settings) else setting.below(settings))
            ?.let { setting.set(settings, it) } ?: settings
        is SetTime -> if (setting.accepts(time)) setting.set(settings, time) else settings
        is SetFirstName -> settings.copy(firstName = name.trim())
        is Pause -> if (until != null && until < today) {
            settings
        } else {
            settings.copy(pause = PausePeriod(from = settings.pauseOn(today)?.from ?: today, until = until))
        }
        Resume -> settings.pauseOn(today)?.let { pause ->
            // Les journées déjà passées en pause le restent.
            settings.copy(pause = pause.copy(until = today.minusDays(1)).takeIf { pause.from < today })
        } ?: settings
    }
}

/** Sans aucun objectif actif, plus aucune journée ne se validerait : le dernier ne se désactive pas. */
fun Settings.canDisable(goal: GoalId): Boolean = (activeGoals - goal).isNotEmpty()

/** La pause en cours à [date], s'il y en a une. */
fun Settings.pauseOn(date: LocalDate): PausePeriod? = pause?.takeIf { date in it }
