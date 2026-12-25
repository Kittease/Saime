package fr.saime.app.ui.today

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import fr.saime.app.R
import fr.saime.app.ui.nav.AppNavigator
import fr.saime.app.ui.nav.ProvisionalScreen

/** La journée en cours. Provisoire : contenu fourni par SAIME-24. */
@Composable
fun TodayScreen(navigator: AppNavigator) {
    ProvisionalScreen(stringResource(R.string.nav_tab_today))
}
