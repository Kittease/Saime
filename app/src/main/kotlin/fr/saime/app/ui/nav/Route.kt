package fr.saime.app.ui.nav

import fr.saime.domain.model.GoalId
import java.time.LocalDate
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Toutes les destinations de l'application. */
@Serializable
sealed interface Route {

    @Serializable
    @SerialName("onboarding")
    data object Onboarding : Route

    @Serializable
    @SerialName("today")
    data object Today : Route

    @Serializable
    @SerialName("goal")
    data class Goal(val goalId: GoalId) : Route

    /** Le minuteur Pomodoro. */
    @Serializable
    @SerialName("focus")
    data object Focus : Route

    @Serializable
    @SerialName("journey")
    data object Journey : Route

    /**
     * Bilan de la semaine qui commence le lundi [weekStart]. L'argument est du texte ISO, car Navigation
     * n'accepte pas une classe tierce comme `LocalDate` dans une route.
     */
    @Serializable
    @SerialName("recap")
    data class Recap(val weekStartIso: String) : Route {
        constructor(weekStart: LocalDate) : this(weekStart.toString())

        val weekStart: LocalDate get() = LocalDate.parse(weekStartIso)
    }

    @Serializable
    @SerialName("settings")
    data object Settings : Route

    @Serializable
    @SerialName("settings/goals")
    data object GoalsSettings : Route

    @Serializable
    @SerialName("settings/sport")
    data object SportSettings : Route

    @Serializable
    @SerialName("settings/apps")
    data object AppsSettings : Route

    @Serializable
    @SerialName("settings/focus")
    data object FocusSettings : Route

    @Serializable
    @SerialName("settings/notifications")
    data object NotificationsSettings : Route

    @Serializable
    @SerialName("settings/sources")
    data object SourcesSettings : Route

    @Serializable
    @SerialName("settings/data")
    data object DataSettings : Route
}
