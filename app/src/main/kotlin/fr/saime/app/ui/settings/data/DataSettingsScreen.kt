package fr.saime.app.ui.settings.data

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import fr.saime.app.R
import fr.saime.app.ui.nav.AppNavigator
import fr.saime.app.ui.nav.ProvisionalScreen

/** Export et import. Provisoire : contenu fourni par SAIME-39. */
@Composable
fun DataSettingsScreen(navigator: AppNavigator) {
    ProvisionalScreen(stringResource(R.string.settings_data_title), onBack = navigator::back)
}
