package fr.saime.domain.engine.focus

import java.time.Duration
import java.time.Instant

/**
 * Au-delà, sonner n'aurait plus de sens : l'utilisateur est passé à autre chose. En deçà, une alarme retardée par le
 * téléphone sonne quand même.
 */
private val WORTH_ANNOUNCING: Duration = Duration.ofMinutes(30)

/** La fin de segment à annoncer : la dernière, si elle est récente. Plusieurs fins rattrapées ne sonnent qu'une fois. */
fun FocusChange.endToAnnounce(now: Instant): EndedSegment? =
    ended.lastOrNull()?.takeIf { Duration.between(it.endedAt, now) <= WORTH_ANNOUNCING }
