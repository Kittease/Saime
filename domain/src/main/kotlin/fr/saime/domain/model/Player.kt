@file:UseSerializers(InstantSerializer::class, LocalDateSerializer::class)

package fr.saime.domain.model

import java.time.Instant
import java.time.LocalDate
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers

/**
 * L'état qui n'est pas un réglage. Comme pour [Settings], tout nouveau champ a une valeur par défaut.
 *
 * L'XP total est la somme des [DaySummary.xp] et des [xpBonuses] : il n'est pas stocké.
 */
@Serializable
data class PlayerState(
    /** Position dans [SportCycle.steps]. */
    val sportPosition: Int = 0,
    val sportCyclesCompleted: Int = 0,
    val freezeEvents: List<FreezeEvent> = emptyList(),
    val xpBonuses: List<XpBonus> = emptyList(),
    val badges: List<EarnedBadge> = emptyList(),
    val chests: List<Chest> = emptyList(),
    /** Célébrations pas encore vues, dans l'ordre où elles ont été mises en file. */
    val pendingCelebrations: List<Celebration> = emptyList(),
    /**
     * Dernière interaction, pour le retrait des notifications (conception §6.4) : ouverture de l'application, ou
     * action faite depuis un widget ou une notification.
     */
    val lastOpenedAt: Instant? = null,
    /** Dernière journée clôturée ; `null` avant la première clôture. */
    val lastClosure: DayClosure? = null,
    /** Plans choisis dans les bilans hebdomadaires, du plus ancien au plus récent ; un par semaine au plus. */
    val weeklyPlans: List<ChosenPlan> = emptyList(),
    /**
     * Jour où l'historique a été rejugé avec le coucher de la nuit suivante (conception §3.3) ; `null` tant que ce n'est
     * pas fait : données de la 0.2.0 ou d'avant, export de cette époque. Les coffres gagnés avant ce jour sont acquis.
     */
    val bedtimeShiftedOn: LocalDate? = null,
)

/** Le plan « si… alors… » choisi dans un bilan hebdomadaire, à suivre la semaine d'après (conception §7). */
@Serializable
data class ChosenPlan(
    /** Le lundi de la semaine du bilan, et non de celle où suivre le plan. */
    val recapWeek: LocalDate,
    /** `WeeklyPlan.id`. */
    val planId: String,
)

/**
 * De quoi rejouer la clôture de [date] quand une donnée arrive en retard : avec les réglages d'alors, et sans
 * avancer deux fois le cycle de sport.
 */
@Serializable
data class DayClosure(
    val date: LocalDate,
    /** Réglages au moment de la clôture : les changer ensuite ne modifie pas une journée passée. */
    val settings: Settings,
    val sportBefore: SportCheckpoint,
    val sportAfter: SportCheckpoint,
    /**
     * Le cycle de sport a changé depuis : pour chaque étape de celui de [settings], la position due aujourd'hui si elle
     * l'était à la fin de [date]. Vide tant que rien n'a changé.
     */
    val stepsNow: List<Int> = emptyList(),
) {
    /** [sportAfter] dans le cycle d'aujourd'hui. */
    val sportNow: SportCheckpoint get() = inCurrentCycle(sportAfter)

    /** Un avancement du cycle d'alors, reporté dans celui d'aujourd'hui. */
    fun inCurrentCycle(checkpoint: SportCheckpoint): SportCheckpoint =
        checkpoint.copy(position = stepsNow.getOrElse(checkpoint.position) { checkpoint.position })
}

/** Une valeur de [PlayerState.sportPosition] et [PlayerState.sportCyclesCompleted]. */
@Serializable
data class SportCheckpoint(val position: Int = 0, val cyclesCompleted: Int = 0)

enum class FreezeEventKind {
    /** Offert au départ. */
    INITIAL,

    /** Gagné sur un multiple de 7. */
    EARNED,

    /** Trouvé dans un coffre. */
    CHEST,

    /** Rendu après un changement de règle qui en aurait retiré un. */
    RULE_CHANGE,

    /** Consommé sur une journée ratée. */
    CONSUMED,
}

/**
 * Un mouvement du stock de gels. `EARNED` et `CONSUMED` découlent de l'historique : rejouer la série les
 * remplace. `INITIAL`, `CHEST` et `RULE_CHANGE` sont des faits que le rejeu conserve.
 */
@Serializable
data class FreezeEvent(val date: LocalDate, val kind: FreezeEventKind)

enum class XpBonusReason {
    SEED_PLANTED,
    CHEST,

    /** Compense l'XP qu'un changement de règle aurait retiré. */
    RULE_CHANGE,
}

@Serializable
data class XpBonus(val date: LocalDate, val amount: Int, val reason: XpBonusReason)

enum class BadgeId {
    STREAK_3,
    STREAK_7,
    STREAK_14,
    STREAK_30,
    STREAK_50,
    STREAK_100,
    STREAK_365,
    PERFECT_DAY,
    GOLDEN_WEEK,
    PHOENIX,
    WELL_HYDRATED,
    WALKER,
    READER,
    BOOKWORM,
    EARLY_BIRD,
    MARMOT,
    DETOX,
    ATHLETE,
}

@Serializable
data class EarnedBadge(val badge: BadgeId, val date: LocalDate)

/** Coffre gagné par une journée parfaite. */
@Serializable
data class Chest(
    /** La journée parfaite ; identifie le coffre et sert de graine à son contenu. */
    val earnedOn: LocalDate,
    val openedOn: LocalDate? = null,
    /** Connu à l'ouverture seulement : il dépend du stock de gels à ce moment-là. */
    val reward: ChestReward? = null,
) {
    /** Le lendemain matin : la journée n'est confirmée parfaite qu'à minuit. */
    val availableOn: LocalDate get() = earnedOn.plusDays(1)
}

@Serializable
sealed interface ChestReward {
    @Serializable
    @SerialName("xp")
    data class Xp(val amount: Int) : ChestReward

    @Serializable
    @SerialName("freeze")
    data object Freeze : ChestReward
}

enum class MascotMood { ASLEEP, NEUTRAL, HAPPY, RADIANT, WILTING }

/** Stades de la plante, du plus petit au plus grand. */
enum class PlantStage { SEED, SPROUT, SHOOT, SEEDLING, SHRUB, YOUNG_TREE, BLOOMING_TREE }
