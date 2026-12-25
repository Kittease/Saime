package fr.saime.app.ui.settings.sport

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import fr.saime.app.R
import fr.saime.app.ui.nav.AppNavigator
import fr.saime.app.ui.nav.ProvisionalScreen

/** Éditeur du cycle de sport. Provisoire : contenu fourni par SAIME-37. */
@Composable
fun SportSettingsScreen(navigator: AppNavigator) {
    ProvisionalScreen(stringResource(R.string.settings_sport_title), onBack = navigator::back)
}
