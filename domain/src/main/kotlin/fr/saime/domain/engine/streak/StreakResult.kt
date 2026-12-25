package fr.saime.domain.engine.streak

import fr.saime.domain.model.DayOutcome
import fr.saime.domain.model.FreezeEvent
import fr.saime.domain.model.GoalId
import java.time.LocalDate

/** Tout ce que l'historique dit de la série. */
data class StreakResult(
    /** Une ligne par journée clôturée, dans l'ordre chronologique, puis la journée en cours. */
    val days: List<StreakDay>,
    /** Série en cours : acquise jusqu'à hier, plus 1 si aujourd'hui est déjà validée. Voir aussi [pendingDay]. */
    val current: Int,
    val best: Int,
    /** Il y a une série à perdre, et la journée en cours n'est pas encore validée. */
    val atRisk: Boolean,
    /** Gels utilisables maintenant. Ne pas le déduire de [freezeEvents] : un gel de coffre reçu stock plein est perdu. */
    val freezeStock: Int,
    /**
     * Mouvements de gels à enregistrer dans l'état du joueur, dans l'ordre chronologique : `INITIAL`, `CHEST` et
     * `RULE_CHANGE` tels que reçus, `EARNED` et `CONSUMED` recalculés.
     */
    val freezeEvents: List<FreezeEvent>,
    val repairs: List<StreakRepair>,
    /** Réparation possible aujourd'hui ; `null` s'il n'y a rien à réparer, ou si c'est déjà fait. */
    val repairOffer: RepairOffer?,
    /** Un élément pour chaque [GoalId], même jamais suivi. */
    val goals: Map<GoalId, GoalStreak>,
    /**
     * La journée dont le verdict attend sa nuit, ou `null`. D'ici là, [current] reste à sa valeur d'avant elle, même si
     * aujourd'hui est validée.
     */
    val pendingDay: LocalDate? = null,
) {
    val today: StreakDay get() = days.last()
}

data class StreakDay(
    val date: LocalDate,
    /** `IN_PROGRESS` pour la journée en cours, même déjà validée, et pour [StreakResult.pendingDay]. */
    val outcome: DayOutcome,
    /** Série à la fin de cette journée. Après une rupture, la série perdue est celle de la veille. */
    val streak: Int,
    /**
     * « Retour gagnant » : la veille a été ratée sans gel, l'XP du jour est doublé. Reste vrai si une réparation
     * rattrape ensuite la veille, sinon réparer sa série ferait baisser l'XP.
     */
    val comeback: Boolean,
)

data class StreakRepair(
    /** Journée qui a réparé la série. */
    val date: LocalDate,
    /** Valeur d'avant la rupture, à laquelle la série a été rétablie. */
    val restoredStreak: Int,
    /** Journées ratées devenues `REPAIRED`. */
    val repairedDates: List<LocalDate>,
)

data class RepairOffer(
    /** Valeur à laquelle la série serait rétablie, sans compter aujourd'hui. */
    val lostStreak: Int,
    /** Objectifs à atteindre aujourd'hui pour réparer. */
    val goalsNeeded: Int,
    /** Demain, il sera trop tard. */
    val lastChance: Boolean,
)

/** Série d'un objectif : sans gel ni réparation. */
data class GoalStreak(
    val current: Int,
    val best: Int,
    /** Part de réussite, de 0 à 1, sur les 30 jours avant aujourd'hui ; `null` si l'objectif n'y a jamais compté. */
    val successRate: Float?,
)
