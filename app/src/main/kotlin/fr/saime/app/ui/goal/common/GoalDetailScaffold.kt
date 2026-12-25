package fr.saime.app.ui.goal.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.saime.app.R
import fr.saime.app.ui.components.ChipTone
import fr.saime.app.ui.components.ProgressRing
import fr.saime.app.ui.components.SaimeCard
import fr.saime.app.ui.components.SaimeChip
import fr.saime.app.ui.components.SectionHeader
import fr.saime.app.ui.theme.Dimens
import fr.saime.app.ui.theme.RingSize
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing
import fr.saime.app.ui.theme.soft
import fr.saime.app.ui.theme.visuals
import fr.saime.domain.engine.history.GoalDay
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalProgress
import fr.saime.domain.model.GoalStatus
import java.time.LocalDate

/** Emplacement rempli par un objectif, empilé avec le reste de la page ; il reçoit la journée choisie. */
typealias GoalDetailSlot = @Composable ColumnScope.(GoalDetailState) -> Unit

/**
 * Le détail d'un objectif, commun aux sept : barre de titre à sa couleur, choix d'aujourd'hui ou d'hier, anneau,
 * saisie, statistiques et courbe. Chaque objectif n'apporte que ce qui lui est propre :
 *
 * ```
 * GoalDetailScaffold(
 *     GoalId.WATER,
 *     onBack = navigator::back,
 *     load = { state -> viewModel.day(state.date).collectAsStateWithLifecycle(null).value },
 *     input = { state, day -> SaimeButton("+1 verre", onClick = { viewModel.addGlass(state.date) }) },
 * )
 * ```
 *
 * La page ne s'affiche qu'une fois [load] prêt : une saisie arrivée après le reste le pousserait vers le bas.
 *
 * « Hier » n'est proposé que si une saisie pour hier compterait : la date de la saisie est toujours celle de l'état reçu.
 */
@Composable
fun <T : Any> GoalDetailScaffold(
    goalId: GoalId,
    onBack: () -> Unit,
    /** Ce que montre [input], `null` tant que ce n'est pas lu ; pas appelé si l'objectif est désactivé. */
    load: @Composable (GoalDetailState) -> T?,
    modifier: Modifier = Modifier,
    /** Sous l'anneau ; absent si l'objectif est désactivé. */
    input: @Composable ColumnScope.(GoalDetailState, T) -> Unit,
    /** En bas de la page, sous la courbe. */
    extra: GoalDetailSlot = {},
) {
    val viewModel = hiltViewModel<GoalDetailViewModel, GoalDetailViewModel.Factory>(key = goalId.name) {
        it.create(goalId)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    Scaffold(
        modifier = modifier,
        containerColor = SaimeTheme.colors.background,
        contentColor = SaimeTheme.colors.text,
        topBar = { GoalTopBar(goalId, onBack) },
    ) { padding ->
        // Rien d'autre que le fond avant le premier rafraîchissement, qui prend quelques millisecondes.
        state?.let { current ->
            GoalDetailBody(current, load, Modifier.padding(padding)) { loaded ->
                GoalDetailContent(
                    state = current,
                    onEditYesterday = viewModel::editYesterday,
                    onShowRange = viewModel::showRange,
                    onShowDay = viewModel::showDay,
                    input = { state -> loaded?.let { input(state, it) } },
                    extra = extra,
                )
            }
        }
    }
}

/**
 * La page défilante, montrée d'un seul coup, une fois [load] prêt.
 *
 * @param content reçoit `null` si l'objectif est désactivé.
 */
@Composable
internal fun <T : Any> GoalDetailBody(
    state: GoalDetailState,
    load: @Composable (GoalDetailState) -> T?,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.(T?) -> Unit,
) {
    val scroll = rememberScrollState()
    val enabled = state.day.progress != null
    val loaded = if (enabled) load(state) else null
    // Pas même une colonne vide : elle ramènerait en haut la position de défilement retrouvée au retour.
    if (enabled && loaded == null) return
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .then(modifier)
            .padding(Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.lg),
    ) {
        content(loaded)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GoalTopBar(goal: GoalId, onBack: () -> Unit) {
    val colors = SaimeTheme.colors
    val visuals = goal.visuals
    // Opaque : la page défile sous la barre.
    val container = visuals.color.soft().compositeOver(colors.background)
    TopAppBar(
        title = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(painterResource(visuals.icon), contentDescription = null, Modifier.size(Dimens.icon), visuals.color)
                Text(stringResource(visuals.label), style = MaterialTheme.typography.titleLarge)
            }
        },
        navigationIcon = {
            IconButton(onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.nav_back))
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = container, scrolledContainerColor = container),
    )
}

@Composable
internal fun ColumnScope.GoalDetailContent(
    state: GoalDetailState,
    onEditYesterday: (Boolean) -> Unit,
    onShowRange: (ChartRange) -> Unit,
    onShowDay: (LocalDate) -> Unit,
    input: GoalDetailSlot,
    extra: GoalDetailSlot,
) {
    if (state.history.yesterdayEditable) DayPicker(state.goal, state.isToday, onEditYesterday)
    // Changer de journée montre une autre mesure : l'anneau repart de zéro au lieu de reculer.
    key(state.date) { DayRing(state.goal, state.day, state.accessLost) }
    if (state.day.progress != null) input(state)

    SectionHeader(stringResource(R.string.goal_stats_title))
    GoalStats(state.streak)

    SectionHeader(stringResource(R.string.goal_chart_title)) {
        SaimeChip(
            stringResource(R.string.goal_chart_week),
            selected = state.range == ChartRange.WEEK,
            onClick = { onShowRange(ChartRange.WEEK) },
        )
        SaimeChip(
            stringResource(R.string.goal_chart_month),
            selected = state.range == ChartRange.MONTH,
            onClick = { onShowRange(ChartRange.MONTH) },
        )
    }
    SaimeCard(Modifier.fillMaxWidth()) {
        GoalChart(state.chart, state.range, state.chartDay, onShowDay)
    }
    extra(state)
}

@Composable
private fun ColumnScope.DayPicker(goal: GoalId, today: Boolean, onEditYesterday: (Boolean) -> Unit) {
    Row(
        Modifier.align(Alignment.CenterHorizontally),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        val evening = goal == GoalId.BEDTIME
        val todayLabel = if (evening) R.string.goal_evening_today else R.string.goal_day_today
        val yesterdayLabel = if (evening) R.string.goal_evening_yesterday else R.string.goal_day_yesterday
        SaimeChip(stringResource(todayLabel), selected = today, onClick = { onEditYesterday(false) })
        SaimeChip(stringResource(yesterdayLabel), selected = !today, onClick = { onEditYesterday(true) })
    }
}

@Composable
private fun ColumnScope.DayRing(goal: GoalId, day: GoalDay, accessLost: Boolean) {
    val resources = LocalResources.current
    val colors = SaimeTheme.colors
    val type = MaterialTheme.typography
    Column(
        Modifier.align(Alignment.CenterHorizontally),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        ProgressRing(day.ringFill, goal.visuals.color, size = RingSize.LARGE) {
            Column(
                Modifier.padding(horizontal = RingSize.LARGE.stroke + Spacing.sm),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    resources.ringValue(goal, day),
                    color = colors.text,
                    style = type.headlineLarge,
                    maxLines = 1,
                    autoSize = TextAutoSize.StepBased(type.bodySmall.fontSize, type.headlineLarge.fontSize),
                )
                resources.ringTarget(goal, day)?.let { target ->
                    Text(target, color = colors.textMuted, style = type.labelMedium, maxLines = 1)
                }
            }
        }
        if (accessLost) {
            SaimeChip(stringResource(R.string.today_status_no_access), tone = ChipTone.CORAL)
        } else {
            StatusChip(day.progress)
        }
    }
}

/** @param progress `null` si l'objectif est désactivé. */
@Composable
private fun StatusChip(progress: GoalProgress?) = when (progress?.status) {
    GoalStatus.MET ->
        SaimeChip(
            stringResource(R.string.goal_status_met),
            tone = ChipTone.SPROUT,
            icon = rememberVectorPainter(Icons.Rounded.Check),
        )
    GoalStatus.ON_TRACK -> SaimeChip(stringResource(R.string.goal_status_on_track), tone = ChipTone.SPROUT)
    GoalStatus.MISSED -> MissedChip(progress)
    GoalStatus.PENDING, GoalStatus.UNKNOWN -> SaimeChip(stringResource(progress.openLabel))
    null -> SaimeChip(stringResource(R.string.goal_status_disabled))
}
