package fr.saime.app.ui.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.saime.app.R
import fr.saime.app.ui.components.DayGauge
import fr.saime.app.ui.components.SaimeButton
import fr.saime.app.ui.components.SaimeChip
import fr.saime.app.ui.components.SectionHeader
import fr.saime.app.ui.components.StreakBadge
import fr.saime.app.ui.components.XpBar
import fr.saime.app.ui.focus.FocusEntry
import fr.saime.app.ui.mascot.Mascot
import fr.saime.app.ui.mascot.MascotBubble
import fr.saime.app.ui.nav.AppNavigator
import fr.saime.app.ui.nav.Route
import fr.saime.app.ui.theme.Dimens
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing
import fr.saime.domain.engine.day.DayStage
import fr.saime.domain.engine.day.QuickAction
import fr.saime.domain.engine.day.shownStreak
import fr.saime.domain.engine.mascot.MascotSituation
import fr.saime.domain.engine.mascot.MascotState
import fr.saime.domain.model.DaySummary
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalProgress
import fr.saime.domain.usecase.RefreshResult
import fr.saime.domain.usecase.lastBedtime
import java.time.LocalDate

/** La journée en cours : série et niveau, mascotte, jauge, et une carte par objectif actif. */
@Composable
fun TodayScreen(navigator: AppNavigator) {
    val viewModel: TodayViewModel = hiltViewModel()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val refreshing by viewModel.refreshing.collectAsStateWithLifecycle()
    // Pas « resumed » : le volet de notifications ou une demande d'autorisation ne sont pas un retour sur l'écran.
    LifecycleStartEffect(viewModel) {
        viewModel.onShown()
        onStopOrDispose { viewModel.onHidden() }
    }
    // Rien avant le premier rafraîchissement, lancé à l'ouverture : des zéros provisoires seraient trompeurs.
    state?.let {
        TodayContent(it, refreshing, viewModel.gestures(navigator)) { FocusEntry { navigator.open(Route.Focus) } }
    }
}

/** Tout ce que l'on peut faire depuis l'écran. */
internal class TodayGestures(
    val refresh: () -> Unit,
    val open: (Route) -> Unit,
    val quickAction: (QuickAction) -> Unit,
    val openChest: (LocalDate) -> Unit,
    val closeChest: (LocalDate) -> Unit,
    val acceptSuggestion: (String) -> Unit,
    val dismissSuggestion: (String) -> Unit,
    val restoreUsageAccess: () -> Unit,
    val endPause: () -> Unit,
)

@Composable
private fun TodayViewModel.gestures(navigator: AppNavigator): TodayGestures {
    val context = LocalContext.current
    return remember(this, navigator, context) {
        TodayGestures(
            refresh = ::refresh,
            open = navigator::open,
            quickAction = ::onQuickAction,
            openChest = ::openChest,
            closeChest = ::closeChest,
            acceptSuggestion = ::acceptSuggestion,
            dismissSuggestion = ::dismissSuggestion,
            restoreUsageAccess = { context.startActivity(usageAccessSettings()) },
            endPause = ::endPause,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TodayContent(
    state: TodayUiState,
    refreshing: Boolean,
    gestures: TodayGestures,
    focusEntry: @Composable () -> Unit = {},
) {
    val board = state.board
    val listState = rememberLazyListState()
    KeepScrollOnReorder(listState, order = (board.remaining + board.achieved).map { it.goal })

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding(),
    ) {
        TodayHeader(state.day, dayValidated = board.stage != DayStage.IN_PROGRESS)
        PullToRefreshBox(refreshing, gestures.refresh, Modifier.weight(1f)) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                state = listState,
                contentPadding = PaddingValues(
                    start = Spacing.lg,
                    top = Spacing.sm,
                    end = Spacing.lg,
                    bottom = Spacing.xl,
                ),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                item(key = "mascot") { MascotRow(state.day.mascot, state.line.text, focusEntry) }
                if (state.day.today.paused) {
                    item(key = "pause") {
                        PauseCard(state.settings.pause?.until, gestures.endPause, Modifier.animatedIn(this))
                    }
                }
                if (state.day.today.activeCount == 0) {
                    item(key = "empty") { NoGoal(onChoose = { gestures.open(Route.GoalsSettings) }) }
                } else if (!state.day.today.paused) {
                    // En pause, il n'y a rien à valider : la carte de pause la remplace.
                    item(key = "gauge") { DaySection(state.day.today, board.stage) }
                }
                state.plan?.let { plan ->
                    item(key = "plan") { PlanCard(plan, Modifier.animatedIn(this)) }
                }
                items(state.openedChests + board.chestsToOpen, key = { "chest-${it.earnedOn}" }) { chest ->
                    ChestCard(
                        chest = chest,
                        onOpen = { gestures.openChest(chest.earnedOn) },
                        onClose = { gestures.closeChest(chest.earnedOn) },
                        modifier = Modifier.animatedIn(this),
                    )
                }
                items(state.suggestions, key = { "suggestion-${it.id}" }) { suggestion ->
                    SuggestionCard(
                        suggestion = suggestion,
                        today = state.day.today.date,
                        onAccept = { gestures.acceptSuggestion(suggestion.id) },
                        onDismiss = { gestures.dismissSuggestion(suggestion.id) },
                        modifier = Modifier.animatedIn(this),
                    )
                }
                items(board.remaining, key = { it.goal }) { GoalItem(it, state, gestures) }
                if (board.achieved.isNotEmpty()) {
                    item(key = "achieved") {
                        SectionHeader(
                            stringResource(R.string.today_achieved_title),
                            Modifier
                                .animatedIn(this)
                                .padding(top = Spacing.sm),
                        )
                    }
                }
                items(board.achieved, key = { it.goal }) { GoalItem(it, state, gestures) }
            }
        }
    }
}

@Composable
private fun LazyItemScope.GoalItem(progress: GoalProgress, state: TodayUiState, gestures: TodayGestures) {
    GoalCard(
        progress = progress,
        streak = state.day.run { today.shownStreak(progress.goal, streak.goals.getValue(progress.goal)) },
        settings = state.settings,
        onOpen = { gestures.open(Route.Goal(progress.goal)) },
        onQuickAction = gestures.quickAction,
        modifier = Modifier.animatedIn(this),
        onRestoreAccess = when (progress.goal) {
            GoalId.SCREEN_TIME -> gestures.restoreUsageAccess.takeIf { state.usageAccessLost }
            in state.healthAccessLost -> { { gestures.open(Route.SourcesSettings) } }
            else -> null
        },
        lastBedtime = state.day.lastBedtime.takeIf { progress.goal == GoalId.BEDTIME },
    )
}

/** Une carte qui change de groupe glisse jusqu'à sa nouvelle place. */
@Composable
private fun Modifier.animatedIn(scope: LazyItemScope): Modifier {
    val motion = SaimeTheme.motion
    return with(scope) {
        animateItem(
            fadeInSpec = motion.release(),
            placementSpec = motion.release(),
            fadeOutSpec = motion.release(),
        )
    }
}

/**
 * Une liste suit d'elle-même son premier élément visible : quand la carte du haut de l'écran descend chez les
 * objectifs atteints, elle emporterait tout le défilement avec elle.
 */
@Composable
private fun KeepScrollOnReorder(listState: LazyListState, order: List<Any>) {
    val shown = remember { mutableStateOf(order) }
    SideEffect {
        if (shown.value != order) {
            shown.value = order
            listState.requestScrollToItem(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset)
        }
    }
}

/** Série, gels, niveau et XP : toujours visibles, pour voir la flamme s'allumer d'où que l'on soit dans la liste. */
@Composable
private fun TodayHeader(day: RefreshResult, dayValidated: Boolean) {
    val freezes = day.streak.freezeStock
    val freezesDescription = pluralStringResource(R.plurals.today_freezes_description, freezes, freezes)
    // La barre d'XP passe à la ligne si la police agrandie ne lui laisse plus la place de son texte.
    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        StreakBadge(day.streak.current, lit = dayValidated)
        SaimeChip(
            text = freezes.toString(),
            modifier = Modifier.clearAndSetSemantics { contentDescription = freezesDescription },
            icon = painterResource(R.drawable.ic_freeze),
        )
        XpBar(
            level = day.level.level,
            xpInLevel = day.level.xpInLevel,
            xpForNextLevel = day.level.xpForNextLevel,
            modifier = Modifier.weight(1f),
        )
    }
}

/** Le minuteur prend la place libre sous la bulle : les cartes d'objectifs ne descendent pas. */
@Composable
private fun MascotRow(mascot: MascotState, line: String, focusEntry: @Composable () -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(if (mascot.situation == MascotSituation.PERFECT) Modifier.perfectHalo() else Modifier) {
            Mascot(mascot.stage, mascot.mood, Modifier.size(Dimens.mascot))
        }
        Column(Modifier.weight(1f), Arrangement.spacedBy(Spacing.sm), Alignment.End) {
            MascotBubble(line, Modifier.align(Alignment.Start))
            focusEntry()
        }
    }
}

@Composable
private fun DaySection(today: DaySummary, stage: DayStage) {
    val colors = SaimeTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = when (stage) {
                    DayStage.IN_PROGRESS ->
                        stringResource(R.string.today_gauge_in_progress, today.metCount, today.threshold)
                    DayStage.VALIDATED -> stringResource(R.string.today_gauge_validated)
                    DayStage.PERFECT -> stringResource(R.string.today_gauge_perfect)
                },
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() },
                color = colors.text,
                style = MaterialTheme.typography.titleLarge,
            )
            // Avant la validation, ce compte sur 7 brouillerait celui sur 5.
            if (stage != DayStage.IN_PROGRESS) {
                Text(
                    text = stringResource(R.string.today_gauge_count, today.metCount, today.activeCount),
                    color = colors.textMuted,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
        DayGauge(today.metCount, today.threshold, today.activeCount)
    }
}

@Composable
private fun NoGoal(onChoose: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        Text(
            stringResource(R.string.today_no_goal),
            color = SaimeTheme.colors.text,
            style = MaterialTheme.typography.bodyLarge,
        )
        SaimeButton(stringResource(R.string.today_choose_goals), onChoose)
    }
}
