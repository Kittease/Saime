@file:UseSerializers(LocalDateSerializer::class)

package fr.saime.domain.model

import java.time.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers

enum class GoalStatus { PENDING, ON_TRACK, MET, MISSED, UNKNOWN }

@Serializable
data class GoalProgress(
    val goal: GoalId,
    val status: GoalStatus,
    val value: Double,
    val target: Double,
    /** 0..1, borné ; pour SCREEN_TIME et BEDTIME : part de marge consommée. */
    val ratio: Float,
    /** Donne l'XP partiel. */
    val halfDone: Boolean,
    /** Précisions propres à l'objectif, voir [ProgressDetail]. */
    val detail: Map<String, String> = emptyMap(),
)

/** Clés de [GoalProgress.detail]. */
object ProgressDetail {
    /** Sport : nom du [SportStepType] dû ce jour-là. */
    const val DUE_STEP = "dueStep"

    /** Temps d'écran : paquet de l'application la plus proche de sa limite. */
    const val WORST_PACKAGE = "worstPackage"
}

enum class DayOutcome { IN_PROGRESS, PERFECT, VALIDATED, FROZEN, REPAIRED, PAUSED, MISSED }

@Serializable
data class DaySummary(
    val date: LocalDate,
    /** Objectifs actifs seulement. */
    val goals: List<GoalProgress>,
    /** `MET` + `ON_TRACK`. */
    val metCount: Int,
    val activeCount: Int,
    val threshold: Int,
    /** Journée clôturée. */
    val closed: Boolean,
    val paused: Boolean,
    /** Rempli par le moteur de série pour les journées clôturées. */
    val outcome: DayOutcome,
    val xp: Int,
)
