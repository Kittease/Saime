package fr.saime.domain.engine.focus

import fr.saime.domain.model.FocusOutcome
import fr.saime.domain.model.FocusSegmentKind
import fr.saime.domain.model.FocusSession
import fr.saime.domain.model.FocusSettings
import fr.saime.domain.model.FocusStep
import java.time.Duration
import java.time.Instant
import java.util.Locale

enum class FocusPhase {
    /** Rien en cours. */
    IDLE,

    /** Un segment est prêt, l'utilisateur doit le démarrer. */
    WAITING,
    RUNNING,
    PAUSED,
}

/** Le minuteur à un instant donné, prêt à afficher. */
data class FocusStatus(
    val phase: FocusPhase,
    /** Le segment en cours, ou celui qui attend ; `null` quand rien n'est en cours. */
    val step: FocusStep?,
    /** Le nombre de focus du cycle : « focus 2 sur 4 ». */
    val cycleLength: Int,
    /** La durée du segment ; quand rien n'est en cours, celle du focus que le départ lancerait. */
    val planned: Duration,
    /** Toute la durée si le segment n'a pas commencé. */
    val remaining: Duration,
    /** L'heure de fin, pour poser une alarme ; `null` si rien ne tourne. */
    val endsAt: Instant?,
) {
    /** Part du segment déjà passée, de 0 à 1. */
    val elapsedPart: Float
        get() = if (planned.isZero) 0f else (1f - remaining.toMillis().toFloat() / planned.toMillis()).coerceIn(0f, 1f)

    /** « 24:59 », « 90:00 » : zéro ne s'affiche qu'une fois le segment fini. */
    val countdown: String
        get() = shownSeconds.let { "%02d:%02d".format(Locale.ROOT, it / SECONDS_PER_MINUTE, it % SECONDS_PER_MINUTE) }

    /** Les secondes restantes, la seconde entamée comprise. */
    val shownSeconds: Long get() = (remaining.toMillis() + MILLIS_PER_SECOND - 1) / MILLIS_PER_SECOND

    /** Un focus a commencé et n'est pas fini, suspendu ou non : c'est la vue en plein écran. */
    val inFocus: Boolean
        get() = step?.kind == FocusSegmentKind.FOCUS && (phase == FocusPhase.RUNNING || phase == FocusPhase.PAUSED)

    /** Le segment qui vient de finir, quand le suivant attend un geste ; `null` sinon. */
    val justEnded: FocusStep?
        get() = step?.takeIf { phase == FocusPhase.WAITING }?.let {
            when {
                it.kind != FocusSegmentKind.FOCUS -> it.copy(kind = FocusSegmentKind.FOCUS)
                it.focusNumber > 1 -> FocusStep(FocusSegmentKind.SHORT_BREAK, it.focusNumber - 1)
                else -> FocusStep(FocusSegmentKind.LONG_BREAK, cycleLength)
            }
        }

    /** L'écran reste allumé pendant un focus qui tourne, jamais pendant une pause ni une suspension. */
    fun keepsScreenOn(settings: FocusSettings): Boolean =
        settings.keepScreenOn && inFocus && phase == FocusPhase.RUNNING

    private companion object {
        const val SECONDS_PER_MINUTE = 60
        const val MILLIS_PER_SECOND = 1000
    }
}

/** Pour « 3 focus aujourd'hui » : un focus abandonné ne compte pas. */
val List<FocusSession>.completedCount: Int get() = count { it.outcome == FocusOutcome.COMPLETED }
