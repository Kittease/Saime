package fr.saime.domain.engine.sport

import fr.saime.domain.model.SportStepType
import fr.saime.domain.model.Suggestion
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Une séance enregistrée par la montre. */
data class WatchSession(
    /** Identifiant stable : le même à chaque lecture. */
    val id: String,
    val start: Instant,
    val end: Instant,
    /** Fuseau où la séance a commencé. */
    val zone: ZoneId,
    /** `CARDIO` ou `STRENGTH`. */
    val type: SportStepType,
    /** Nom affichable de l'activité, s'il est connu. */
    val activity: String? = null,
)

/** Quelles séances de la montre proposer à l'utilisateur (conception §2.2). */
object SuggestionEngine {
    val MIN_DURATION: Duration = Duration.ofMinutes(10)

    /** Parmi [days], ceux dont l'utilisateur peut encore modifier les séances : hier et aujourd'hui. */
    fun openDays(days: List<LocalDate>, today: LocalDate): List<LocalDate> =
        days.filter { it in today.minusDays(1)..today }

    /**
     * Une suggestion par séance d'au moins [MIN_DURATION] commencée l'un des [days], dans l'ordre chronologique. Une
     * séance qui passe minuit compte pour le jour où elle a commencé.
     */
    fun suggest(sessions: List<WatchSession>, days: List<LocalDate>): List<Suggestion> =
        sessions.sortedBy { it.start }.mapNotNull { session ->
            val date = session.start.atZone(session.zone).toLocalDate()
            val duration = Duration.between(session.start, session.end)
            if (date !in days || duration < MIN_DURATION) return@mapNotNull null
            Suggestion(
                id = session.id,
                date = date,
                startedAt = session.start,
                durationMinutes = duration.toMinutes().toInt(),
                type = session.type,
                activity = session.activity,
            )
        }
}
