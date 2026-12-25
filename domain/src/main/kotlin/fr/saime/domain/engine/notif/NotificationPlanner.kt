package fr.saime.domain.engine.notif

import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalProgress
import fr.saime.domain.model.GoalStatus
import fr.saime.domain.model.NotificationKind
import fr.saime.domain.model.NotificationLogEntry
import java.time.Duration
import java.time.Instant

private const val HALF = 0.5

/** Évite les rafales quand plusieurs créneaux manqués se rattrapent d'un coup. */
private val MIN_GAP: Duration = Duration.ofMinutes(15)

/** Assez pour trouver le lundi qui suit un retrait complet. */
private const val LOOKAHEAD_DAYS = 14L

/**
 * Décide quelle notification envoyer, et quand (conception §6). Ne programme et n'envoie rien.
 *
 * À consulter à [NotificationPlan.nextCheckAt] et après chaque rafraîchissement : un créneau reste ouvert un
 * moment, si bien qu'une alarme en retard ou un objectif qui change ne font rien perdre.
 */
object NotificationPlanner {

    fun plan(input: PlannerInput): NotificationPlan {
        val notification = notificationDue(input)
        val after = if (notification == null) input else input.withSent(notification)
        return NotificationPlan(notification, nextCheckAt(after))
    }

    /**
     * Texte et boutons d'une notification de ce type dans l'état actuel, sans regarder l'heure ni le budget.
     * [variant] impose une variante, pour mettre à jour sur place une notification déjà affichée ; elle est ignorée
     * si elle ne convient plus. `null` s'il n'y a rien à dire (`STREAK_SAVER` sans rien à sauver).
     */
    fun compose(kind: NotificationKind, input: PlannerInput, variant: String? = null): PlannedNotification? =
        NotificationComposer(input).compose(kind, variant)

    /** Faux quand la notification n'a plus d'objet (objectif atteint entre-temps) : elle est alors à retirer. */
    fun isRelevant(kind: NotificationKind, input: PlannerInput): Boolean = when (kind) {
        NotificationKind.ANCHOR_READING -> input.goal(GoalId.READING).isPending
        NotificationKind.ANCHOR_SPORT -> input.goal(GoalId.SPORT).isPending
        NotificationKind.BEHIND_WATER -> input.goal(GoalId.WATER).isBehind
        NotificationKind.BEHIND_STEPS ->
            input.goal(GoalId.STEPS).isBehind && NotificationKind.BEHIND_WATER !in input.sentToday.map { it.kind }
        NotificationKind.STREAK_SAVER -> input.rescuePath() != null || input.freezeCovers()
        NotificationKind.WIND_DOWN -> GoalId.BEDTIME in input.settings.enabledGoals
        NotificationKind.MORNING_BRIEF,
        NotificationKind.WEEKLY_RECAP,
        NotificationKind.FRESH_START,
        NotificationKind.FAREWELL,
        -> true
    }

    /**
     * Les créneaux d'une journée où tout resterait à faire, dans l'ordre, une fois le budget et les priorités
     * appliqués : l'aperçu de la journée type des réglages.
     */
    fun typicalDay(input: PlannerInput): List<PlannedSlot> {
        val schedule = NotificationSchedule(input)
        return schedule.slots(input.date)
            .let { slots ->
                val water = slots.any { it.kind == NotificationKind.BEHIND_WATER }
                slots.filterNot { water && it.kind == NotificationKind.BEHIND_STEPS }
            }
            .mapNotNull { slot -> schedule.opensAt(slot)?.let { PlannedSlot(slot.kind, it) } }
            .sortedWith(compareBy({ it.kind.rank }, { it.at }))
            .take(input.settings.notifications.intensity.dailyBudget)
            .sortedBy { it.at }
    }

    private fun notificationDue(input: PlannerInput): PlannedNotification? {
        val schedule = NotificationSchedule(input)
        if (schedule.isQuiet(input.now)) return null
        val waiting = schedule.waiting(input)
        val remaining = input.budget() - input.sentToday.size
        val due = waiting
            .filter { input.now >= it.start }
            .filter { it.kind.ignoresGap || input.now >= input.gapEnd() }
            .sortedWith(compareBy({ it.kind.rank }, { it.start }))
            .firstOrNull { slot ->
                val reserved = waiting.count { it.kind.rank < slot.kind.rank && schedule.opensAt(it) != null }
                remaining > reserved
            }
        return due?.let { compose(it.kind, input) }
    }

    /** Créneaux du jour pas encore passés, pas encore envoyés, et qui ont une raison de partir. */
    private fun NotificationSchedule.waiting(input: PlannerInput): List<Slot> {
        val sent = input.sentToday.map { it.kind }
        return slots(input.date).filter { it.kind !in sent && input.now < it.end && isRelevant(it.kind, input) }
    }

    /**
     * Prochaine ouverture de créneau, que sa condition soit remplie ou non : elle peut le devenir d'ici là. S'y
     * ajoute la fin de l'écart minimal, quand il retient une notification.
     */
    private fun nextCheckAt(input: PlannerInput): Instant? {
        val schedule = NotificationSchedule(input)
        val sent = input.sentToday.map { it.kind }
        val afterGap = input.gapEnd().takeIf { end ->
            end > input.now && !schedule.isQuiet(end) &&
                schedule.waiting(input).any { input.now >= it.start && end < it.end }
        }
        return (0..LOOKAHEAD_DAYS).firstNotNullOfOrNull { offset ->
            val openings = schedule.slots(input.date.plusDays(offset))
                .filter { offset > 0 || it.kind !in sent }
                .mapNotNull(schedule::opensAt)
                .filter { it > input.now }
            (openings + listOfNotNull(afterGap)).minOrNull()
        }
    }

    /**
     * Une de plus un jour où la série est en danger. L'avoir sauvée grâce à `STREAK_SAVER` ne reprend pas cette
     * place : le rappel du coucher doit encore pouvoir partir.
     */
    private fun PlannerInput.budget(): Int {
        val savedTonight = today.validated && streak.current > 1 &&
            sentToday.any { it.kind == NotificationKind.STREAK_SAVER }
        return settings.notifications.intensity.dailyBudget + if (streak.atRisk || savedTonight) 1 else 0
    }

    private fun PlannerInput.gapEnd(): Instant =
        log.map { it.sentAt }.filter { it <= now }.maxOrNull()?.plus(MIN_GAP) ?: Instant.MIN

    private fun PlannerInput.withSent(notification: PlannedNotification) =
        copy(log = log + NotificationLogEntry(kind = notification.kind, variant = notification.variant, sentAt = now))

    private val GoalProgress?.isPending: Boolean get() = this?.status == GoalStatus.PENDING

    private val GoalProgress?.isBehind: Boolean get() = this != null && isPending && value < target * HALF
}

/** Du plus au moins important. Le bilan passe avant le brief : il n'a qu'une occasion par semaine. */
private val NotificationKind.rank: Int
    get() = when (this) {
        NotificationKind.FAREWELL, NotificationKind.FRESH_START -> 0
        NotificationKind.STREAK_SAVER -> 1
        NotificationKind.WIND_DOWN -> 2
        NotificationKind.WEEKLY_RECAP -> 3
        NotificationKind.MORNING_BRIEF -> 4
        NotificationKind.ANCHOR_READING, NotificationKind.ANCHOR_SPORT -> 5
        NotificationKind.BEHIND_WATER, NotificationKind.BEHIND_STEPS -> 6
    }

/** L'heure du coucher n'attend pas. */
private val NotificationKind.ignoresGap: Boolean get() = this == NotificationKind.WIND_DOWN
