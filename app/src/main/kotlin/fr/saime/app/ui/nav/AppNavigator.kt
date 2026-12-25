package fr.saime.app.ui.nav

import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute

/** Ce que chaque écran reçoit pour naviguer : ajouter un lien entre deux écrans ne touche pas à `ui.nav`. */
interface AppNavigator {
    /** Ouvre un écran au-dessus de l'écran courant, ou l'onglet si [route] en est un. */
    fun open(route: Route)

    /** Ferme l'écran courant. Sans effet à la racine d'un onglet. */
    fun back()
}

/**
 * Navigation par piles d'onglets : une seule pile est active, celles des autres onglets sont mises de côté
 * avec leur état. La racine d'un onglet est toujours en bas de sa pile, donc le retour y quitte l'application.
 */
internal class NavControllerNavigator(private val controller: NavController) : AppNavigator {

    /** Onglet de la pile active ; `null` pendant l'accueil. */
    val currentTab: AppTab?
        get() = AppTab.entries.firstOrNull { it.isActive() }

    val isOnFocus: Boolean get() = controller.currentDestination?.hasRoute<Route.Focus>() == true

    override fun open(route: Route) {
        val tab = AppTab.entries.firstOrNull { it.route == route }
        if (tab != null) selectTab(tab) else controller.navigate(route) { launchSingleTop = true }
    }

    override fun back() {
        // Un double appui sur la flèche ne doit pas vider la pile.
        if (controller.previousBackStackEntry != null) controller.popBackStack()
    }

    /** Retrouve l'onglet tel qu'il a été quitté ; s'il est déjà actif, revient à sa racine. */
    fun selectTab(tab: AppTab) {
        if (tab.isActive()) {
            showRoot(tab)
        } else {
            controller.navigate(tab.route) {
                popUpTo(controller.graph.id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    /** Ouvre un lien interne au-dessus de la racine d'Aujourd'hui, où ramène le retour. */
    fun openLink(route: Route) {
        // Le minuteur déjà à l'écran : le rouvrir le ferait clignoter.
        if (route == Route.Focus && isOnFocus) return
        if (!AppTab.TODAY.isActive()) selectTab(AppTab.TODAY)
        showRoot(AppTab.TODAY)
        if (route != Route.Today) controller.navigate(route)
    }

    /** Garde d'accueil : impose l'accueil tant qu'il n'est pas terminé, et en sort dès qu'il l'est. */
    fun enforceOnboarding(done: Boolean) {
        val onOnboarding = controller.currentDestination?.hasRoute<Route.Onboarding>() == true
        if (done != onOnboarding) return
        controller.navigate(if (done) Route.Today else Route.Onboarding) {
            popUpTo(controller.graph.id)
        }
    }

    private fun showRoot(tab: AppTab) {
        controller.popBackStack(tab.route, inclusive = false)
    }

    private fun AppTab.isActive(): Boolean = try {
        controller.getBackStackEntry(route)
        true
    } catch (_: IllegalArgumentException) {
        false
    }
}
