package fr.saime.app.ui.journey

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import fr.saime.app.R
import fr.saime.app.ui.journey.badges.BadgesSection
import fr.saime.app.ui.nav.AppNavigator
import fr.saime.app.ui.nav.PageScaffold
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing

/** Niveau, calendrier et séries. Provisoire : contenu fourni par SAIME-32, qui garde [BadgesSection]. */
@Composable
fun JourneyScreen(navigator: AppNavigator) {
    PageScaffold(stringResource(R.string.nav_tab_journey)) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(Spacing.lg),
        ) {
            Text(
                text = stringResource(R.string.nav_provisional),
                color = SaimeTheme.colors.textMuted,
                style = MaterialTheme.typography.bodyLarge,
            )
            BadgesSection()
        }
    }
}
