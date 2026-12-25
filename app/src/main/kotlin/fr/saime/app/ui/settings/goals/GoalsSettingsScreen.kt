package fr.saime.app.ui.settings.goals

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import fr.saime.app.R
import fr.saime.app.ui.nav.AppNavigator
import fr.saime.app.ui.nav.ProvisionalScreen

/** Objectifs, cibles, seuil, rythme et pause. Provisoire : contenu fourni par SAIME-36. */
@Composable
fun GoalsSettingsScreen(navigator: AppNavigator) {
    ProvisionalScreen(stringResource(R.string.settings_goals_title), onBack = navigator::back)
}
