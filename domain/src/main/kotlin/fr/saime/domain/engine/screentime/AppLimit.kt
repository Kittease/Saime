package fr.saime.domain.engine.screentime

/** Limites qu'on peut donner à une application suivie, en minutes par jour. */
object AppLimit {
    const val STEP = 5
    val RANGE = 5..240

    /** Proposée pour une application qu'on commence à suivre. */
    const val DEFAULT = 30

    /** Choix en un tap. */
    val PRESETS = listOf(15, 30, 45, 60)

    /** Le multiple de [STEP] suivant : 17 donne 20. */
    fun above(minutes: Int): Int = ((Math.floorDiv(minutes, STEP) + 1) * STEP).coerceIn(RANGE)

    /** Le multiple de [STEP] précédent : 17 donne 15. */
    fun below(minutes: Int): Int = (Math.floorDiv(minutes - 1, STEP) * STEP).coerceIn(RANGE)
}
