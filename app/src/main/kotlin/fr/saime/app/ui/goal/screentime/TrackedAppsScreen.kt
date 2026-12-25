package fr.saime.app.ui.goal.screentime

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import fr.saime.app.R
import fr.saime.app.ui.nav.AppNavigator
import fr.saime.app.ui.nav.ProvisionalScreen

/** Choix des applications suivies et de leur limite. Provisoire : contenu fourni par SAIME-31. */
@Composable
fun TrackedAppsScreen(navigator: AppNavigator) {
    ProvisionalScreen(stringResource(R.string.settings_apps_title), onBack = navigator::back)
}
