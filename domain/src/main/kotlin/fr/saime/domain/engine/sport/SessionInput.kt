package fr.saime.domain.engine.sport

import fr.saime.domain.model.SportStepType

/** Une séance en cours de saisie. La durée se règle par pas de [STEP] minutes ; 0 veut dire « non précisée ». */
data class SessionInput(val type: SportStepType, val durationMinutes: Int = 0) {
    val canShorten: Boolean get() = durationMinutes > 0
    val canLengthen: Boolean get() = durationMinutes < MAX

    fun shorter(): SessionInput = copy(durationMinutes = (durationMinutes - STEP).coerceAtLeast(0))
    fun longer(): SessionInput = copy(durationMinutes = (durationMinutes + STEP).coerceAtMost(MAX))

    companion object {
        const val STEP = 5
        const val MAX = 600

        /** Durées courantes, à choisir en un tap. */
        val SHORTCUTS = listOf(20, 30, 45, 60, 90)
    }
}
