@file:UseSerializers(LocalDateSerializer::class)

package fr.saime.domain.model

import java.time.LocalDate
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers

/** Quelque chose à fêter (ou à consoler), montré une seule fois. */
@Serializable
sealed interface Celebration {
    /** Journée concernée. */
    val date: LocalDate

    /** Identité de l'événement : deux célébrations de même clé sont la même, qui ne se montre qu'une fois. */
    val key: String

    @Serializable
    @SerialName("goal_met")
    data class GoalMet(override val date: LocalDate, val goal: GoalId) : Celebration {
        override val key get() = "goal_met:$goal:$date"
    }

    @Serializable
    @SerialName("day_validated")
    data class DayValidated(override val date: LocalDate, val streak: Int) : Celebration {
        override val key get() = "day_validated:$date"
    }

    @Serializable
    @SerialName("day_perfect")
    data class DayPerfect(override val date: LocalDate) : Celebration {
        override val key get() = "day_perfect:$date"
    }

    /** [date] est la journée parfaite, soit [Chest.earnedOn]. */
    @Serializable
    @SerialName("chest_available")
    data class ChestAvailable(override val date: LocalDate) : Celebration {
        override val key get() = "chest_available:$date"
    }

    @Serializable
    @SerialName("level_up")
    data class LevelUp(override val date: LocalDate, val level: Int) : Celebration {
        override val key get() = "level_up:$level"
    }

    @Serializable
    @SerialName("badge_earned")
    data class BadgeEarned(override val date: LocalDate, val badge: BadgeId) : Celebration {
        override val key get() = "badge_earned:$badge"
    }

    @Serializable
    @SerialName("streak_milestone")
    data class StreakMilestone(override val date: LocalDate, val streak: Int) : Celebration {
        override val key get() = "streak_milestone:$streak:$date"
    }

    @Serializable
    @SerialName("freeze_earned")
    data class FreezeEarned(override val date: LocalDate) : Celebration {
        override val key get() = "freeze_earned:$date"
    }

    /** [date] est la journée ratée que le gel a couverte. */
    @Serializable
    @SerialName("freeze_used")
    data class FreezeUsed(override val date: LocalDate, val streak: Int) : Celebration {
        override val key get() = "freeze_used:$date"
    }

    @Serializable
    @SerialName("streak_repaired")
    data class StreakRepaired(override val date: LocalDate, val streak: Int) : Celebration {
        override val key get() = "streak_repaired:$date"
    }

    /** Écran encourageant du lendemain d'une rupture ; [date] est la journée ratée. */
    @Serializable
    @SerialName("streak_lost")
    data class StreakLost(override val date: LocalDate, val lostStreak: Int) : Celebration {
        override val key get() = "streak_lost:$date"
    }
}
