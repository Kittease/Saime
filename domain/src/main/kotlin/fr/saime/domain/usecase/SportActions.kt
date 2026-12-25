package fr.saime.domain.usecase

import fr.saime.domain.engine.sport.SportCycleEngine
import fr.saime.domain.model.Entry
import fr.saime.domain.model.EntryMeta
import fr.saime.domain.model.EntrySource
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.SportStepType
import fr.saime.domain.model.SuggestionStatus
import fr.saime.domain.repo.DayRepository
import fr.saime.domain.repo.EntryRepository
import fr.saime.domain.repo.PlayerRepository
import fr.saime.domain.repo.SettingsRepository
import fr.saime.domain.repo.SuggestionRepository
import fr.saime.domain.time.Clock
import java.time.Instant
import java.time.LocalDate

class SportActions(
    private val clock: Clock,
    private val settings: SettingsRepository,
    private val entries: EntryRepository,
    private val days: DayRepository,
    private val player: PlayerRepository,
    private val suggestions: SuggestionRepository,
    private val refreshDay: RefreshDay,
    private val gesture: UserGesture,
) {
    /**
     * « Séance faite » : enregistre une séance du type dû aujourd'hui. Sans effet un jour de repos, ou si cette
     * séance est déjà faite : un double appui n'en crée pas deux.
     */
    suspend fun completeDueSession(): ActionResult = gesture.perform {
        val today = clock.today()
        // Tant que la veille n'est pas clôturée, le cycle en est encore à l'étape d'hier.
        if (days.getDay(today) == null) refreshDay()
        val dueStep = SportCycleEngine.dueStep(settings.get().sportCycle, player.get().sportPosition)
        val alreadyDone = SportCycleEngine.evaluate(dueStep, entries.getDay(today)).advances
        if (!alreadyDone) entries.put(session(dueStep, durationMinutes = 0, today, clock.now()))
        !alreadyDone
    }

    /**
     * Enregistre une séance choisie à la main.
     *
     * @param type `CARDIO` ou `STRENGTH`.
     * @param durationMinutes 0 si elle est inconnue.
     */
    suspend fun addSession(
        type: SportStepType,
        durationMinutes: Int = 0,
        date: LocalDate = clock.today(),
    ): ActionResult {
        require(type != SportStepType.REST) { "Un repos n'est pas une séance" }
        require(durationMinutes >= 0) { "Durée négative : $durationMinutes" }
        return gesture.performOn(date) {
            entries.put(session(type, durationMinutes, date, clock.now()))
            true
        }
    }

    /** Supprime la séance portant cet [Entry.id]. Une suggestion acceptée puis supprimée n'est pas reproposée. */
    suspend fun removeSession(id: Long): ActionResult {
        val session = entries.get(id)?.takeIf { it.goal == GoalId.SPORT } ?: return gesture.perform { false }
        return gesture.performOn(session.date) {
            entries.delete(id)
            true
        }
    }

    /** Enregistre la séance vue par la montre. Sans effet si la suggestion a déjà reçu une réponse. */
    suspend fun acceptSuggestion(id: String): ActionResult {
        val suggestion = suggestions.get(id)?.takeIf { it.status == SuggestionStatus.PENDING }
            ?: return gesture.perform { false }
        return gesture.performOn(suggestion.date) {
            // La séance d'abord : une interruption entre les deux laisse la suggestion en attente, et la clé empêche
            // de créer la séance deux fois.
            entries.put(
                session(suggestion.type, suggestion.durationMinutes, suggestion.date, suggestion.startedAt, key = id),
            )
            suggestions.resolve(id, SuggestionStatus.ACCEPTED)
        }
    }

    suspend fun dismissSuggestion(id: String): ActionResult = gesture.perform {
        suggestions.resolve(id, SuggestionStatus.DISMISSED)
    }

    private fun session(
        type: SportStepType,
        durationMinutes: Int,
        date: LocalDate,
        at: Instant,
        key: String? = null,
    ) = Entry(
        goal = GoalId.SPORT,
        date = date,
        at = at,
        value = durationMinutes.toDouble(),
        source = EntrySource.MANUAL,
        key = key,
        meta = mapOf(EntryMeta.TYPE to type.name),
    )
}
