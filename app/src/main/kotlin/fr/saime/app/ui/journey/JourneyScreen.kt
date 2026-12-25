package fr.saime.app.ui.journey

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.saime.app.R
import fr.saime.app.ui.components.SaimeCard
import fr.saime.app.ui.components.SectionHeader
import fr.saime.app.ui.journey.badges.BadgesSection
import fr.saime.app.ui.nav.AppNavigator
import fr.saime.app.ui.nav.PageScaffold
import fr.saime.app.ui.nav.Route
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing
import fr.saime.domain.engine.recap.WeeklyRecap
import java.time.LocalDate

/** Le chemin parcouru : niveau, série, calendrier, séries par objectif, badges et bilans passés. */
@Composable
fun JourneyScreen(navigator: AppNavigator) {
    val viewModel: JourneyViewModel = hiltViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    // Hors du contenu, absent le temps de la première lecture : le défilement se retrouve en revenant sur l'onglet.
    val listState = rememberLazyListState()
    PageScaffold(stringResource(R.string.nav_tab_journey)) { padding ->
        state?.let {
            JourneyContent(
                state = it,
                onPreviousMonth = viewModel::showPreviousMonth,
                onNextMonth = viewModel::showNextMonth,
                onRecapClick = { recap -> navigator.open(Route.Recap(recap.weekStart)) },
                padding = padding,
                listState = listState,
            )
        }
    }
}

@Composable
internal fun JourneyContent(
    state: JourneyState,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onRecapClick: (WeeklyRecap) -> Unit,
    padding: PaddingValues = PaddingValues(),
    listState: LazyListState = rememberLazyListState(),
) {
    var openDate by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    val direction = LocalLayoutDirection.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        state = listState,
        contentPadding = PaddingValues(
            start = padding.calculateStartPadding(direction) + Spacing.lg,
            top = padding.calculateTopPadding() + Spacing.sm,
            end = padding.calculateEndPadding(direction) + Spacing.lg,
            bottom = padding.calculateBottomPadding() + Spacing.xl,
        ),
        verticalArrangement = Arrangement.spacedBy(Spacing.lg),
    ) {
        item(key = "level") { LevelCard(state.level, state.mood) }
        item(key = "streak") { StreakCard(state.streak, state.daysToNextFreeze, state.commitment) }
        item(key = "calendar") {
            CalendarCard(state.calendar, onPreviousMonth, onNextMonth, onDayClick = { openDate = it.date })
        }
        if (state.goalStreaks.isNotEmpty()) {
            item(key = "goals-title") { SectionHeader(stringResource(R.string.journey_goal_streaks)) }
            item(key = "goals") { GoalStreaksCard(state.goalStreaks) }
        }
        item(key = "badges") { BadgesSection(state.badges) }
        item(key = "recaps-title") { SectionHeader(stringResource(R.string.journey_recaps)) }
        if (state.recaps.isEmpty()) {
            item(key = "recaps-empty") {
                Text(
                    text = stringResource(R.string.journey_recaps_empty),
                    color = SaimeTheme.colors.textMuted,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        items(state.recaps, key = { it.weekStart.toString() }) { recap ->
            RecapCard(recap, onClick = { onRecapClick(recap) })
        }
    }

    // Relu dans l'état : le détail d'aujourd'hui suit les rafraîchissements.
    val open = state.calendar.weeks.flatten().find { it != null && it.date == openDate }
    open?.summary?.let { DayDetailSheet(it, open.status, state.appLabels, onDismiss = { openDate = null }) }
}

@Composable
private fun RecapCard(recap: WeeklyRecap, onClick: () -> Unit) {
    val validated = recap.validated
    SaimeCard(Modifier.fillMaxWidth(), onClick = onClick) {
        Text(
            text = stringResource(
                R.string.journey_recap_title,
                recap.weekStart.dayAndMonth(),
                recap.weekStart.plusDays(6).dayAndMonth(),
            ),
            color = SaimeTheme.colors.text,
            style = MaterialTheme.typography.titleSmall,
        )
        Text(
            text = if (validated.counted == 0) {
                stringResource(R.string.journey_recap_paused)
            } else {
                pluralStringResource(
                    R.plurals.journey_recap_validated,
                    validated.reached,
                    validated.reached,
                    validated.elapsed,
                    recap.xp,
                )
            },
            color = SaimeTheme.colors.textMuted,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}
