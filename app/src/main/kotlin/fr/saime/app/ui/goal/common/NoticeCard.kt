package fr.saime.app.ui.goal.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import fr.saime.app.ui.components.SaimeCard
import fr.saime.app.ui.theme.Dimens
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing

/** Ce qui ne va pas sur la page d'un objectif, et de quoi le réparer. */
@Composable
internal fun NoticeCard(title: String, text: String, action: @Composable () -> Unit = {}) {
    val colors = SaimeTheme.colors
    SaimeCard(Modifier.fillMaxWidth()) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Warning, contentDescription = null, Modifier.size(Dimens.icon), tint = colors.coral)
            Text(title, color = colors.text, style = MaterialTheme.typography.titleMedium)
        }
        Text(text, color = colors.text, style = MaterialTheme.typography.bodyMedium)
        action()
    }
}
