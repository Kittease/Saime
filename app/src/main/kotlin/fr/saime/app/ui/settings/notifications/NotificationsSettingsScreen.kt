package fr.saime.app.ui.settings.notifications

import androidx.compose.foundation.layout.Arrangement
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
import fr.saime.app.screentime.LiveWatchCard
import fr.saime.app.ui.nav.AppNavigator
import fr.saime.app.ui.nav.PageScaffold
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing

/**
 * Intensité, silence et types de rappel. Provisoire : le reste du contenu est fourni par SAIME-38, qui garde
 * [LiveWatchCard].
 */
@Composable
fun NotificationsSettingsScreen(navigator: AppNavigator) {
    PageScaffold(stringResource(R.string.settings_notifications_title), onBack = navigator::back) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            LiveWatchCard()
            Text(
                text = stringResource(R.string.nav_provisional),
                color = SaimeTheme.colors.textMuted,
                style = MaterialTheme.typography.bodyLarge,
            )
        }
    }
}
