package fr.saime.domain.engine.notif

import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalStatus
import fr.saime.domain.model.NotificationKind
import fr.saime.domain.model.NotificationLogEntry
import fr.saime.domain.model.ProgressDetail
import fr.saime.domain.model.SportStepType
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Duration
import java.time.LocalTime
import kotlin.math.pow

private const val RECENCY_HALF_LIFE_DAYS = 15.0
private val ACTION_WINDOW: Duration = Duration.ofHours(2)

/** Une variante tout juste utilisée reste possible s'il n'y a rien d'autre. */
private const val MIN_FRESHNESS = 0.01

/** Remplit et choisit les textes de [NotificationTexts]. */
internal class NotificationComposer(private val input: PlannerInput) {
    private val settings = input.settings
    private val rescuePath = input.rescuePath()
    private val values = values()

    fun compose(kind: NotificationKind, variantId: String? = null): PlannedNotification? {
        val candidates = candidates(kind)
        val text = candidates.find { it.id == variantId } ?: pick(kind, candidates) ?: return null
        return PlannedNotification(
            kind = kind,
            variant = text.id,
            title = text.title.filled(),
            text = text.body.filled(),
            actions = actions(kind),
            channel = channel(kind),
        )
    }

    /** Variantes dont toutes les valeurs sont connues. */
    fun candidates(kind: NotificationKind): List<NotificationText> =
        NotificationTexts.all.filter { it.kind == kind && values.keys.containsAll(it.placeholders) }

    /** Chance relative de la variante : efficacité passée, fraîcheur et ton du moment. */
    fun weight(text: NotificationText): Double {
        val uses = input.log.filter { it.variant == text.id }
        val efficacy = (uses.count { it.madeAct() } + 1.0) / (uses.size + 2.0)
        return efficacy * freshness(uses) * toneFactor(text.tone)
    }

    private fun pick(kind: NotificationKind, candidates: List<NotificationText>): NotificationText? {
        if (candidates.isEmpty()) return null
        val weights = candidates.map(::weight)
        var draw = seededRandom(kind, input.date, salt = "text").nextDouble() * weights.sum()
        val index = weights.indexOfFirst { weight ->
            draw -= weight
            draw < 0
        }
        return candidates.getOrElse(index) { candidates.last() }
    }

    private fun NotificationLogEntry.madeAct(): Boolean = actedAt?.let { it <= sentAt + ACTION_WINDOW } ?: false

    /** 1 si jamais utilisée ; la pénalité de la dernière utilisation diminue de moitié tous les 15 jours. */
    private fun freshness(uses: List<NotificationLogEntry>): Double {
        val last = uses.maxOfOrNull { it.sentAt } ?: return 1.0
        val days = Duration.between(last, input.now).toMinutes().coerceAtLeast(0) / (24 * 60.0)
        return (1 - 0.5.pow(days / RECENCY_HALF_LIFE_DAYS)).coerceAtLeast(MIN_FRESHNESS)
    }

    /** Encourager le matin, insister ensuite, culpabiliser d'autant plus que la série est longue. */
    private fun toneFactor(tone: NotificationTone): Double {
        val morning = input.now.atZone(input.zone).toLocalTime() < LocalTime.NOON
        return when (tone) {
            NotificationTone.ENCOURAGING -> if (morning) 1.0 else 0.5
            NotificationTone.INSISTENT -> if (morning) 0.5 else 1.0
            NotificationTone.GUILT_TRIP -> 0.5 + input.streak.current.coerceIn(0, 30) / 10.0
        }
    }

    private fun actions(kind: NotificationKind): List<NotificationAction> = when (kind) {
        NotificationKind.ANCHOR_READING -> listOf(NotificationAction.ADD_CHAPTER)
        NotificationKind.ANCHOR_SPORT -> listOf(NotificationAction.LOG_WORKOUT)
        NotificationKind.BEHIND_WATER -> listOf(NotificationAction.ADD_GLASS)
        NotificationKind.STREAK_SAVER -> rescuePath.orEmpty().mapNotNull {
            when (it.goal) {
                GoalId.WATER -> NotificationAction.ADD_GLASS
                GoalId.READING -> NotificationAction.ADD_CHAPTER
                GoalId.SPORT -> NotificationAction.LOG_WORKOUT
                else -> null
            }
        }
        else -> emptyList()
    }

    private fun channel(kind: NotificationKind): NotificationChannelId = when (kind) {
        NotificationKind.STREAK_SAVER -> NotificationChannelId.STREAK
        NotificationKind.WEEKLY_RECAP -> NotificationChannelId.RECAP
        else -> NotificationChannelId.REMINDERS
    }

    private fun String.filled(): String = PLACEHOLDER.replace(this) { values.getValue(it.groupValues[1]) }

    /** Valeurs des marqueurs ; une valeur absente écarte les variantes qui la citent. */
    private fun values(): Map<String, String> = buildMap {
        put("brief", brief())
        put("bedtime", clockTime(settings.targets.bedtime))
        settings.firstName.trim().takeIf { it.isNotEmpty() }?.let { put("name", it) }
        input.streak.current.takeIf { it > 0 }?.let { put("streak", count(it, "jour")) }

        input.goal(GoalId.READING)?.let { put("chapters", count(it.unitsLeft(), "chapitre")) }
        settings.currentBook.trim().takeIf { it.isNotEmpty() }?.let { put("book", it) }
        dueSession()?.let { put("session", it) }
        input.goal(GoalId.WATER)?.let {
            put("glasses", count(it.glassesLeft(settings), "verre"))
            put("water", litres(it.value))
            put("waterTarget", litres(it.target))
        }
        input.goal(GoalId.STEPS)?.let {
            put("steps", "${grouped(it.value.toInt())} pas")
            put("stepsLeft", "${grouped(it.unitsLeft())} pas")
            put("stepsTarget", grouped(it.target.toInt()))
        }

        rescuePath?.map(::describe)?.let {
            put("path", enumeration(it))
            put("sum", it.joinToString(" + "))
        }
        if (input.freezeCovers()) put("freezes", count(input.streak.freezesInStock, "gel"))
    }

    /** Nuit passée, séance du jour, série, coffre à ouvrir : ce qui est connu, une phrase chacun. */
    private fun brief(): String {
        val night = input.goal(GoalId.SLEEP_DURATION)?.takeIf { it.status != GoalStatus.UNKNOWN }
            ?.let { "Nuit de ${duration(it.value.toInt())}." }
        val sport = when (dueStep()) {
            SportStepType.REST -> "Côté sport, repos."
            null -> null
            else -> "Au programme : ${dueSession()}."
        }
        val streak = input.streak.current.takeIf { it > 0 }?.let { "Série en cours : ${count(it, "jour")}." }
        val chest = input.player.chests.any { it.openedOn == null && it.availableOn <= input.date }
        val facts = listOfNotNull(night, sport, streak, "Un coffre t'attend.".takeIf { chest })
        return facts.ifEmpty { listOf("Il me faut ${count(input.today.threshold, "objectif")} pour valider la journée.") }
            .joinToString(" ")
    }

    private fun dueStep(): SportStepType? = input.goal(GoalId.SPORT)?.detail?.get(ProgressDetail.DUE_STEP)
        ?.let { name -> SportStepType.entries.find { it.name == name } }

    private fun dueSession(): String? = when (dueStep()) {
        SportStepType.CARDIO -> "cardio"
        SportStepType.STRENGTH -> "renfo"
        SportStepType.REST, null -> null
    }

    private fun describe(step: RescueStep): String = when (step.goal) {
        GoalId.WATER -> count(step.amount, "verre")
        GoalId.READING -> count(step.amount, "chapitre")
        GoalId.SPORT -> "1 séance" + dueSession()?.let { " de $it" }.orEmpty()
        else -> "${grouped(step.amount)} pas"
    }
}

private fun count(amount: Int, noun: String): String = "$amount $noun" + if (amount >= 2) "s" else ""

private fun enumeration(items: List<String>): String =
    if (items.size < 2) items.joinToString() else items.dropLast(1).joinToString(", ") + " et " + items.last()

/** `10 000`, avec l'espace fine insécable du français. */
private fun grouped(number: Int): String =
    number.toString().reversed().chunked(3).joinToString("\u202F").reversed()

private fun litres(millilitres: Double): String {
    val litres = BigDecimal.valueOf(millilitres / 1000).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros()
    return litres.toPlainString().replace('.', ',') + " L"
}

private fun clockTime(time: LocalTime): String =
    if (time.minute == 0) "${time.hour} h" else "${time.hour} h ${time.minute.toString().padStart(2, '0')}"

private fun duration(minutes: Int): String = clockTime(LocalTime.ofSecondOfDay(minutes.mod(24 * 60) * 60L))
