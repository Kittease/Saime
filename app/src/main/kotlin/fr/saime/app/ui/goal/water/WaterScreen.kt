package fr.saime.app.ui.goal.water

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.saime.app.R
import fr.saime.app.ui.components.ButtonStyle
import fr.saime.app.ui.components.SaimeButton
import fr.saime.app.ui.components.SaimeCard
import fr.saime.app.ui.goal.common.GoalDetailScaffold
import fr.saime.app.ui.goal.common.volume
import fr.saime.app.ui.nav.AppNavigator
import fr.saime.app.ui.theme.Dimens
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing
import fr.saime.app.ui.theme.visuals
import fr.saime.domain.engine.day.Drink
import fr.saime.domain.engine.day.WaterDay
import fr.saime.domain.model.GoalId
import java.time.LocalDate

/** Détail de l'hydratation : les verres du jour, à ajouter ou à annuler. */
@Composable
fun WaterScreen(navigator: AppNavigator) {
    val viewModel = hiltViewModel<WaterViewModel>()
    GoalDetailScaffold(
        GoalId.WATER,
        onBack = navigator::back,
        input = { state ->
            val target = state.day.progress?.target
            if (target != null) WaterSection(viewModel, state.date, target)
        },
    )
}

@Composable
private fun WaterSection(viewModel: WaterViewModel, date: LocalDate, targetMl: Double) {
    val days = remember(viewModel, date, targetMl) { viewModel.day(date, targetMl) }
    val day by days.collectAsStateWithLifecycle(initialValue = null)
    day?.let {
        WaterInput(it, onAdd = { viewModel.addGlass(date) }, onUndo = { viewModel.undoLastGlass(date) })
    }
}

@Composable
internal fun WaterInput(day: WaterDay, onAdd: () -> Unit, onUndo: () -> Unit) {
    val resources = LocalResources.current
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        SaimeCard(Modifier.fillMaxWidth()) {
            GlassRow(day, Modifier.fillMaxWidth())
            Remaining(day)
        }
        SaimeButton(
            text = stringResource(R.string.water_add, resources.volume(day.glassSizeMl.toDouble())),
            onClick = onAdd,
            modifier = Modifier.fillMaxWidth(),
            icon = painterResource(GoalId.WATER.visuals.icon),
        )
        SaimeButton(
            text = stringResource(R.string.water_undo),
            onClick = onUndo,
            modifier = Modifier.fillMaxWidth(),
            style = ButtonStyle.QUIET,
            enabled = day.canUndo,
        )
        if (day.drinks.isNotEmpty()) {
            SaimeCard(Modifier.fillMaxWidth()) {
                day.drinks.forEach { drink -> key(drink.id) { DrinkLine(drink) } }
            }
        }
    }
}

/** « Encore 5 verres », puis une coche qui surgit dès que la cible est atteinte. */
@Composable
private fun Remaining(day: WaterDay) {
    val colors = SaimeTheme.colors
    val pop by animateFloatAsState(
        targetValue = if (day.reached) 1f else 0f,
        animationSpec = SaimeTheme.motion.release(),
        label = "reached",
    )
    Row(
        // Hauteur de la coche : les boutons ne bougent pas sous le doigt quand elle arrive.
        Modifier
            .fillMaxWidth()
            .heightIn(min = Dimens.icon),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (day.reached) {
            Icon(
                Icons.Rounded.CheckCircle,
                contentDescription = null,
                Modifier
                    .size(Dimens.icon)
                    .graphicsLayer {
                        scaleX = pop
                        scaleY = pop
                    },
                tint = colors.sprout,
            )
        }
        Text(
            if (day.reached) {
                stringResource(R.string.water_reached)
            } else {
                pluralStringResource(R.plurals.water_remaining, day.remaining, day.remaining)
            },
            color = colors.text,
            style = MaterialTheme.typography.titleMedium,
        )
    }
}

@Composable
private fun DrinkLine(drink: Drink) {
    val resources = LocalResources.current
    val time = stringResource(R.string.goal_value_time, drink.at.hour, drink.at.minute)
    Row(
        Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painterResource(GoalId.WATER.visuals.icon),
            contentDescription = null,
            Modifier.size(Dimens.iconSmall),
            tint = GoalId.WATER.visuals.color,
        )
        Text(
            if (drink.addedLater) stringResource(R.string.water_added_later, time) else time,
            Modifier.weight(1f),
            color = SaimeTheme.colors.text,
            style = MaterialTheme.typography.bodyLarge,
        )
        Text(
            resources.volume(drink.ml),
            color = SaimeTheme.colors.textMuted,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}
