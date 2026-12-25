package fr.saime.app.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import fr.saime.app.ui.theme.Dimens
import fr.saime.app.ui.theme.PillShape
import fr.saime.app.ui.theme.soft
import fr.saime.app.ui.theme.visuals
import fr.saime.domain.model.GoalId

/**
 * Icône d'un objectif dans un rond à sa couleur. Décorative : le nom de l'objectif l'accompagne toujours. [icon] en
 * montre une plus précise, par exemple celle d'un type de séance.
 */
@Composable
fun GoalIcon(goal: GoalId, modifier: Modifier = Modifier, @DrawableRes icon: Int = goal.visuals.icon) {
    val visuals = goal.visuals
    Box(
        modifier = modifier
            .size(Dimens.iconLarge)
            .background(visuals.color.soft(), PillShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            modifier = Modifier.size(Dimens.icon),
            tint = visuals.color,
        )
    }
}
