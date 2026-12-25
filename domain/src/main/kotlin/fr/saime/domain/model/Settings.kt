@file:UseSerializers(LocalDateSerializer::class, LocalTimeSerializer::class)

package fr.saime.domain.model

import java.time.LocalDate
import java.time.LocalTime
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers

/**
 * Tous les réglages. `Settings()` porte les valeurs par défaut de la conception.
 *
 * Tout nouveau champ doit avoir une valeur par défaut : les réglages déjà enregistrés ne l'ont pas.
 */
@Serializable
data class Settings(
    val enabledGoals: Set<GoalId> = GoalId.entries.toSet(),
    val targets: GoalTargets = GoalTargets(),
    /** Objectifs à atteindre pour valider la journée ; le moteur le plafonne au nombre d'objectifs actifs. */
    val validationThreshold: Int = 5,
    val glassSizeMl: Int = 250,
    val bedtimeToleranceMinutes: Int = 15,
    val sportCycle: SportCycle = SportCycle(),
    val trackedApps: List<TrackedApp> = listOf(TrackedApp("com.instagram.android", "Instagram", limitMinutes = 15)),
    /** Heure de lever : fin du silence et début du brief du matin. */
    val wakeTime: LocalTime = LocalTime.of(7, 30),
    val notifications: NotificationSettings = NotificationSettings(),
    /** Mode pause ; `null` quand il est inactif. */
    val pause: PausePeriod? = null,
    val firstName: String = "",
    /** Livre en cours, facultatif ; vide si aucun. */
    val currentBook: String = "",
    /** Longueur de série promise à l'accueil (7, 14 ou 30 jours) ; `null` sans engagement. */
    val streakCommitmentDays: Int? = null,
    val onboardingDone: Boolean = false,
    /** Où reprendre l'accueil ; sans effet une fois [onboardingDone]. */
    val onboardingStep: OnboardingStep = OnboardingStep.WELCOME,
    /** Premier jour suivi ; `null` tant que l'accueil n'est pas terminé. */
    val startDate: LocalDate? = null,
    /** Minuteur Pomodoro. */
    val focus: FocusSettings = FocusSettings(),
)

/** Cibles des objectifs. Celles du sport et du temps d'écran sont le cycle et la limite de chaque application. */
@Serializable
data class GoalTargets(
    val steps: Int = 10_000,
    val readingChapters: Int = 1,
    val sleepMinutes: Int = 450,
    val bedtime: LocalTime = LocalTime.of(23, 0),
    val waterMl: Int = 2_000,
)

@Serializable
data class TrackedApp(
    val packageName: String,
    val label: String,
    val limitMinutes: Int,
)

@Serializable
data class NotificationSettings(
    val intensity: NotificationIntensity = NotificationIntensity.STANDARD,
    /** Début du silence ; il finit à [Settings.wakeTime]. */
    val quietStart: LocalTime = LocalTime.of(22, 30),
    val disabledKinds: Set<NotificationKind> = emptySet(),
    /** Service de veille : notification permanente et alertes de temps d'écran en direct. */
    val liveWatch: Boolean = true,
)

/** Journées en pause, bornes comprises ; sans [until], jusqu'à ce que l'utilisateur l'arrête. */
@Serializable
data class PausePeriod(
    val from: LocalDate,
    val until: LocalDate? = null,
) {
    operator fun contains(date: LocalDate): Boolean = date >= from && (until == null || date <= until)
}
