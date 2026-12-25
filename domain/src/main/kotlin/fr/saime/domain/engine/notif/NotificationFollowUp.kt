package fr.saime.domain.engine.notif

import fr.saime.domain.model.Entry
import fr.saime.domain.model.EntrySource
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.NotificationKind
import fr.saime.domain.model.NotificationLogEntry
import java.time.Duration
import java.time.Instant

internal val ACTION_WINDOW: Duration = Duration.ofHours(2)

/** Ce que deviennent les notifications déjà envoyées. */
object NotificationFollowUp {

    /**
     * Faux quand une notification affichée est à retirer : son objet a disparu, elle parle d'une journée terminée, ou
     * l'utilisateur qu'elle invitait à revenir est revenu.
     */
    fun isRelevant(sent: NotificationLogEntry, input: PlannerInput): Boolean = when (sent.kind) {
        // Le bilan suivant le remplace, sauf quand les rappels se sont tus : il s'en va alors de lui-même.
        NotificationKind.WEEKLY_RECAP -> input.date < sent.sentAt.atZone(input.zone).toLocalDate().plusWeeks(1)
        NotificationKind.FRESH_START, NotificationKind.FAREWELL ->
            input.player.lastOpenedAt.let { it == null || it <= sent.sentAt }
        else -> sent.sentAt.atZone(input.zone).toLocalDate() == input.date &&
            NotificationPlanner.isRelevant(sent.kind, input)
    }

    /**
     * Les notifications de [log] suivies d'un geste dans les 2 heures et pas encore notées comme telles : leur
     * identifiant et l'heure du premier geste. Un bouton de la notification n'est pas le seul moyen d'y répondre :
     * ajouter un verre dans l'application ou depuis un widget compte aussi.
     */
    fun newReactions(log: List<NotificationLogEntry>, entries: List<Entry>): Map<Long, Instant> {
        val gestures = entries.filter { it.source == EntrySource.MANUAL }.sortedBy { it.at }
        return log.filter { it.actedAt == null }.mapNotNull { sent ->
            gestures
                .firstOrNull { it.at > sent.sentAt && it.at <= sent.sentAt + ACTION_WINDOW && sent.kind.asksFor(it.goal) }
                ?.let { sent.id to it.at }
        }.toMap()
    }

    /** Un rappel d'objectif attend un geste pour cet objectif ; les autres, n'importe lequel. */
    private fun NotificationKind.asksFor(goal: GoalId): Boolean = when (this) {
        NotificationKind.ANCHOR_READING -> goal == GoalId.READING
        NotificationKind.ANCHOR_SPORT -> goal == GoalId.SPORT
        NotificationKind.BEHIND_WATER -> goal == GoalId.WATER
        NotificationKind.BEHIND_STEPS -> goal == GoalId.STEPS
        NotificationKind.WIND_DOWN -> goal == GoalId.BEDTIME
        NotificationKind.MORNING_BRIEF,
        NotificationKind.STREAK_SAVER,
        NotificationKind.WEEKLY_RECAP,
        NotificationKind.FRESH_START,
        NotificationKind.FAREWELL,
        -> true
    }
}
