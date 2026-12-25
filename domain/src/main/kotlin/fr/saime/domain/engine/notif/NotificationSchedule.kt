package fr.saime.domain.engine.notif

import fr.saime.domain.model.Entry
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.NotificationKind
import fr.saime.domain.model.Settings
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import kotlin.random.Random

internal const val MAX_JITTER_MINUTES = 10

/** En dessous, une médiane ne dit rien d'une habitude : on garde l'heure par défaut. */
private const val MIN_ANCHOR_DAYS = 3
private const val ANCHOR_DAYS = 7
private const val ANCHOR_LEAD_MINUTES = 30L
private val DEFAULT_READING_TIME = LocalTime.of(21, 15)
private val DEFAULT_SPORT_TIME = LocalTime.of(18, 0)

private const val BRIEF_DELAY_MINUTES = 45L
private const val WIND_DOWN_LEAD_MINUTES = 45L

private const val REDUCED_AFTER_DAYS = 3
private const val WITHDRAWN_AFTER_DAYS = 7

/** Marge gardée avant le silence quand il oblige à avancer un créneau. */
private const val BEFORE_QUIET_MINUTES = 10L

/** Moment où une notification peut partir : dès [start], et jusqu'à [end] si l'heure exacte a été manquée. */
internal data class Slot(val kind: NotificationKind, val start: Instant, val end: Instant)

/** Les créneaux de chaque journée : heures, silence, pause et retrait (conception §6.1, §6.2 et §6.4). */
internal class NotificationSchedule(private val input: PlannerInput) {
    private val settings = input.settings
    private val zone = input.zone

    /** Créneaux possibles ce jour-là, envoyés ou non, sans regarder l'état des objectifs. */
    fun slots(date: LocalDate): List<Slot> = kindsOn(date)
        .filter { it !in settings.notifications.disabledKinds }
        .filter { kind -> kind.goal?.let { it in settings.enabledGoals } ?: true }
        .map { slot(it, date) }

    /** Première occasion d'envoyer, silence compris ; `null` si le créneau y tombe en entier. */
    fun opensAt(slot: Slot): Instant? {
        if (!isQuiet(slot.start)) return slot.start
        val wake = slot.start.atZone(zone).toLocalDate().at(settings.wakeTime)
        return wake.takeIf { it > slot.start && it < slot.end }
    }

    fun isQuiet(at: Instant): Boolean = isQuiet(at.atZone(zone).toLocalTime())

    private fun isQuiet(time: LocalTime): Boolean {
        val start = settings.notifications.quietStart
        val end = settings.wakeTime
        return if (start <= end) time >= start && time < end else time >= start || time < end
    }

    private fun kindsOn(date: LocalDate): List<NotificationKind> {
        if (!settings.onboardingDone || settings.pause?.contains(date) == true) return emptyList()
        val inactiveDays = ChronoUnit.DAYS.between(lastInteractionDate(date), date)
        return when {
            inactiveDays >= WITHDRAWN_AFTER_DAYS -> withdrawnKinds(date)
            inactiveDays >= REDUCED_AFTER_DAYS -> listOf(NotificationKind.STREAK_SAVER)
            else -> NotificationKind.entries.filter {
                when (it) {
                    NotificationKind.FAREWELL, NotificationKind.FRESH_START -> false
                    NotificationKind.WEEKLY_RECAP -> date.dayOfWeek == DayOfWeek.SUNDAY
                    else -> true
                }
            }
        }
    }

    /** L'adieu une fois, puis un seul message par semaine, le lundi, tant que l'utilisateur ne revient pas. */
    private fun withdrawnKinds(date: LocalDate): List<NotificationKind> {
        val lastInteraction = lastInteractionDate(date)
        val withdrawnOn = if (NotificationKind.FAREWELL in settings.notifications.disabledKinds) {
            lastInteraction.plusDays(WITHDRAWN_AFTER_DAYS.toLong())
        } else {
            input.log.filter { it.kind == NotificationKind.FAREWELL }
                .map { it.sentAt.localDate() }
                .filter { it > lastInteraction }
                .minOrNull()
        }
        return when {
            withdrawnOn == null || date == withdrawnOn -> listOf(NotificationKind.FAREWELL)
            date.dayOfWeek == DayOfWeek.MONDAY -> listOf(NotificationKind.FRESH_START)
            else -> emptyList()
        }
    }

    /**
     * Dernier signe de vie connu à [date]. Une pause terminée repart de zéro : le silence y était voulu. Sans aucune
     * interaction, on compte depuis le premier jour suivi.
     */
    private fun lastInteractionDate(date: LocalDate): LocalDate {
        val interactions = input.log.flatMap { listOfNotNull(it.openedAt, it.actedAt) } +
            listOfNotNull(input.player.lastOpenedAt)
        val last = interactions.maxOrNull()?.localDate()
            ?: settings.startDate
            ?: input.log.minOfOrNull { it.sentAt }?.localDate()
            ?: input.now.localDate()
        val pauseEnd = settings.pause?.until?.plusDays(1)?.takeIf { it <= date }
        return if (pauseEnd != null) maxOf(last, pauseEnd) else last
    }

    private fun slot(kind: NotificationKind, date: LocalDate): Slot {
        val wake = date.at(settings.wakeTime)
        return when (kind) {
            NotificationKind.MORNING_BRIEF -> {
                val latest = wake + Duration.ofMinutes(BRIEF_DELAY_MINUTES)
                val unlock = input.firstUnlockAt?.takeIf { it in wake..latest }
                Slot(kind, unlock ?: latest, wake + Duration.ofHours(4))
            }
            NotificationKind.ANCHOR_READING -> anchor(kind, GoalId.READING, DEFAULT_READING_TIME, date)
            NotificationKind.ANCHOR_SPORT -> anchor(kind, GoalId.SPORT, DEFAULT_SPORT_TIME, date)
            NotificationKind.BEHIND_WATER -> fixed(kind, date, LocalTime.of(15, 0), Duration.ofMinutes(90))
            NotificationKind.BEHIND_STEPS -> fixed(kind, date, LocalTime.of(17, 0), Duration.ofMinutes(90))
            NotificationKind.STREAK_SAVER -> {
                val time = beforeQuiet(LocalTime.of(21, 0).withJitter(kind, date), maxAdvanceMinutes = 120)
                Slot(kind, date.at(time), date.plusDays(1).atStartOfDay(zone).toInstant())
            }
            NotificationKind.WIND_DOWN -> {
                val ideal = settings.targets.bedtime.minusMinutes(WIND_DOWN_LEAD_MINUTES)
                val start = date.at(beforeQuiet(ideal, maxAdvanceMinutes = 30))
                Slot(kind, start, start + Duration.ofMinutes(WIND_DOWN_LEAD_MINUTES))
            }
            NotificationKind.WEEKLY_RECAP -> fixed(kind, date, LocalTime.of(19, 0), Duration.ofHours(3))
            NotificationKind.FRESH_START -> fixed(kind, date, LocalTime.of(9, 0), Duration.ofHours(12))
            NotificationKind.FAREWELL ->
                Slot(kind, wake + Duration.ofMinutes(BRIEF_DELAY_MINUTES), wake + Duration.ofHours(12))
        }
    }

    private fun fixed(kind: NotificationKind, date: LocalDate, time: LocalTime, lasting: Duration): Slot {
        val start = date.at(time.withJitter(kind, date))
        return Slot(kind, start, start + lasting)
    }

    /** Utile jusqu'à une heure après l'heure habituelle. */
    private fun anchor(kind: NotificationKind, goal: GoalId, default: LocalTime, date: LocalDate): Slot {
        val start = date.at((habitualTime(goal, date) ?: default).minusMinutes(ANCHOR_LEAD_MINUTES))
        return Slot(kind, start, start + Duration.ofMinutes(90))
    }

    /** Médiane, sur les 7 jours d'avant [date], de l'heure de la première entrée du jour. */
    private fun habitualTime(goal: GoalId, date: LocalDate): LocalTime? {
        val minutes = input.recentEntries
            // Une saisie rattrapée le lendemain ne dit pas quand la chose a été faite.
            .filter { it.goal == goal && it.at.localDate() == it.date }
            .filter { it.date < date && it.date >= date.minusDays(ANCHOR_DAYS.toLong()) }
            .groupBy(Entry::date) { it.at.atZone(zone).toLocalTime().toSecondOfDay() / 60 }
            .map { (_, times) -> times.min() }
            .sorted()
        if (minutes.size < MIN_ANCHOR_DAYS) return null
        val median = (minutes[(minutes.size - 1) / 2] + minutes[minutes.size / 2]) / 2
        return LocalTime.ofSecondOfDay(median * 60L)
    }

    /**
     * Avance un créneau du soir qui tomberait dans le silence, sans quoi il ne partirait jamais. Au-delà de
     * [maxAdvanceMinutes], il arriverait trop tôt pour servir : le silence l'emporte.
     */
    private fun beforeQuiet(time: LocalTime, maxAdvanceMinutes: Int): LocalTime {
        val quietStart = settings.notifications.quietStart
        val advance = (time.toSecondOfDay() - quietStart.toSecondOfDay()).mod(24 * 60 * 60) / 60
        return if (isQuiet(time) && advance <= maxAdvanceMinutes) quietStart.minusMinutes(BEFORE_QUIET_MINUTES) else time
    }

    private fun LocalDate.at(time: LocalTime): Instant = atTime(time).atZone(zone).toInstant()

    private fun Instant.localDate(): LocalDate = atZone(zone).toLocalDate()
}

/** Objectif sans lequel la notification n'a pas lieu d'être ; `null` si elle n'en vise aucun. */
val NotificationKind.goal: GoalId?
    get() = when (this) {
        NotificationKind.ANCHOR_READING -> GoalId.READING
        NotificationKind.ANCHOR_SPORT -> GoalId.SPORT
        NotificationKind.BEHIND_WATER -> GoalId.WATER
        NotificationKind.BEHIND_STEPS -> GoalId.STEPS
        NotificationKind.WIND_DOWN -> GoalId.BEDTIME
        else -> null
    }

/** Décalage du créneau ce jour-là, entre -10 et +10 min : toujours le même pour une date donnée. */
internal fun jitterMinutes(kind: NotificationKind, date: LocalDate): Int =
    seededRandom(kind, date, salt = "jitter").nextInt(-MAX_JITTER_MINUTES, MAX_JITTER_MINUTES + 1)

private fun LocalTime.withJitter(kind: NotificationKind, date: LocalDate): LocalTime =
    plusMinutes(jitterMinutes(kind, date).toLong())

internal fun seededRandom(kind: NotificationKind, date: LocalDate, salt: String): Random =
    Random("$salt:${kind.name}:$date".hashCode())
