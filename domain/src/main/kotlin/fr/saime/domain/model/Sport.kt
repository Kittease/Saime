@file:UseSerializers(InstantSerializer::class, LocalDateSerializer::class)

package fr.saime.domain.model

import java.time.Instant
import java.time.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers

enum class SportStepType { CARDIO, STRENGTH, REST }

/** Étapes du cycle, dans l'ordre. La position courante est dans [PlayerState.sportPosition]. */
@Serializable
data class SportCycle(
    val steps: List<SportStepType> = listOf(SportStepType.CARDIO, SportStepType.STRENGTH, SportStepType.REST),
)

enum class SuggestionStatus { PENDING, ACCEPTED, DISMISSED }

/** Une séance vue par la montre, que l'utilisateur accepte ou écarte. */
@Serializable
data class Suggestion(
    /** Identifiant Health Connect de la séance ; devient [Entry.key] si elle est acceptée. */
    val id: String,
    val date: LocalDate,
    val startedAt: Instant,
    val durationMinutes: Int,
    /** `CARDIO` ou `STRENGTH`, jamais `REST`. */
    val type: SportStepType,
    /** Nom affichable de l'activité (« course »), s'il est connu. */
    val activity: String? = null,
    val status: SuggestionStatus = SuggestionStatus.PENDING,
)
