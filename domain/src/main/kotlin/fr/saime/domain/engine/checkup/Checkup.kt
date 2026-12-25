package fr.saime.domain.engine.checkup

import java.time.Duration
import java.time.Instant

/** Ce dont Saime a besoin sur le téléphone, dans l'ordre d'affichage. */
enum class CheckItem {
    /** L'application de la montre, qui remplit Santé Connect. */
    MI_FITNESS,
    STEPS,
    SLEEP,
    EXERCISE,

    /** Lire Santé Connect application fermée. */
    HEALTH_BACKGROUND,
    USAGE_STATS,
    NOTIFICATIONS,
    EXACT_ALARMS,

    /** Démarrage automatique de HyperOS. */
    AUTOSTART,
    BATTERY,
    LIVE_WATCH,
    ;

    companion object {
        /** Lus dans Santé Connect. */
        val HEALTH = setOf(STEPS, SLEEP, EXERCISE, HEALTH_BACKGROUND)
    }
}

enum class CheckState {
    OK,

    /** Rien n'est cassé, mais les données de la montre datent. */
    LATE,
    TO_FIX,

    /** L'application ne peut pas lire cet état : à l'utilisateur de regarder. Jamais présenté comme bon. */
    UNVERIFIABLE,

    /** Coupé exprès dans les réglages de Saime. */
    OFF,
}

/** Ce qui ne va pas, pour dire comment le réparer. */
enum class CheckIssue {
    ACCESS_MISSING,
    HEALTH_CONNECT_UNAVAILABLE,

    /** Des pas existent, mais Santé Connect n'additionne pas l'application qui les écrit. */
    STEPS_NOT_COUNTED,
    READ_FAILED,
    NOT_INSTALLED,

    /** Mi Fitness n'a pas le droit d'écrire tout ce que Saime lit. */
    NOT_CONNECTED,

    /** Les notifications sont permises, mais une catégorie au moins est coupée. */
    CHANNEL_MUTED,
    STOPPED,

    /** Le service tourne, mais HyperOS peut le suspendre à l'ouverture d'une autre application. */
    FREEZABLE,
}

data class CheckResult(
    val item: CheckItem,
    val state: CheckState,
    val issue: CheckIssue? = null,
    /** Dernière donnée reçue ; `null` si cet élément n'est pas une source, ou si rien n'est arrivé. */
    val lastDataAt: Instant? = null,
)

enum class WatchAppLink { NOT_INSTALLED, NOT_CONNECTED, CONNECTED }

/** Ce que l'application a lu sur le téléphone. */
data class CheckFacts(
    val watchApp: WatchAppLink,
    val healthConnectAvailable: Boolean,
    /** Les accès accordés, parmi ceux qui s'accordent. */
    val granted: Set<CheckItem>,
    /** Les sources dont la dernière lecture a échoué malgré l'accès. */
    val failures: Map<CheckItem, CheckIssue> = emptyMap(),
    /** Le moment jusqu'où chaque source est connue. */
    val lastData: Map<CheckItem, Instant> = emptyMap(),
    /** La dernière fois que la montre a transmis quelque chose, quel que soit le moment mesuré. */
    val watchReceivedAt: Instant? = null,
    /** Faux si aucune mesure de la montre n'a pu être lue : son silence ne veut alors rien dire. */
    val watchReadable: Boolean = true,
    val channelMuted: Boolean = false,
    val liveWatchOn: Boolean = true,
    val liveWatchRunning: Boolean = false,
)

data class Checkup(val results: List<CheckResult>) {
    val toFix: Int = results.count { it.state == CheckState.TO_FIX }
    val unverifiable: Int = results.count { it.state == CheckState.UNVERIFIABLE }

    operator fun get(item: CheckItem): CheckResult = results.first { it.item == item }

    companion object {
        /** Mi Fitness n'envoie souvent rien tant qu'on ne l'ouvre pas : au-delà, il manque sans doute des mesures. */
        val WATCH_FRESH_FOR: Duration = Duration.ofHours(2)

        fun of(facts: CheckFacts, now: Instant): Checkup = Checkup(CheckItem.entries.map { facts.check(it, now) })

        private fun CheckFacts.check(item: CheckItem, now: Instant): CheckResult {
            val issue = issueOf(item)
            val state = when {
                item == CheckItem.AUTOSTART -> CheckState.UNVERIFIABLE
                item == CheckItem.LIVE_WATCH && !liveWatchOn -> CheckState.OFF
                issue != null -> CheckState.TO_FIX
                item == CheckItem.MI_FITNESS && !watchReadable -> CheckState.UNVERIFIABLE
                item == CheckItem.MI_FITNESS && isLate(now) -> CheckState.LATE
                else -> CheckState.OK
            }
            return CheckResult(
                item,
                state,
                issue.takeIf { state == CheckState.TO_FIX },
                if (item == CheckItem.MI_FITNESS) watchReceivedAt else lastData[item],
            )
        }

        private fun CheckFacts.issueOf(item: CheckItem): CheckIssue? = when (item) {
            CheckItem.MI_FITNESS -> when (watchApp) {
                WatchAppLink.NOT_INSTALLED -> CheckIssue.NOT_INSTALLED
                WatchAppLink.NOT_CONNECTED -> CheckIssue.NOT_CONNECTED
                WatchAppLink.CONNECTED -> null
            }
            CheckItem.LIVE_WATCH -> when {
                !liveWatchRunning -> CheckIssue.STOPPED
                CheckItem.BATTERY !in granted -> CheckIssue.FREEZABLE
                else -> null
            }
            CheckItem.AUTOSTART -> null
            else -> when {
                item in CheckItem.HEALTH && !healthConnectAvailable -> CheckIssue.HEALTH_CONNECT_UNAVAILABLE
                item !in granted -> CheckIssue.ACCESS_MISSING
                item == CheckItem.NOTIFICATIONS && channelMuted -> CheckIssue.CHANNEL_MUTED
                else -> failures[item]
            }
        }

        private fun CheckFacts.isLate(now: Instant): Boolean =
            watchReceivedAt == null || Duration.between(watchReceivedAt, now) > WATCH_FRESH_FOR
    }
}
