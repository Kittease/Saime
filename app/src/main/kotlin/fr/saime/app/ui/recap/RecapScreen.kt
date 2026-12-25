package fr.saime.app.ui.recap

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.saime.app.R
import fr.saime.app.ui.components.SectionHeader
import fr.saime.app.ui.journey.dayAndMonth
import fr.saime.app.ui.mascot.Mascot
import fr.saime.app.ui.mascot.MascotBubble
import fr.saime.app.ui.nav.AppNavigator
import fr.saime.app.ui.nav.PageScaffold
import fr.saime.app.ui.theme.Dimens
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing
import fr.saime.domain.engine.recap.WeekPhase
import fr.saime.domain.engine.recap.WeeklyPlan
import fr.saime.domain.model.MascotMood
import fr.saime.domain.model.PlantStage
import java.time.LocalDate

/** Bilan d'une semaine, et plan à suivre la suivante. [weekStart] est son lundi, ou à défaut l'un de ses jours. */
@Composable
fun RecapScreen(weekStart: LocalDate, navigator: AppNavigator) {
    val viewModel = hiltViewModel<RecapViewModel, RecapViewModel.Factory> { it.create(weekStart) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val title = state?.let { stringResource(R.string.nav_recap_title, it.recap.weekStart.dayAndMonth()) }
    PageScaffold(title.orEmpty(), onBack = navigator::back) { padding ->
        state?.let { RecapContent(it, viewModel::choosePlan, padding) }
    }
}

@Composable
internal fun RecapContent(
    state: RecapState,
    onChoosePlan: (WeeklyPlan) -> Unit,
    padding: PaddingValues = PaddingValues(),
) {
    val recap = state.recap
    val empty = recap.goals.isEmpty()
    val direction = LocalLayoutDirection.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = padding.calculateStartPadding(direction) + Spacing.lg,
            top = padding.calculateTopPadding() + Spacing.sm,
            end = padding.calculateEndPadding(direction) + Spacing.lg,
            bottom = padding.calculateBottomPadding() + Spacing.xl,
        ),
        verticalArrangement = Arrangement.spacedBy(Spacing.lg),
    ) {
        item(key = "mascot") {
            MascotRow(
                text = when {
                    state.phase == WeekPhase.UPCOMING -> stringResource(R.string.recap_upcoming)
                    empty -> stringResource(R.string.recap_empty)
                    else -> recap.message
                },
                stage = state.stage,
                mood = state.mood,
            )
        }
        if (!empty) {
            item(key = "week") { WeekCard(recap, inProgress = state.phase == WeekPhase.IN_PROGRESS) }
            if (recap.bestProgress != null || recap.weakest != null) {
                item(key = "highlights") { HighlightsCard(recap) }
            }
            item(key = "goals-title") { SectionHeader(stringResource(R.string.recap_goals)) }
            item(key = "goals") { GoalsCard(recap.goals) }
        }
        state.plan?.let { plan ->
            item(key = "plan") { PlanSection(plan, recap.weekStart.plusWeeks(1), onChoosePlan) }
        }
    }
}

@Composable
private fun MascotRow(text: String, stage: PlantStage, mood: MascotMood) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Mascot(stage, mood, Modifier.size(Dimens.mascot))
        MascotBubble(text, Modifier.weight(1f, fill = false))
    }
}

/** Une légende sous des chiffres ou des choix. */
@Composable
internal fun Caption(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, color = SaimeTheme.colors.textMuted, style = MaterialTheme.typography.bodyMedium)
}
