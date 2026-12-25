package fr.saime.domain.engine.notif

import java.time.LocalTime

/** Ce que vaut une heure de début du silence, qui finit toujours à l'heure de lever (conception §6.1). */
enum class QuietStartCheck {
    VALID,

    /** Le silence commencerait à l'heure où il finit. */
    SAME_AS_WAKE,

    /** Hors de la plage du soir : le silence couvrirait la journée et plus aucun rappel ne partirait. */
    OUT_OF_RANGE,
}

object QuietHours {
    /** Première et dernière heures acceptées pour le début du silence ; la plage passe minuit. */
    val EARLIEST_START: LocalTime = LocalTime.of(18, 0)
    val LATEST_START: LocalTime = LocalTime.of(3, 0)

    fun check(start: LocalTime, wakeTime: LocalTime): QuietStartCheck = when {
        start == wakeTime -> QuietStartCheck.SAME_AS_WAKE
        start < EARLIEST_START && start > LATEST_START -> QuietStartCheck.OUT_OF_RANGE
        else -> QuietStartCheck.VALID
    }
}
