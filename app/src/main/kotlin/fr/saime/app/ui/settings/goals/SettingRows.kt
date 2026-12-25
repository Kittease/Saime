package fr.saime.app.ui.settings.goals

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import fr.saime.app.R
import fr.saime.app.ui.components.ButtonStyle
import fr.saime.app.ui.components.SaimeButton
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing

/** Un nom et son interrupteur ; toute la ligne bascule. */
@Composable
internal fun SwitchRow(
    title: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: @Composable () -> Unit = {},
) {
    Row(
        modifier
            .fillMaxWidth()
            .toggleable(checked, enabled, Role.Switch, onValueChange = onChange),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon()
        Text(
            title,
            Modifier.weight(1f),
            color = SaimeTheme.colors.text,
            style = MaterialTheme.typography.titleMedium,
        )
        Switch(checked, onCheckedChange = null, enabled = enabled)
    }
}

/**
 * Une valeur entre ses deux boutons ; celui qui mènerait hors des bornes est éteint.
 *
 * @param subject ce que les boutons changent, pour le lecteur d'écran : « Par jour » seul ne dirait pas de quoi.
 */
@Composable
internal fun StepperRow(
    label: String,
    subject: String,
    value: String,
    canLower: Boolean,
    canRaise: Boolean,
    onStep: (up: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val lower = stringResource(R.string.goals_settings_lower_description, subject)
    val raise = stringResource(R.string.goals_settings_raise_description, subject)
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            Modifier
                .weight(1f)
                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        ) { LabelledValue(label, value) }
        SaimeButton(
            stringResource(R.string.goals_settings_lower),
            onClick = { onStep(false) },
            modifier = Modifier.semantics { contentDescription = lower },
            style = ButtonStyle.SECONDARY,
            enabled = canLower,
        )
        SaimeButton(
            stringResource(R.string.goals_settings_raise),
            onClick = { onStep(true) },
            modifier = Modifier.semantics { contentDescription = raise },
            style = ButtonStyle.SECONDARY,
            enabled = canRaise,
        )
    }
}

/** Une valeur qui se change ailleurs : fenêtre d'heure ou de date, autre page. */
@Composable
internal fun EditRow(
    label: String,
    value: String,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier,
    action: String = stringResource(R.string.goals_settings_change),
) {
    val description = stringResource(R.string.goals_settings_change_description, action, label)
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            Modifier
                .weight(1f)
                .semantics(mergeDescendants = true) {},
        ) { LabelledValue(label, value) }
        SaimeButton(
            action,
            onEdit,
            Modifier.semantics { contentDescription = description },
            style = ButtonStyle.SECONDARY,
        )
    }
}

@Composable
private fun LabelledValue(label: String, value: String) {
    Text(label, color = SaimeTheme.colors.textMuted, style = MaterialTheme.typography.labelMedium)
    Text(value, color = SaimeTheme.colors.text, style = MaterialTheme.typography.titleLarge)
}

@Composable
internal fun Explanation(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, color = SaimeTheme.colors.textMuted, style = MaterialTheme.typography.bodyMedium)
}
