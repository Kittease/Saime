package fr.saime.domain.engine.journey

import fr.saime.domain.model.DaySummary
import java.time.LocalDate
import java.time.YearMonth

/** Ce que le calendrier montre d'un jour : son résultat, ou pourquoi il n'en a pas. */
enum class CalendarStatus {
    PERFECT,
    VALIDATED,
    FROZEN,
    REPAIRED,
    PAUSED,
    MISSED,

    /** Aujourd'hui, même déjà validé : la journée n'est pas finie. */
    IN_PROGRESS,

    /** Hier, tant que son verdict dépend de la nuit qui l'a suivi (conception §3.3). */
    AWAITING_NIGHT,
    UPCOMING,

    /** Avant l'installation. */
    UNTRACKED,
}

data class CalendarDay(
    val date: LocalDate,
    val status: CalendarStatus,
    /** `null` pour un jour à venir ou jamais suivi. */
    val summary: DaySummary?,
)

data class CalendarMonth(
    val month: YearMonth,
    /** Semaines de sept cases, du lundi au dimanche ; `null` pour une case hors du mois. */
    val weeks: List<List<CalendarDay?>>,
    /** Faux au mois de la première journée suivie. */
    val hasPrevious: Boolean,
    /** Faux au mois en cours. */
    val hasNext: Boolean,
)

/** Avancement de la série promise à l'accueil. */
data class CommitmentProgress(
    val targetDays: Int,
    /** Jours de série comptés vers l'engagement, au plus [targetDays]. */
    val reachedDays: Int,
    /** Une série de cette longueur a été atteinte : c'est acquis, même si elle s'est arrêtée depuis. */
    val kept: Boolean,
) {
    val ratio: Float get() = reachedDays.toFloat() / targetDays
}
