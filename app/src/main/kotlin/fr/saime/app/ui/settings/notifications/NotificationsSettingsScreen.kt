package fr.saime.app.ui.settings.notifications

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import fr.saime.app.R
import fr.saime.app.ui.nav.AppNavigator
import fr.saime.app.ui.nav.ProvisionalScreen

/** Intensité, silence et types de rappel. Provisoire : contenu fourni par SAIME-38. */
@Composable
fun NotificationsSettingsScreen(navigator: AppNavigator) {
    ProvisionalScreen(stringResource(R.string.settings_notifications_title), onBack = navigator::back)
}
