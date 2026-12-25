@file:UseSerializers(InstantSerializer::class, LocalDateSerializer::class)

package fr.saime.domain.model

import java.time.Instant
import java.time.LocalDate
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers

/**
 * Les réglages du minuteur Pomodoro (conception §10). Ses bornes sont dans `FocusNumber`.
 *
 * Tout nouveau champ doit avoir une valeur par défaut, comme dans [Settings].
 */
@Serializable
data class FocusSettings(
    val focusMinutes: Int = 25,
    val shortBreakMinutes: Int = 5,
    val longBreakMinutes: Int = 15,
    /** La pause est longue tous les tant de focus : la longueur d'un cycle. */
    val focusesPerCycle: Int = 4,
    /** À la fin d'un focus, la pause commence seule. */
    val autoStartBreak: Boolean = true,
    /** À la fin d'une pause, le focus suivant commence seul. */
    val autoStartFocus: Boolean = false,
    val endSound: Boolean = true,
    val endVibration: Boolean = true,
    /** Garde l'écran allumé pendant un focus. */
    val keepScreenOn: Boolean = true,
)

enum class FocusSegmentKind { FOCUS, SHORT_BREAK, LONG_BREAK }

/** Une place dans le cycle. */
@Serializable
data class FocusStep(
    val kind: FocusSegmentKind,
    /** Rang du focus dans le cycle, à partir de 1 ; pour une pause, celui du focus qui la précède. */
    val focusNumber: Int,
)

/** Un segment commencé. Sa durée est fixée à son départ : changer les réglages ne le modifie plus. */
@Serializable
data class FocusSegment(
    val step: FocusStep,
    val plannedSeconds: Int,
    val startedAt: Instant,
    /** Le jour où il a commencé, dans le fuseau d'alors : celui pour lequel un focus compte. */
    val date: LocalDate,
)

/** Où en est le minuteur. C'est tout ce qui s'enregistre : le temps restant s'en déduit. */
@Serializable
sealed interface FocusTimer {
    @Serializable
    @SerialName("idle")
    data object Idle : FocusTimer

    /** Le segment d'avant est fini ; [next] attend que l'utilisateur le démarre. */
    @Serializable
    @SerialName("waiting")
    data class Waiting(val next: FocusStep) : FocusTimer

    /** [endsAt] peut être passé : personne n'a encore enregistré la fin du segment. */
    @Serializable
    @SerialName("running")
    data class Running(val segment: FocusSegment, val endsAt: Instant) : FocusTimer

    @Serializable
    @SerialName("paused")
    data class Paused(val segment: FocusSegment, val remainingMillis: Long) : FocusTimer
}

enum class FocusOutcome {
    /** Allé jusqu'au bout. Seuls ces focus se comptent. */
    COMPLETED,

    /** Arrêté ou passé avant la fin. */
    ABANDONED,
}

/** Un focus du journal. Les pauses n'y sont pas. */
@Serializable
data class FocusSession(
    val date: LocalDate,
    /** Identifie le focus : le journal n'en a qu'un par instant de départ. */
    val startedAt: Instant,
    val plannedSeconds: Int,
    /** Temps réellement passé, suspensions déduites. */
    val doneSeconds: Int,
    val outcome: FocusOutcome,
)
