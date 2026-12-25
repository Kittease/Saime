package fr.saime.app.ui.nav

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import fr.saime.app.ui.celebration.CelebrationHost
import fr.saime.app.ui.goal.GoalDetailRegistry
import fr.saime.app.ui.theme.SaimeTheme

/** Racine de l'interface : garde d'accueil, onglets, écrans, et célébrations par-dessus. */
@Composable
fun SaimeApp(viewModel: AppViewModel, goalDetails: GoalDetailRegistry) {
    val onboardingDone by viewModel.onboardingDone.collectAsStateWithLifecycle()
    Box(
        Modifier
            .fillMaxSize()
            .background(SaimeTheme.colors.background),
    ) {
        // Rien d'autre que le fond pendant la lecture des réglages : l'accueil ne doit pas clignoter.
        onboardingDone?.let { AppContent(viewModel, goalDetails, onboardingDone = it) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppContent(viewModel: AppViewModel, goalDetails: GoalDetailRegistry, onboardingDone: Boolean) {
    val controller = rememberNavController()
    val navigator = remember(controller) { NavControllerNavigator(controller) }
    val pendingLink by viewModel.pendingLink.collectAsStateWithLifecycle()
    val currentEntry by controller.currentBackStackEntryAsState()
    val currentTab = remember(currentEntry) { currentEntry?.let { navigator.currentTab } }
    val onFocus = remember(currentEntry) { currentEntry != null && navigator.isOnFocus }
    // Au-dessus du clavier, la barre prendrait la place du champ en cours de saisie. Le minuteur, lui, prend tout l'écran.
    val barTab = currentTab.takeUnless { WindowInsets.isImeVisible || onFocus }

    Column(Modifier.fillMaxSize()) {
        SaimeNavHost(
            controller = controller,
            navigator = navigator,
            goalDetails = goalDetails,
            startDestination = remember { if (onboardingDone) Route.Today else Route.Onboarding },
            modifier = Modifier
                .weight(1f)
                .then(
                    if (barTab == null) {
                        Modifier
                    } else {
                        // La barre d'onglets occupe déjà la zone de navigation du système.
                        Modifier.consumeWindowInsets(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
                    },
                ),
        )
        if (barTab != null) AppTabBar(barTab, navigator::selectTab)
    }
    // Rien n'interrompt le minuteur : les célébrations restent dans leur file jusqu'à ce qu'on le quitte.
    if (onboardingDone && !onFocus) CelebrationHost()

    LaunchedEffect(onboardingDone) { navigator.enforceOnboarding(onboardingDone) }
    LaunchedEffect(pendingLink) {
        pendingLink?.let { link ->
            // Pendant l'accueil, un lien est abandonné : il n'y a encore rien à montrer.
            if (onboardingDone) navigator.openLink(link)
            viewModel.linkHandled()
        }
    }
}
