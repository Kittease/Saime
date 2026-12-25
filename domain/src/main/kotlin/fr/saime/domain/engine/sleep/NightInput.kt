package fr.saime.domain.engine.sleep

import fr.saime.domain.model.Settings
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** Ce que vaut une nuit saisie avec ses heures de coucher et de réveil. */
sealed interface NightCheck {
    data class Valid(val sleepMinutes: Int) : NightCheck

    enum class Invalid : NightCheck {
        WAKE_BEFORE_BEDTIME,
        TOO_LONG,

        /** Le réveil est encore à venir. */
        NOT_OVER,
    }
}

/** Saisie d'une nuit : coucher entre midi la veille et midi le jour du réveil, réveil le jour même. */
data class NightInput(val bedtime: LocalTime, val wake: LocalTime) {

    /** @param date jour du réveil, pour lequel la nuit compte. */
    fun check(date: LocalDate, now: Instant, zone: ZoneId): NightCheck {
        val evening = if (bedtime >= LocalTime.NOON) date.minusDays(1) else date
        val start = evening.atTime(bedtime).atZone(zone).toInstant()
        val end = date.atTime(wake).atZone(zone).toInstant()
        val slept = Duration.between(start, end)
        return when {
            slept <= Duration.ZERO -> NightCheck.Invalid.WAKE_BEFORE_BEDTIME
            slept > MAX_NIGHT -> NightCheck.Invalid.TOO_LONG
            end > now -> NightCheck.Invalid.NOT_OVER
            else -> NightCheck.Valid(slept.toMinutes().toInt())
        }
    }

    companion object {
        /** Au-delà, une des deux heures est sûrement fausse. */
        val MAX_NIGHT: Duration = Duration.ofHours(16)

        /**
         * Heures proposées à l'ouverture de la saisie : celles de la nuit connue, sinon le rythme réglé, sans proposer
         * un réveil à venir.
         */
        fun suggested(night: NightDay, settings: Settings, date: LocalDate, now: Instant, zone: ZoneId): NightInput {
            val local = now.atZone(zone)
            val habit = settings.wakeTime
            val wake = if (local.toLocalDate() == date) {
                minOf(habit, local.toLocalTime().truncatedTo(ChronoUnit.MINUTES))
            } else {
                habit
            }
            return NightInput(night.bedtime ?: settings.targets.bedtime, night.wake ?: wake)
        }
    }
}
