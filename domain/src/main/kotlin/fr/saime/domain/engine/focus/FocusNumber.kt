package fr.saime.domain.engine.focus

import fr.saime.domain.model.FocusSettings

/** Un réglage chiffré du minuteur, qui se change cran par cran entre ses bornes. */
enum class FocusNumber(private val range: IntRange, private val increment: Int) {
    FOCUS_MINUTES(5..90, increment = 5),
    SHORT_BREAK_MINUTES(1..30, increment = 1),
    LONG_BREAK_MINUTES(5..60, increment = 5),
    FOCUSES_PER_CYCLE(2..8, increment = 1),
    ;

    fun valueIn(settings: FocusSettings): Int = when (this) {
        FOCUS_MINUTES -> settings.focusMinutes
        SHORT_BREAK_MINUTES -> settings.shortBreakMinutes
        LONG_BREAK_MINUTES -> settings.longBreakMinutes
        FOCUSES_PER_CYCLE -> settings.focusesPerCycle
    }

    /** Le cran au-dessus ; `null` au maximum. */
    fun above(settings: FocusSettings): Int? = valueIn(settings).let { value -> choices.firstOrNull { it > value } }

    /** Le cran au-dessous ; `null` au minimum. */
    fun below(settings: FocusSettings): Int? = valueIn(settings).let { value -> choices.lastOrNull { it < value } }

    /** [value] est ramenée entre les bornes. */
    fun set(settings: FocusSettings, value: Int): FocusSettings {
        val allowed = value.coerceIn(range)
        return when (this) {
            FOCUS_MINUTES -> settings.copy(focusMinutes = allowed)
            SHORT_BREAK_MINUTES -> settings.copy(shortBreakMinutes = allowed)
            LONG_BREAK_MINUTES -> settings.copy(longBreakMinutes = allowed)
            FOCUSES_PER_CYCLE -> settings.copy(focusesPerCycle = allowed)
        }
    }

    private val choices get() = range step increment
}

/** Les mêmes réglages, chaque nombre ramené entre ses bornes : une valeur absurde peut venir d'un fichier importé. */
fun FocusSettings.bounded(): FocusSettings =
    FocusNumber.entries.fold(this) { settings, number -> number.set(settings, number.valueIn(settings)) }
