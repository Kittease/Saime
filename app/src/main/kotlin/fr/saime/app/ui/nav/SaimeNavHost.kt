package fr.saime.app.ui.nav

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import fr.saime.app.ui.goal.GoalDetailRegistry
import fr.saime.app.ui.goal.screentime.TrackedAppsScreen
import fr.saime.app.ui.journey.JourneyScreen
import fr.saime.app.ui.onboarding.OnboardingScreen
import fr.saime.app.ui.recap.RecapScreen
import fr.saime.app.ui.settings.SettingsScreen
import fr.saime.app.ui.settings.data.DataSettingsScreen
import fr.saime.app.ui.settings.goals.GoalsSettingsScreen
import fr.saime.app.ui.settings.notifications.NotificationsSettingsScreen
import fr.saime.app.ui.settings.sources.SourcesSettingsScreen
import fr.saime.app.ui.settings.sport.SportSettingsScreen
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.today.TodayScreen

private const val FADE_MILLIS = 180

@Composable
internal fun SaimeNavHost(
    controller: NavHostController,
    navigator: AppNavigator,
    goalDetails: GoalDetailRegistry,
    startDestination: Route,
    modifier: Modifier = Modifier,
) {
    val reducedMotion = SaimeTheme.motion.reduced
    NavHost(
        navController = controller,
        startDestination = startDestination,
        modifier = modifier,
        enterTransition = { if (reducedMotion) EnterTransition.None else fadeIn(tween(FADE_MILLIS)) },
        exitTransition = { if (reducedMotion) ExitTransition.None else fadeOut(tween(FADE_MILLIS)) },
    ) {
        composable<Route.Onboarding> { OnboardingScreen(navigator) }

        composable<Route.Today> { TodayScreen(navigator) }
        composable<Route.Goal> { entry ->
            val goal = entry.toRoute<Route.Goal>().goalId
            goalDetails.screenFor(goal).Content(goal, navigator)
        }

        composable<Route.Journey> { JourneyScreen(navigator) }
        composable<Route.Recap> { entry ->
            RecapScreen(entry.toRoute<Route.Recap>().weekStart, navigator)
        }

        composable<Route.Settings> { SettingsScreen(navigator) }
        composable<Route.GoalsSettings> { GoalsSettingsScreen(navigator) }
        composable<Route.SportSettings> { SportSettingsScreen(navigator) }
        composable<Route.AppsSettings> { TrackedAppsScreen(navigator) }
        composable<Route.NotificationsSettings> { NotificationsSettingsScreen(navigator) }
        composable<Route.SourcesSettings> { SourcesSettingsScreen(navigator) }
        composable<Route.DataSettings> { DataSettingsScreen(navigator) }
    }
}
