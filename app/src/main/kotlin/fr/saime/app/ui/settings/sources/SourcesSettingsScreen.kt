package fr.saime.app.ui.settings.sources

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import fr.saime.app.R
import fr.saime.app.ui.nav.AppNavigator
import fr.saime.app.ui.nav.ProvisionalScreen

/** État des autorisations et des sources. Provisoire : contenu fourni par SAIME-40. */
@Composable
fun SourcesSettingsScreen(navigator: AppNavigator) {
    ProvisionalScreen(stringResource(R.string.settings_sources_title), onBack = navigator::back)
}
