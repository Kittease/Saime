package fr.saime.app.debug

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import fr.saime.app.ui.components.SaimeCard
import fr.saime.app.ui.components.SaimeChip
import fr.saime.app.ui.goal.common.GoalDetailScaffold
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing
import fr.saime.app.ui.theme.visuals
import fr.saime.domain.model.GoalId

/** Le gabarit de détail sur les vraies données, avec ses emplacements marqués. `--es goal STEPS` choisit l'objectif. */
@Composable
internal fun GoalDetailPage() {
    val requested = LocalActivity.current?.intent?.getStringExtra("goal")
    var goal by rememberSaveable {
        mutableStateOf(GoalId.entries.find { it.name == requested } ?: GoalId.WATER)
    }
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = Spacing.lg),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            GoalId.entries.forEach {
                SaimeChip(stringResource(it.visuals.label), selected = it == goal, onClick = { goal = it })
            }
        }
        GoalDetailScaffold(
            goalId = goal,
            onBack = {},
            load = { Unit },
            input = { state, _ -> Slot("Saisie du ${state.date}") },
            extra = { Slot("Complément propre à l'objectif") },
        )
    }
}

@Composable
private fun Slot(text: String) = SaimeCard(Modifier.fillMaxWidth()) {
    Text(text, color = SaimeTheme.colors.textMuted, style = MaterialTheme.typography.bodyMedium)
}
