package fr.saime.app.widget.today

import android.content.Context
import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.Text
import androidx.glance.unit.ColorProvider
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import fr.saime.app.R
import fr.saime.app.sync.goalsWithoutAccess
import fr.saime.app.ui.goal.common.volume
import fr.saime.app.ui.mascot.MascotBitmapRenderer
import fr.saime.app.ui.mascot.description
import fr.saime.app.ui.nav.AppLinks
import fr.saime.app.ui.theme.Dimens
import fr.saime.app.ui.theme.Spacing
import fr.saime.app.ui.theme.visuals
import fr.saime.app.ui.today.quickActionLabel
import fr.saime.app.widget.SaimeWidget
import fr.saime.app.widget.WidgetButton
import fr.saime.app.widget.WidgetCard
import fr.saime.app.widget.WidgetColors
import fr.saime.app.widget.WidgetSource
import fr.saime.app.widget.described
import fr.saime.app.widget.widgetText
import fr.saime.domain.engine.day.DayStage
import fr.saime.domain.engine.day.QuickAction
import fr.saime.domain.engine.day.TodayBoard
import fr.saime.domain.engine.day.customGlassMl
import fr.saime.domain.engine.day.quickAction
import fr.saime.domain.engine.mascot.MascotState
import fr.saime.domain.model.DaySummary
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalProgress
import fr.saime.domain.model.ProgressDetail
import fr.saime.domain.model.Settings
import fr.saime.domain.model.SportStepType
import fr.saime.domain.usecase.ReadingActions
import fr.saime.domain.usecase.RefreshResult
import fr.saime.domain.usecase.SportActions
import fr.saime.domain.usecase.WaterActions
import javax.inject.Inject

/** Les trois mises en page. [minHeight] est la hauteur à partir de laquelle chacune tient, marges comprises. */
internal enum class TodayLayout(val minHeight: Dp, val ring: Dp, val mascot: Dp) {
    /** 4×1 : sans mascotte, boutons réduits à leur icône. */
    COMPACT(0.dp, ring = 22.dp, mascot = 0.dp),

    /** 4×2. */
    STANDARD(130.dp, ring = 28.dp, mascot = 72.dp),

    /** 4×3. */
    TALL(216.dp, ring = 36.dp, mascot = 100.dp),
}

/** La journée entière et ses trois gestes les plus fréquents (conception §8). Un tap ailleurs ouvre Aujourd'hui. */
class TodayWidget @Inject constructor(source: WidgetSource) : SaimeWidget(source) {
    override val name = "today"
    override val receiver = TodayWidgetReceiver::class.java

    // Pas Responsive : au redimensionnement, le lanceur de HyperOS passe seul d'une taille à l'autre et perd du contenu.
    override val sizeMode = SizeMode.Exact

    @Composable
    override fun Content(day: RefreshResult?, settings: Settings) {
        val context = LocalContext.current
        val height = LocalSize.current.height
        val layout = TodayLayout.entries.last { height >= it.minHeight }
        WidgetCard(onClick = actionStartActivity(AppLinks.intent(context, AppLinks.today()))) {
            when {
                day == null -> Message(R.string.widget_today_unavailable)
                day.today.goals.isEmpty() -> Message(R.string.today_no_goal)
                layout == TodayLayout.COMPACT -> Compact(day, settings, layout)
                layout == TodayLayout.STANDARD -> Standard(day, settings, layout)
                else -> Tall(day, settings, layout)
            }
        }
    }
}

@Composable
private fun Message(text: Int) {
    Box(GlanceModifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(LocalContext.current.getString(text), style = widgetText(WidgetColors.textMuted, 14))
    }
}

@Composable
private fun Compact(day: RefreshResult, settings: Settings, layout: TodayLayout) {
    Row(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        Column(GlanceModifier.defaultWeight(), verticalAlignment = Alignment.CenterVertically) {
            Header(day, textSize = 14, flame = Dimens.iconSmall)
            Spacer(GlanceModifier.height(Spacing.xs))
            Rings(day, layout.ring)
        }
        Buttons(day.today) { goal ->
            Spacer(GlanceModifier.width(Spacing.xs))
            GoalButton(goal, settings, GlanceModifier.width(CompactButtonWidth).fillMaxHeight(), compact = true)
        }
    }
}

@Composable
private fun Standard(day: RefreshResult, settings: Settings, layout: TodayLayout) {
    Column(GlanceModifier.fillMaxSize()) {
        Row(GlanceModifier.fillMaxWidth().defaultWeight(), verticalAlignment = Alignment.CenterVertically) {
            MascotImage(day.mascot, layout.mascot)
            Spacer(GlanceModifier.width(Spacing.sm))
            Column(GlanceModifier.defaultWeight()) {
                Header(day, textSize = 18, flame = Dimens.icon)
                Spacer(GlanceModifier.height(Spacing.sm))
                Rings(day, layout.ring)
            }
        }
        Spacer(GlanceModifier.height(Spacing.xs))
        ButtonBar(day.today, settings, height = 40.dp)
    }
}

@Composable
private fun Tall(day: RefreshResult, settings: Settings, layout: TodayLayout) {
    Column(GlanceModifier.fillMaxSize()) {
        Row(GlanceModifier.fillMaxWidth().defaultWeight(), verticalAlignment = Alignment.CenterVertically) {
            MascotImage(day.mascot, layout.mascot)
            Spacer(GlanceModifier.width(Spacing.lg))
            Column(GlanceModifier.defaultWeight()) {
                Streak(day, textSize = 24, flame = Dimens.iconLarge)
                Spacer(GlanceModifier.height(Spacing.xs))
                Count(day, textSize = 18, R.string.widget_today_count)
            }
        }
        Rings(day, layout.ring)
        Spacer(GlanceModifier.height(Spacing.sm))
        ButtonBar(day.today, settings, height = 44.dp)
    }
}

@Composable
private fun MascotImage(mascot: MascotState, size: Dp) {
    val context = LocalContext.current
    val sizePx = context.resources.px(size)
    val image = remember(mascot.stage, mascot.mood, sizePx) {
        ImageProvider(MascotBitmapRenderer.render(mascot.stage, mascot.mood, sizePx))
    }
    Image(image, context.getString(mascot.mood.description), GlanceModifier.size(size))
}

/** La série à gauche, le compte des objectifs à droite. */
@Composable
private fun Header(day: RefreshResult, textSize: Int, flame: Dp) {
    Row(
        modifier = GlanceModifier.fillMaxWidth().padding(horizontal = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Streak(day, textSize, flame)
        Spacer(GlanceModifier.defaultWeight())
        Count(day, textSize, R.string.today_gauge_count)
    }
}

/** La flamme est grise tant que la journée n'est pas validée, comme dans l'application. */
@Composable
private fun Streak(day: RefreshResult, textSize: Int, flame: Dp) {
    val days = day.streak.current
    val lit = day.validated
    val description = LocalContext.current.resources.getQuantityString(R.plurals.streak_badge_description, days, days)
    Row(
        modifier = GlanceModifier.semantics { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            Icon(R.drawable.ic_flame_outer, flame, if (lit) WidgetColors.coral else WidgetColors.textMuted)
            Icon(R.drawable.ic_flame_inner, flame, if (lit) WidgetColors.sun else WidgetColors.outline)
        }
        Spacer(GlanceModifier.width(Spacing.xs))
        Text(
            text = days.toString(),
            maxLines = 1,
            style = widgetText(if (lit) WidgetColors.text else WidgetColors.textMuted, textSize),
        )
    }
}

/** « 3/7 », avec une coche une fois la journée validée ; « En pause » quand elle ne compte pas. */
@Composable
private fun Count(day: RefreshResult, textSize: Int, format: Int) {
    val today = day.today
    val resources = LocalContext.current.resources
    if (today.paused) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(R.drawable.ic_pause, textSize.dp, WidgetColors.textMuted)
            Spacer(GlanceModifier.width(Spacing.xs))
            Text(
                text = resources.getString(R.string.widget_today_paused),
                maxLines = 1,
                style = widgetText(WidgetColors.text, textSize),
            )
        }
        return
    }
    val description = resources.getQuantityString(
        R.plurals.day_gauge_description, today.metCount, today.metCount, today.activeCount, today.threshold,
    )
    Row(
        modifier = GlanceModifier.semantics { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (day.validated) {
            Icon(R.drawable.ic_widget_check, textSize.dp, WidgetColors.sprout)
            Spacer(GlanceModifier.width(Spacing.xs))
        }
        Text(
            text = resources.getString(format, today.metCount, today.activeCount),
            maxLines = 1,
            style = widgetText(WidgetColors.text, textSize),
        )
    }
}

/** Un anneau par objectif actif, répartis sur la largeur. */
@Composable
private fun Rings(day: RefreshResult, diameter: Dp) {
    val withoutAccess = day.goalsWithoutAccess
    Row(GlanceModifier.fillMaxWidth()) {
        day.today.goals.sortedBy { it.goal }.forEach { progress ->
            Box(GlanceModifier.defaultWeight(), contentAlignment = Alignment.Center) {
                WidgetRing(progress, diameter, accessLost = progress.goal in withoutAccess)
            }
        }
    }
}

@Composable
private fun ButtonBar(today: DaySummary, settings: Settings, height: Dp) {
    Row(GlanceModifier.fillMaxWidth().height(height)) {
        var first = true
        Buttons(today) { goal ->
            if (!first) Spacer(GlanceModifier.width(Spacing.sm))
            first = false
            GoalButton(goal, settings, GlanceModifier.defaultWeight().fillMaxHeight(), compact = false)
        }
    }
}

/** Les objectifs qui se saisissent d'un tap, s'ils sont actifs. */
@Composable
private inline fun Buttons(today: DaySummary, button: @Composable (GoalProgress) -> Unit) {
    ButtonOrder.mapNotNull { id -> today.goals.find { it.goal == id } }.forEach { button(it) }
}

private val ButtonOrder = listOf(GoalId.WATER, GoalId.READING, GoalId.SPORT)

/** Le bouton d'un objectif. Séance faite ou jour de repos : une case cochée, qui ne s'appuie pas. */
@Composable
private fun GoalButton(progress: GoalProgress, settings: Settings, modifier: GlanceModifier, compact: Boolean) {
    val context = LocalContext.current
    val action = progress.quickAction
    if (action == null) {
        val rest = progress.detail[ProgressDetail.DUE_STEP] == SportStepType.REST.name
        val text = if (rest) R.string.widget_today_rest else R.string.widget_today_session_done
        Done(context.getString(text), modifier, compact)
        return
    }
    val onClick = actionRunCallback<RunQuickAction>(actionParametersOf(RunQuickAction.Action to action.name))
    val description = context.resources.description(action, settings)
    if (!compact) {
        WidgetButton(context.resources.label(action, settings), description, onClick, modifier, textSize = 13)
        return
    }
    WidgetButton(onClick, modifier) {
        val session = action == QuickAction.COMPLETE_SESSION
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (!session) {
                Text(
                    text = context.getString(R.string.widget_today_plus),
                    modifier = GlanceModifier.described(description),
                    style = widgetText(WidgetColors.onAccent, 14),
                )
            }
            Icon(progress.goal.visuals.icon, Dimens.iconSmall, WidgetColors.onAccent, description.takeIf { session })
        }
    }
}

@Composable
private fun Done(text: String, modifier: GlanceModifier, compact: Boolean) {
    // Alignée sur la face des boutons voisins, qui ont une tranche dessous.
    Box(modifier.padding(bottom = Dimens.edge)) {
        Row(
            modifier = GlanceModifier.fillMaxSize().background(WidgetColors.outline).cornerRadius(Dimens.buttonCorner),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(R.drawable.ic_widget_check, Dimens.iconSmall, WidgetColors.sprout, text.takeIf { compact })
            if (!compact) {
                Spacer(GlanceModifier.width(Spacing.xs))
                Text(text, maxLines = 1, style = widgetText(WidgetColors.text, 13))
            }
        }
    }
}

@Composable
private fun Icon(icon: Int, size: Dp, color: ColorProvider, description: String? = null) {
    Image(
        provider = ImageProvider(icon),
        contentDescription = description,
        modifier = GlanceModifier.size(size),
        colorFilter = ColorFilter.tint(color),
    )
}

private val RefreshResult.validated: Boolean
    get() = TodayBoard.of(today, player.chests).stage != DayStage.IN_PROGRESS

/** « +33 cL » si le verre n'a pas la taille habituelle : le bouton est trop étroit pour « +1 verre (33 cL) ». */
private fun Resources.label(action: QuickAction, settings: Settings): String {
    val glass = settings.customGlassMl
    return if (action == QuickAction.ADD_GLASS && glass != null) {
        getString(R.string.widget_water_add, volume(glass.toDouble()))
    } else {
        quickActionLabel(action, settings)
    }
}

private fun Resources.description(action: QuickAction, settings: Settings): String = when (action) {
    QuickAction.ADD_GLASS -> getString(R.string.widget_water_add_description, volume(settings.glassSizeMl.toDouble()))
    QuickAction.ADD_CHAPTER -> getString(R.string.widget_today_add_chapter)
    QuickAction.COMPLETE_SESSION -> getString(R.string.widget_today_complete_session)
}

private val CompactButtonWidth = 38.dp

@AndroidEntryPoint
class TodayWidgetReceiver : GlanceAppWidgetReceiver() {
    @Inject lateinit var widget: TodayWidget

    override val glanceAppWidget: GlanceAppWidget get() = widget
}

/** Les boutons du widget. `RefreshDay`, lancé par l'action, redessine ensuite tous les widgets. */
class RunQuickAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val actions = EntryPointAccessors.fromApplication<Dependencies>(context)
        when (QuickAction.valueOf(requireNotNull(parameters[Action]))) {
            QuickAction.ADD_GLASS -> actions.water().addGlass()
            QuickAction.ADD_CHAPTER -> actions.reading().addChapter()
            QuickAction.COMPLETE_SESSION -> actions.sport().completeDueSession()
        }
    }

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Dependencies {
        fun water(): WaterActions
        fun reading(): ReadingActions
        fun sport(): SportActions
    }

    companion object {
        /** Nom d'une [QuickAction]. */
        val Action = ActionParameters.Key<String>("action")
    }
}
