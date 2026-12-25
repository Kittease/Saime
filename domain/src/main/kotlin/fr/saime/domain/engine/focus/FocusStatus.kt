package fr.saime.domain.engine.focus

import fr.saime.domain.model.FocusOutcome
import fr.saime.domain.model.FocusSession
import fr.saime.domain.model.FocusStep
import java.time.Duration
import java.time.Instant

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
)

/** Pour « 3 focus aujourd'hui » : un focus abandonné ne compte pas. */
val List<FocusSession>.completedCount: Int get() = count { it.outcome == FocusOutcome.COMPLETED }
