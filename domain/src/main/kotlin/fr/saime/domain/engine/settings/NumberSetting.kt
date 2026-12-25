package fr.saime.domain.engine.settings

import fr.saime.domain.engine.day.activeGoals
import fr.saime.domain.model.GoalTargets
import fr.saime.domain.model.Settings

/**
 * Un réglage chiffré, qui se change cran par cran entre des bornes raisonnables : une valeur absurde (0 pas, seuil
 * à 0) n'est jamais atteinte. Une valeur hors de ces crans, venue d'ailleurs, rejoint le cran voisin.
 */
enum class NumberSetting {
    STEPS,
    CHAPTERS,
    SLEEP_MINUTES,
    BEDTIME_TOLERANCE,
    WATER_ML,

    /** De 10 à 100 cL par pas de 5, plus la canette de 33 cL. */
    GLASS_ML,

    /** Objectifs à atteindre pour valider la journée, au plus autant que d'objectifs actifs. */
    THRESHOLD,
    ;

    fun valueIn(settings: Settings): Int = when (this) {
        STEPS -> settings.targets.steps
        CHAPTERS -> settings.targets.readingChapters
        SLEEP_MINUTES -> settings.targets.sleepMinutes
        BEDTIME_TOLERANCE -> settings.bedtimeToleranceMinutes
        WATER_ML -> settings.targets.waterMl
        GLASS_ML -> settings.glassSizeMl
        // Le seuil choisi reste enregistré : il revient avec les objectifs réactivés.
        THRESHOLD -> minOf(settings.validationThreshold, settings.activeGoals.size)
    }

    /** Le cran au-dessus ; `null` au maximum. */
    fun above(settings: Settings): Int? = valueIn(settings).let { value -> choices(settings).firstOrNull { it > value } }

    /** Le cran au-dessous ; `null` au minimum. */
    fun below(settings: Settings): Int? = valueIn(settings).let { value -> choices(settings).lastOrNull { it < value } }

    /** Dans l'ordre croissant. */
    private fun choices(settings: Settings): List<Int> = when (this) {
        STEPS -> STEPS_CHOICES
        CHAPTERS -> CHAPTER_CHOICES
        SLEEP_MINUTES -> SLEEP_CHOICES
        BEDTIME_TOLERANCE -> TOLERANCE_CHOICES
        WATER_ML -> WATER_CHOICES
        GLASS_ML -> GLASS_CHOICES
        THRESHOLD -> (1..settings.activeGoals.size).toList()
    }

    internal fun set(settings: Settings, value: Int): Settings {
        fun targets(change: GoalTargets.() -> GoalTargets) = settings.copy(targets = settings.targets.change())
        return when (this) {
            STEPS -> targets { copy(steps = value) }
            CHAPTERS -> targets { copy(readingChapters = value) }
            SLEEP_MINUTES -> targets { copy(sleepMinutes = value) }
            BEDTIME_TOLERANCE -> settings.copy(bedtimeToleranceMinutes = value)
            WATER_ML -> targets { copy(waterMl = value) }
            GLASS_ML -> settings.copy(glassSizeMl = value)
            THRESHOLD -> settings.copy(validationThreshold = value)
        }
    }

    private companion object {
        val STEPS_CHOICES = (1_000..50_000 step 500).toList()
        val CHAPTER_CHOICES = (1..20).toList()
        val SLEEP_CHOICES = (4 * 60..12 * 60 step 15).toList()
        val TOLERANCE_CHOICES = (0..60 step 5).toList()
        val WATER_CHOICES = (500..5_000 step 250).toList()
        val GLASS_CHOICES = ((100..1_000 step 50) + 330).sorted()
    }
}
