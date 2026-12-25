package fr.saime.domain.engine.screentime

import fr.saime.domain.engine.day.volumeText
import fr.saime.domain.model.DaySummary
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalProgress
import fr.saime.domain.model.GoalStatus
import java.time.Duration

/** Titre et texte d'une notification de la veille en direct ; [text] est vide s'il n'y a rien à ajouter. */
data class LiveText(val title: String, val text: String = "")

/** Ce que la veille en direct écrit : résumé du jour, compte à rebours et alertes (conception §6.5). */
object LiveWatchTexts {

    /**
     * « Aujourd'hui 3/7 », et dessous « 💧 1,25 L / 2 L · 👟 6 200 » : sur une seule ligne, le titre serait coupé. Un
     * objectif désactivé ou une mesure pas encore reçue n'apparaît pas, plutôt qu'un faux zéro.
     */
    fun summary(today: DaySummary): LiveText {
        if (today.paused) return LiveText("Journée en pause")
        val measures = listOfNotNull(
            today.goal(GoalId.WATER)?.let { "💧 ${water(it)}" },
            today.goal(GoalId.STEPS)?.takeIf { it.status != GoalStatus.UNKNOWN }
                ?.let { "👟 ${grouped(it.value.toInt())}" },
        )
        return LiveText("Aujourd'hui ${today.metCount}/${today.activeCount}", measures.joinToString(" · "))
    }

    /** « Instagram : 6 min restantes ». */
    fun countdown(usage: LiveUsage): LiveText {
        val state = when {
            !usage.exceeded -> usage.minutesLeft().let { "$it min ${if (it > 1) "restantes" else "restante"}" }
            usage.minutesOver() == 0L -> "limite atteinte"
            else -> "limite dépassée de ${usage.minutesOver()} min"
        }
        return LiveText(
            title = "${usage.app.label} : $state",
            text = "${usage.used.toMinutes()} min sur ${usage.app.limitMinutes} aujourd'hui",
        )
    }

    /** @param today la journée rafraîchie : à partir de [LimitAlert.LIMIT], l'objectif y est déjà perdu. */
    fun alert(alert: LimitAlert, usage: LiveUsage, today: DaySummary): LiveText {
        val app = usage.app.label
        val over = usage.minutesOver()
        return when (alert) {
            LimitAlert.TWO_THIRDS -> LiveText(
                title = "$app : plus que ${usage.minutesLeft()} min",
                text = "Garde-les pour plus tard, je veille sur ta limite de ${usage.app.limitMinutes} min.",
            )
            LimitAlert.LIMIT -> LiveText("$app : limite atteinte", lostGoal(today))
            LimitAlert.REMINDER_1 -> LiveText(
                title = "$app : $over min de trop",
                text = "Je suis toujours là, et toi aussi. On referme ?",
            )
            LimitAlert.REMINDER_2 -> LiveText(
                title = "Encore sur $app ?",
                text = "Ça fait $over min de trop. Pose le téléphone, je garde ta place au soleil.",
            )
            LimitAlert.REMINDER_3 -> LiveText(
                title = "$app : $over min de trop",
                text = "C'est la dernière fois que je le dis aujourd'hui. Mes feuilles comptent sur toi.",
            )
        }
    }

    private fun lostGoal(today: DaySummary): String {
        val score = "${today.threshold}/${today.activeCount}"
        val reachable = today.goals.count { it.status != GoalStatus.MISSED }
        return when {
            today.metCount >= today.threshold -> "L'objectif est perdu, mais la journée reste validée."
            reachable >= today.threshold -> "L'objectif est perdu, mais la journée reste gagnable à $score."
            else -> "L'objectif est perdu pour aujourd'hui. On se rattrape demain."
        }
    }

    /** Arrondi vers le haut, pour que le temps passé et le temps restant fassent bien la limite. */
    private fun LiveUsage.minutesLeft(): Long = remaining.plus(ALMOST_A_MINUTE).toMinutes().coerceAtLeast(1)

    private fun LiveUsage.minutesOver(): Long = remaining.negated().toMinutes().coerceAtLeast(0)

    /** Comme sur la carte d'Aujourd'hui : « 75 cL / 2 L », et « 0 / 2 L » tant que rien n'est bu. */
    private fun water(water: GoalProgress): String {
        val drunk = if (water.value > 0) volumeText(water.value) else "0"
        return "$drunk / ${volumeText(water.target)}".replace(' ', '\u00A0')
    }

    private fun DaySummary.goal(goal: GoalId): GoalProgress? = goals.find { it.goal == goal }

    /** `10 000`, avec l'espace fine insécable du français. */
    private fun grouped(number: Int): String =
        number.toString().reversed().chunked(3).joinToString("\u202F").reversed()

    private val ALMOST_A_MINUTE: Duration = Duration.ofMinutes(1).minusNanos(1)
}
