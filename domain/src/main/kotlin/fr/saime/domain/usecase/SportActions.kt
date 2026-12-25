package fr.saime.domain.usecase

import fr.saime.domain.engine.sport.CycleEdit
import fr.saime.domain.engine.sport.DayCycle
import fr.saime.domain.engine.sport.SportCycleEngine
import fr.saime.domain.engine.sport.sportCycleOn
import fr.saime.domain.model.DayClosure
import fr.saime.domain.model.Entry
import fr.saime.domain.model.EntryMeta
import fr.saime.domain.model.EntrySource
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.SportCycle
import fr.saime.domain.model.SportStepType
import fr.saime.domain.model.SuggestionStatus
import fr.saime.domain.repo.DayRepository
import fr.saime.domain.repo.EntryRepository
import fr.saime.domain.repo.PlayerRepository
import fr.saime.domain.repo.SettingsRepository
import fr.saime.domain.repo.SuggestionRepository
import fr.saime.domain.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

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
    /** Le cycle et sa position sont dans deux dépôts : un changement les lit et les écrit ensemble. */
    private val cycleLock = Mutex()

    /**
     * « Séance faite » : enregistre une séance du type dû ce jour-là. Sans effet un jour de repos, ou si cette séance
     * est déjà faite : un double appui n'en crée pas deux.
     */
    suspend fun completeDueSession(date: LocalDate = clock.today()): ActionResult = gesture.performOn(date) {
        val today = clock.today()
        ensureYesterdayClosed()
        val due = player.get().sportCycleOn(date, today, settings.get()) ?: return@performOn false
        val dueStep = SportCycleEngine.dueStep(due.cycle, due.position)
        val alreadyDone = SportCycleEngine.evaluate(dueStep, entries.getDay(date)).advances
        if (!alreadyDone) entries.put(session(dueStep, durationMinutes = 0, date, clock.now()))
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

    /**
     * Enregistre la séance vue par la montre. Sans effet si la suggestion a déjà reçu une réponse.
     *
     * Si une séance du même type a déjà été notée à la main ce jour-là, c'est la même : celle de la montre la remplace,
     * avec son heure et sa durée. S'il y en a plusieurs, elle remplace la plus proche dans le temps.
     *
     * @param type `CARDIO` ou `STRENGTH` ; `null` pour garder le type proposé, que la montre ne connaît pas toujours bien.
     */
    suspend fun acceptSuggestion(id: String, type: SportStepType? = null): ActionResult {
        require(type != SportStepType.REST) { "Un repos n'est pas une séance" }
        val suggestion = suggestions.get(id)?.takeIf { it.status == SuggestionStatus.PENDING }
            ?: return gesture.perform { false }
        return gesture.performOn(suggestion.date) {
            val accepted = session(
                type ?: suggestion.type,
                suggestion.durationMinutes,
                suggestion.date,
                suggestion.startedAt,
                key = id,
            )
            // La séance d'abord : une interruption entre les deux laisse la suggestion en attente, et la clé empêche
            // de créer la séance deux fois.
            entries.put(accepted.copy(id = entries.getDay(suggestion.date).replacedBy(accepted)?.id ?: 0))
            suggestions.resolve(id, SuggestionStatus.ACCEPTED)
        }
    }

    /** La saisie manuelle que [accepted] remplace, s'il y en a une. */
    private fun List<Entry>.replacedBy(accepted: Entry): Entry? {
        if (any { it.goal == GoalId.SPORT && it.key == accepted.key }) return null
        return filter {
            it.goal == GoalId.SPORT &&
                it.source == EntrySource.MANUAL &&
                it.key == null &&
                it.meta[EntryMeta.TYPE] == accepted.meta[EntryMeta.TYPE]
        }.minByOrNull { Duration.between(it.at, accepted.at).abs() }
    }

    suspend fun dismissSuggestion(id: String): ActionResult = gesture.perform {
        suggestions.resolve(id, SuggestionStatus.DISMISSED)
    }

    /**
     * Change le cycle ou son étape due, dès aujourd'hui. La journée d'hier garde le cycle qu'elle avait. Sans effet si
     * le changement est refusé.
     */
    suspend fun editCycle(edit: CycleEdit): ActionResult = gesture.perform {
        ensureYesterdayClosed()
        cycleLock.withLock {
            val before = DayCycle(settings.get().sportCycle, player.get().sportPosition)
            val after = edit.applyTo(before)
            if (after.cycle != before.cycle) settings.update { it.copy(sportCycle = after.cycle) }
            if (after != before) {
                player.update {
                    it.copy(sportPosition = after.position, lastClosure = it.lastClosure?.edited(edit, before.cycle))
                }
            }
            after != before
        }
    }

    /** Suit chaque étape du cycle d'hier : une séance notée après coup pour hier avancera dans le cycle modifié. */
    private fun DayClosure.edited(edit: CycleEdit, current: SportCycle): DayClosure {
        val steps = stepsNow.ifEmpty { settings.sportCycle.steps.indices.toList() }
        return copy(stepsNow = steps.map { edit.applyTo(DayCycle(current, it)).position })
    }

    /** Tant que la veille n'est pas clôturée, le cycle en est encore à l'étape d'hier. */
    private suspend fun ensureYesterdayClosed() {
        if (days.getDay(clock.today()) == null) refreshDay()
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
