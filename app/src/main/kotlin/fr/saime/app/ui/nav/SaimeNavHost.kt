package fr.saime.app.ui.nav

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import fr.saime.app.ui.focus.FocusScreen
import fr.saime.app.ui.goal.GoalDetailRegistry
import fr.saime.app.ui.goal.screentime.TrackedAppsScreen
import fr.saime.app.ui.journey.JourneyScreen
import fr.saime.app.ui.onboarding.OnboardingScreen
import fr.saime.app.ui.recap.RecapScreen
import fr.saime.app.ui.settings.SettingsScreen
import fr.saime.app.ui.settings.data.DataSettingsScreen
import fr.saime.app.ui.settings.focus.FocusSettingsScreen
import fr.saime.app.ui.settings.goals.GoalsSettingsScreen
import fr.saime.app.ui.settings.notifications.NotificationsSettingsScreen
import fr.saime.app.ui.settings.sources.SourcesSettingsScreen
import fr.saime.app.ui.settings.sport.SportSettingsScreen
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.today.TodayScreen

@Composable
internal fun SaimeNavHost(
    controller: NavHostController,
    navigator: AppNavigator,
    goalDetails: GoalDetailRegistry,
    startDestination: Route,
    modifier: Modifier = Modifier,
) {
    val reducedMotion = SaimeTheme.motion.reduced
    fun PageChange.transition(back: Boolean) = pageTransition(
        from = initialState.level,
        to = targetState.level,
        back = back,
        // En avant, la page quittée reste sous la nouvelle, sauf si sa pile a été mise de côté.
        stacked = back || controller.holds(initialState),
        reducedMotion = reducedMotion,
    )
    NavHost(
        navController = controller,
        startDestination = startDestination,
        modifier = modifier,
        enterTransition = { PageMotion.Tap.enter(transition(back = false)) },
        exitTransition = { PageMotion.Tap.exit(transition(back = false)) },
        popEnterTransition = { PageMotion.Tap.enter(transition(back = true)) },
        popExitTransition = { PageMotion.Tap.exit(transition(back = true)) },
        // Sans ces deux-là, le geste rétrécit la page au centre, sans rapport avec la flèche.
        predictivePopEnterTransition = { PageMotion.Gesture.enter(transition(back = true)) },
        predictivePopExitTransition = { PageMotion.Gesture.exit(transition(back = true)) },
    ) {
        page<Route.Onboarding> { OnboardingScreen(navigator) }

        page<Route.Today> { TodayScreen(navigator) }
        page<Route.Goal> { entry ->
            val goal = entry.toRoute<Route.Goal>().goalId
            goalDetails.screenFor(goal).Content(goal, navigator)
        }

        page<Route.Focus> { FocusScreen(navigator) }

        page<Route.Journey> { JourneyScreen(navigator) }
        page<Route.Recap> { entry ->
            RecapScreen(entry.toRoute<Route.Recap>().weekStart, navigator)
        }

        page<Route.Settings> { SettingsScreen(navigator) }
        page<Route.GoalsSettings> { GoalsSettingsScreen(navigator) }
        page<Route.SportSettings> { SportSettingsScreen(navigator) }
        page<Route.AppsSettings> { TrackedAppsScreen(navigator) }
        page<Route.FocusSettings> { FocusSettingsScreen(navigator) }
        page<Route.NotificationsSettings> { NotificationsSettingsScreen(navigator) }
        page<Route.SourcesSettings> { SourcesSettingsScreen(navigator) }
        page<Route.DataSettings> { DataSettingsScreen(navigator) }
    }
}

private typealias PageChange = AnimatedContentTransitionScope<NavBackStackEntry>

/** Une page a son propre fond : pendant un glissement, celle du dessous ne doit pas se voir au travers. */
private inline fun <reified T : Route> NavGraphBuilder.page(
    noinline content: @Composable (NavBackStackEntry) -> Unit,
) = composable<T> { entry ->
    Box(
        Modifier
            .fillMaxSize()
            .background(SaimeTheme.colors.background),
    ) { content(entry) }
}

private val NavBackStackEntry.level: PageLevel
    get() = if (RootRoutes.any { destination.hasRoute(it::class) }) PageLevel.ROOT else PageLevel.SUB

/** Vrai si [entry] est dans la pile active. */
private fun NavController.holds(entry: NavBackStackEntry): Boolean = try {
    getBackStackEntry(entry.destination.id).id == entry.id
} catch (_: IllegalArgumentException) {
    false
}
