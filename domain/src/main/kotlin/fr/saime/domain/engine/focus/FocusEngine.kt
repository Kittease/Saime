package fr.saime.domain.engine.focus

import fr.saime.domain.model.FocusOutcome
import fr.saime.domain.model.FocusSegment
import fr.saime.domain.model.FocusSegmentKind
import fr.saime.domain.model.FocusSession
import fr.saime.domain.model.FocusSettings
import fr.saime.domain.model.FocusStep
import fr.saime.domain.model.FocusTimer
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/** Un geste de l'utilisateur sur le minuteur. */
enum class FocusAction {
    /** Commence un cycle, ou le segment qui attend. */
    START,
    PAUSE,
    RESUME,

    /** Abandonne le segment en cours et commence le suivant tout de suite, quels que soient les réglages. */
    SKIP,

    /** Abandonne le segment en cours et le cycle. */
    STOP,
}

/** Un segment allé jusqu'au bout. */
data class EndedSegment(val segment: FocusSegment, val endedAt: Instant)

/** Ce que devient le minuteur. */
data class FocusChange(
    val timer: FocusTimer,
    /** Les segments dont le temps vient de s'écouler, dans l'ordre : de quoi sonner. */
    val ended: List<EndedSegment> = emptyList(),
    /** Les focus finis ou abandonnés, à ajouter au journal. */
    val sessions: List<FocusSession> = emptyList(),
)

/**
 * Le minuteur Pomodoro (conception §10).
 *
 * Rien ne tourne : le temps restant est l'écart entre maintenant et l'heure de fin enregistrée. Le minuteur reste donc
 * juste si l'application est tuée ou si le téléphone redémarre, à condition de passer par [settle] avant de s'y fier.
 */
object FocusEngine {
    private val FIRST = FocusStep(FocusSegmentKind.FOCUS, focusNumber = 1)

    /**
     * Le minuteur mis à l'heure : chaque segment dont l'heure de fin est passée se termine à cette heure-là, et le
     * suivant s'enchaîne ou attend, selon les réglages.
     *
     * Le rattrapage s'arrête au plus tard après une pause longue : un téléphone resté éteint une nuit ne remplit pas le
     * journal de focus que personne n'a faits.
     */
    fun settle(timer: FocusTimer, settings: FocusSettings, now: Instant, zone: ZoneId): FocusChange {
        var current = timer
        val ended = mutableListOf<EndedSegment>()
        while (current is FocusTimer.Running && current.endsAt <= now) {
            val end = EndedSegment(current.segment, current.endsAt)
            ended += end
            val next = stepAfter(end.segment.step, settings)
            val chained = begin(next, settings, at = end.endedAt, zone)
            val cycleOver = end.segment.step.kind == FocusSegmentKind.LONG_BREAK
            current = when {
                !settings.chains(next) -> FocusTimer.Waiting(next)
                cycleOver && chained.endsAt <= now -> FocusTimer.Waiting(next)
                else -> chained
            }
        }
        val sessions = ended.map { it.segment }.filter { it.isFocus }.map { it.toSession(it.plannedSeconds, FocusOutcome.COMPLETED) }
        return FocusChange(current.notLongerThanPlanned(now), ended, sessions)
    }

    /** L'effet d'un geste, après [settle]. Un geste qui n'a pas de sens dans l'état du minuteur ne change rien. */
    fun apply(
        action: FocusAction,
        timer: FocusTimer,
        settings: FocusSettings,
        now: Instant,
        zone: ZoneId,
    ): FocusChange {
        val settled = settle(timer, settings, now, zone)
        // Le segment à passer vient de finir de lui-même : passer aussi le suivant irait plus loin que demandé.
        if (action == FocusAction.SKIP && settled.ended.isNotEmpty()) return settled
        val before = settled.timer
        val after = when (action) {
            FocusAction.START -> when (before) {
                FocusTimer.Idle -> begin(FIRST, settings, now, zone)
                is FocusTimer.Waiting -> begin(before.next, settings, now, zone)
                else -> before
            }
            FocusAction.PAUSE -> when (before) {
                is FocusTimer.Running ->
                    FocusTimer.Paused(before.segment, Duration.between(now, before.endsAt).toMillis())
                else -> before
            }
            FocusAction.RESUME -> when (before) {
                is FocusTimer.Paused -> FocusTimer.Running(before.segment, now.plusMillis(before.remainingMillis))
                else -> before
            }
            FocusAction.SKIP -> before.step?.let { begin(stepAfter(it, settings), settings, now, zone) } ?: before
            FocusAction.STOP -> FocusTimer.Idle
        }
        val abandoned = if (action == FocusAction.SKIP || action == FocusAction.STOP) before.abandonedFocus(now) else null
        return settled.copy(timer = after, sessions = settled.sessions + listOfNotNull(abandoned))
    }

    /** Ce qu'un écran montre à cet instant ; juste même si personne n'a encore enregistré la fin d'un segment. */
    fun status(timer: FocusTimer, settings: FocusSettings, now: Instant, zone: ZoneId): FocusStatus {
        val current = settle(timer, settings, now, zone).timer
        val planned = when (current) {
            is FocusTimer.Running -> current.segment.planned
            is FocusTimer.Paused -> current.segment.planned
            is FocusTimer.Waiting -> settings.durationOf(current.next.kind)
            FocusTimer.Idle -> settings.durationOf(FIRST.kind)
        }
        return FocusStatus(
            phase = when (current) {
                FocusTimer.Idle -> FocusPhase.IDLE
                is FocusTimer.Waiting -> FocusPhase.WAITING
                is FocusTimer.Running -> FocusPhase.RUNNING
                is FocusTimer.Paused -> FocusPhase.PAUSED
            },
            step = current.step,
            // Un cycle raccourci en cours de route ne donne pas « focus 3 sur 2 ».
            cycleLength = maxOf(settings.bounded().focusesPerCycle, current.step?.focusNumber ?: 1),
            planned = planned,
            remaining = current.remaining(now) ?: planned,
            endsAt = (current as? FocusTimer.Running)?.endsAt,
        )
    }

    private fun begin(step: FocusStep, settings: FocusSettings, at: Instant, zone: ZoneId): FocusTimer.Running {
        val planned = settings.durationOf(step.kind)
        val segment = FocusSegment(step, planned.toSeconds().toInt(), startedAt = at, date = at.atZone(zone).toLocalDate())
        return FocusTimer.Running(segment, endsAt = at + planned)
    }

    private fun stepAfter(step: FocusStep, settings: FocusSettings): FocusStep = when (step.kind) {
        FocusSegmentKind.FOCUS -> {
            val cycleDone = step.focusNumber >= settings.bounded().focusesPerCycle
            step.copy(kind = if (cycleDone) FocusSegmentKind.LONG_BREAK else FocusSegmentKind.SHORT_BREAK)
        }
        FocusSegmentKind.SHORT_BREAK -> FocusStep(FocusSegmentKind.FOCUS, step.focusNumber + 1)
        FocusSegmentKind.LONG_BREAK -> FIRST
    }

    private fun FocusSettings.chains(next: FocusStep) =
        if (next.kind == FocusSegmentKind.FOCUS) autoStartFocus else autoStartBreak

    private fun FocusSettings.durationOf(kind: FocusSegmentKind): Duration = with(bounded()) {
        val minutes = when (kind) {
            FocusSegmentKind.FOCUS -> focusMinutes
            FocusSegmentKind.SHORT_BREAK -> shortBreakMinutes
            FocusSegmentKind.LONG_BREAK -> longBreakMinutes
        }
        Duration.ofMinutes(minutes.toLong())
    }

    /**
     * L'heure du téléphone a reculé : la fin enregistrée est plus loin que le segment n'est long. Il repart alors, au
     * pire, pour toute sa durée, au lieu de rester bloqué jusqu'à l'heure d'avant.
     */
    private fun FocusTimer.notLongerThanPlanned(now: Instant): FocusTimer =
        if (this is FocusTimer.Running) copy(endsAt = minOf(endsAt, now + segment.planned)) else this

    private fun FocusTimer.abandonedFocus(now: Instant): FocusSession? {
        val segment = segment?.takeIf { it.isFocus } ?: return null
        val done = segment.planned - (remaining(now) ?: return null)
        return segment.toSession(done.toSeconds().toInt(), FocusOutcome.ABANDONED)
    }

    private fun FocusSegment.toSession(doneSeconds: Int, outcome: FocusOutcome) =
        FocusSession(date, startedAt, plannedSeconds, doneSeconds, outcome)

    private val FocusSegment.isFocus get() = step.kind == FocusSegmentKind.FOCUS
    private val FocusSegment.planned: Duration get() = Duration.ofSeconds(plannedSeconds.toLong())

    private val FocusTimer.segment: FocusSegment?
        get() = when (this) {
            is FocusTimer.Running -> segment
            is FocusTimer.Paused -> segment
            is FocusTimer.Waiting, FocusTimer.Idle -> null
        }

    private val FocusTimer.step: FocusStep?
        get() = if (this is FocusTimer.Waiting) next else segment?.step

    private fun FocusTimer.remaining(now: Instant): Duration? = when (this) {
        is FocusTimer.Running -> Duration.between(now, endsAt)
        is FocusTimer.Paused -> Duration.ofMillis(remainingMillis)
        is FocusTimer.Waiting, FocusTimer.Idle -> null
    }
}
