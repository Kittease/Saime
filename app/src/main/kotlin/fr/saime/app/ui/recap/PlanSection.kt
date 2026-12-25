package fr.saime.app.ui.recap

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import fr.saime.app.R
import fr.saime.app.ui.components.GoalIcon
import fr.saime.app.ui.components.SaimeCard
import fr.saime.app.ui.components.SectionHeader
import fr.saime.app.ui.journey.dayAndMonth
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing
import fr.saime.app.ui.theme.visuals
import fr.saime.domain.engine.recap.PlanChoice
import fr.saime.domain.engine.recap.WeeklyPlan
import java.time.LocalDate

/** Le plan « si… alors… » pour la semaine du [planWeek] : un appui le retient, un autre le remplace. */
@Composable
internal fun PlanSection(choice: PlanChoice, planWeek: LocalDate, onChoose: (WeeklyPlan) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        SectionHeader(stringResource(R.string.recap_plan_title, planWeek.dayAndMonth()))
        Row(
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GoalIcon(choice.goal)
            Text(
                text = stringResource(
                    if (choice.open) R.string.recap_plan_intro else R.string.recap_plan_past,
                    stringResource(choice.goal.visuals.label),
                ),
                color = SaimeTheme.colors.text,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        if (choice.open) {
            Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                choice.plans.forEach { plan ->
                    PlanOption(plan, selected = plan == choice.chosen, onClick = { onChoose(plan) })
                }
            }
            if (choice.chosen != null) {
                Caption(
                    text = stringResource(
                        if (choice.reminderOn != null) R.string.recap_plan_saved_reminder else R.string.recap_plan_saved,
                    ),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        } else {
            choice.plans.forEach { plan -> SaimeCard(Modifier.fillMaxWidth()) { PlanText(plan) } }
        }
    }
}

@Composable
private fun PlanOption(plan: WeeklyPlan, selected: Boolean, onClick: () -> Unit) {
    SaimeCard(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                role = Role.RadioButton
                this.selected = selected
            },
        onClick = onClick,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // L'appui est celui de la carte entière.
            RadioButton(selected, onClick = null)
            PlanText(plan)
        }
    }
}

@Composable
private fun PlanText(plan: WeeklyPlan) =
    Text(plan.text, color = SaimeTheme.colors.text, style = MaterialTheme.typography.bodyLarge)
