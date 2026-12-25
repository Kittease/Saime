package fr.saime.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import fr.saime.app.ui.theme.PillShape
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.color
import fr.saime.app.ui.theme.icon
import fr.saime.app.ui.theme.soft
import fr.saime.domain.model.BadgeId

private const val CORE = 0.78f
private const val SYMBOL = 0.42f

/** Médaille d'un badge, grise tant qu'il n'est pas obtenu. Décorative : le nom du badge l'accompagne toujours. */
@Composable
fun BadgeMedal(badge: BadgeId, size: Dp, modifier: Modifier = Modifier, earned: Boolean = true) {
    val colors = SaimeTheme.colors
    val color = if (earned) badge.color else colors.outline
    Box(
        modifier = modifier
            .size(size)
            .background(color.soft(), PillShape),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(size * CORE)
                .background(color, PillShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(badge.icon),
                contentDescription = null,
                modifier = Modifier.size(size * SYMBOL),
                tint = if (earned) colors.onAccent else colors.textMuted,
            )
        }
    }
}
