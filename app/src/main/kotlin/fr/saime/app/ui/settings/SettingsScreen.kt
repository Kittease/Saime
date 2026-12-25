package fr.saime.app.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import fr.saime.app.BuildConfig
import fr.saime.app.R
import fr.saime.app.ui.components.SaimeCard
import fr.saime.app.ui.nav.AppNavigator
import fr.saime.app.ui.nav.PageScaffold
import fr.saime.app.ui.nav.Route
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing

private enum class SettingsSection(
    val route: Route,
    @param:StringRes val title: Int,
    @param:StringRes val summary: Int,
) {
    GOALS(Route.GoalsSettings, R.string.settings_goals_title, R.string.settings_goals_summary),
    SPORT(Route.SportSettings, R.string.settings_sport_title, R.string.settings_sport_summary),
    APPS(Route.AppsSettings, R.string.settings_apps_title, R.string.settings_apps_summary),
    FOCUS(Route.FocusSettings, R.string.focus_title, R.string.focus_settings_summary),
    NOTIFICATIONS(
        Route.NotificationsSettings,
        R.string.settings_notifications_title,
        R.string.settings_notifications_summary,
    ),
    SOURCES(Route.SourcesSettings, R.string.settings_sources_title, R.string.settings_sources_summary),
    DATA(Route.DataSettings, R.string.settings_data_title, R.string.settings_data_summary),
}

/** Liste des rubriques de réglages, puis « À propos ». */
@Composable
fun SettingsScreen(navigator: AppNavigator) {
    PageScaffold(stringResource(R.string.nav_tab_settings)) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            SettingsSection.entries.forEach { section ->
                SaimeCard(Modifier.fillMaxWidth(), onClick = { navigator.open(section.route) }) {
                    CardTexts(stringResource(section.title), stringResource(section.summary))
                }
            }
            SaimeCard(Modifier.fillMaxWidth()) {
                CardTexts(
                    stringResource(R.string.about_title),
                    stringResource(R.string.about_version, stringResource(R.string.app_name), BuildConfig.VERSION_NAME),
                    stringResource(R.string.about_privacy),
                )
            }
        }
    }
}

@Composable
private fun CardTexts(title: String, vararg lines: String) {
    Text(title, color = SaimeTheme.colors.text, style = MaterialTheme.typography.titleMedium)
    lines.forEach { Text(it, color = SaimeTheme.colors.textMuted, style = MaterialTheme.typography.bodyMedium) }
}
