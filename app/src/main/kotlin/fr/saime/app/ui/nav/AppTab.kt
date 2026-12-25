package fr.saime.app.ui.nav

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import fr.saime.app.R
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.soft

/** Les onglets, dans l'ordre d'affichage. Chacun garde sa propre pile d'écrans. */
enum class AppTab(
    val route: Route,
    @param:StringRes val label: Int,
    @param:DrawableRes val icon: Int,
) {
    TODAY(Route.Today, R.string.nav_tab_today, R.drawable.ic_tab_today),
    JOURNEY(Route.Journey, R.string.nav_tab_journey, R.drawable.ic_tab_journey),
    SETTINGS(Route.Settings, R.string.nav_tab_settings, R.drawable.ic_tab_settings),
}

@Composable
internal fun AppTabBar(selected: AppTab, onSelect: (AppTab) -> Unit) {
    val colors = SaimeTheme.colors
    NavigationBar(containerColor = colors.surface) {
        AppTab.entries.forEach { tab ->
            NavigationBarItem(
                selected = tab == selected,
                onClick = { onSelect(tab) },
                icon = { Icon(painterResource(tab.icon), contentDescription = null) },
                label = { Text(stringResource(tab.label), style = MaterialTheme.typography.labelMedium) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = colors.sproutDeep,
                    selectedTextColor = colors.text,
                    indicatorColor = colors.sprout.soft(),
                    unselectedIconColor = colors.textMuted,
                    unselectedTextColor = colors.textMuted,
                ),
            )
        }
    }
}
