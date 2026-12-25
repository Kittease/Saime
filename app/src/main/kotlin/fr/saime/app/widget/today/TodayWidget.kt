package fr.saime.app.widget.today

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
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
import fr.saime.app.ui.mascot.MascotBitmapRenderer
import fr.saime.app.ui.mascot.description
import fr.saime.app.ui.nav.AppLinks
import fr.saime.app.ui.theme.Dimens
import fr.saime.app.ui.theme.Spacing
import fr.saime.app.ui.theme.visuals
import fr.saime.app.widget.SaimeWidget
import fr.saime.app.widget.WidgetButton
import fr.saime.app.widget.WidgetCard
import fr.saime.app.widget.WidgetColors
import fr.saime.app.widget.WidgetSource
import fr.saime.app.widget.widgetText
import fr.saime.domain.engine.day.DayStage
import fr.saime.domain.engine.day.QuickAction
import fr.saime.domain.engine.day.TodayBoard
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

/**
 * Les trois mises en page, une par hauteur. [size] est le plus petit espace où chacune tient : le lanceur choisit la
 * plus grande qui rentre dans la place réelle.
 */
internal enum class TodayLayout(val size: DpSize, val ring: Dp, val mascot: Dp) {
    /** 4×1 : sans mascotte, boutons réduits à leur icône. */
    COMPACT(DpSize(250.dp, 40.dp), ring = 22.dp, mascot = 0.dp),

    /** 4×2. */
    STANDARD(DpSize(250.dp, 130.dp), ring = 28.dp, mascot = 72.dp),

    /** 4×3. */
    TALL(DpSize(250.dp, 216.dp), ring = 36.dp, mascot = 100.dp),
}

/** La journée entière et ses trois gestes les plus fréquents (conception §8). Un tap ailleurs ouvre Aujourd'hui. */
class TodayWidget @Inject constructor(source: WidgetSource) : SaimeWidget(source) {
    override val name = "today"
    override val receiver = TodayWidgetReceiver::class.java
    override val sizeMode = SizeMode.Responsive(TodayLayout.entries.map { it.size }.toSet())

    @Composable
    override fun Content(day: RefreshResult?, settings: Settings) {
        val context = LocalContext.current
        val size = LocalSize.current
        val layout = TodayLayout.entries.last { it.size.height <= size.height || it == TodayLayout.COMPACT }
        WidgetCard(onClick = actionStartActivity(AppLinks.intent(context, AppLinks.today()))) {
            when {
                day == null -> Message(R.string.widget_today_unavailable)
                day.today.goals.isEmpty() -> Message(R.string.today_no_goal)
                layout == TodayLayout.COMPACT -> Compact(day, layout)
                layout == TodayLayout.STANDARD -> Standard(day, layout)
                else -> Tall(day, layout)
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
private fun Compact(day: RefreshResult, layout: TodayLayout) {
    Row(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        Column(GlanceModifier.defaultWeight(), verticalAlignment = Alignment.CenterVertically) {
            Header(day, textSize = 14, flame = Dimens.iconSmall)
            Spacer(GlanceModifier.height(Spacing.xs))
            Rings(day.today, layout.ring)
        }
        Buttons(day.today) { goal ->
            Spacer(GlanceModifier.width(Spacing.xs))
            GoalButton(goal, GlanceModifier.width(CompactButtonWidth).fillMaxHeight(), compact = true)
        }
    }
}

@Composable
private fun Standard(day: RefreshResult, layout: TodayLayout) {
    Column(GlanceModifier.fillMaxSize()) {
        Row(GlanceModifier.fillMaxWidth().defaultWeight(), verticalAlignment = Alignment.CenterVertically) {
            MascotImage(day.mascot, layout.mascot)
            Spacer(GlanceModifier.width(Spacing.sm))
            Column(GlanceModifier.defaultWeight()) {
                Header(day, textSize = 18, flame = Dimens.icon)
                Spacer(GlanceModifier.height(Spacing.sm))
                Rings(day.today, layout.ring)
            }
        }
        Spacer(GlanceModifier.height(Spacing.xs))
        ButtonBar(day.today, height = 40.dp)
    }
}

@Composable
private fun Tall(day: RefreshResult, layout: TodayLayout) {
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
        Rings(day.today, layout.ring)
        Spacer(GlanceModifier.height(Spacing.sm))
        ButtonBar(day.today, height = 44.dp)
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

/** « 3/7 », avec une coche une fois la journée validée. */
@Composable
private fun Count(day: RefreshResult, textSize: Int, format: Int) {
    val today = day.today
    val resources = LocalContext.current.resources
    val description =
        resources.getString(R.string.day_gauge_description, today.metCount, today.activeCount, today.threshold)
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
private fun Rings(today: DaySummary, diameter: Dp) {
    Row(GlanceModifier.fillMaxWidth()) {
        today.goals.sortedBy { it.goal }.forEach { progress ->
            Box(GlanceModifier.defaultWeight(), contentAlignment = Alignment.Center) { WidgetRing(progress, diameter) }
        }
    }
}

@Composable
private fun ButtonBar(today: DaySummary, height: Dp) {
    Row(GlanceModifier.fillMaxWidth().height(height)) {
        var first = true
        Buttons(today) { goal ->
            if (!first) Spacer(GlanceModifier.width(Spacing.sm))
            first = false
            GoalButton(goal, GlanceModifier.defaultWeight().fillMaxHeight(), compact = false)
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
private fun GoalButton(progress: GoalProgress, modifier: GlanceModifier, compact: Boolean) {
    val context = LocalContext.current
    val action = progress.quickAction
    if (action == null) {
        val rest = progress.detail[ProgressDetail.DUE_STEP] == SportStepType.REST.name
        val text = if (rest) R.string.widget_today_rest else R.string.widget_today_session_done
        Done(context.getString(text), modifier, compact)
        return
    }
    val onClick = actionRunCallback<RunQuickAction>(actionParametersOf(RunQuickAction.Action to action.name))
    WidgetButton(context.getString(action.description), onClick, modifier) {
        if (compact) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (action != QuickAction.COMPLETE_SESSION) {
                    Text(context.getString(R.string.widget_today_plus), style = widgetText(WidgetColors.onAccent, 14))
                }
                Icon(progress.goal.visuals.icon, Dimens.iconSmall, WidgetColors.onAccent)
            }
        } else {
            Text(context.getString(action.label), maxLines = 1, style = widgetText(WidgetColors.onAccent, 13))
        }
    }
}

@Composable
private fun Done(text: String, modifier: GlanceModifier, compact: Boolean) {
    // Alignée sur la face des boutons voisins, qui ont une tranche dessous.
    Box(modifier.padding(bottom = Dimens.edge).semantics { contentDescription = text }) {
        Row(
            modifier = GlanceModifier.fillMaxSize().background(WidgetColors.outline).cornerRadius(Dimens.buttonCorner),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(R.drawable.ic_widget_check, Dimens.iconSmall, WidgetColors.sprout)
            if (!compact) {
                Spacer(GlanceModifier.width(Spacing.xs))
                Text(text, maxLines = 1, style = widgetText(WidgetColors.text, 13))
            }
        }
    }
}

@Composable
private fun Icon(icon: Int, size: Dp, color: ColorProvider) {
    Image(
        provider = ImageProvider(icon),
        contentDescription = null,
        modifier = GlanceModifier.size(size),
        colorFilter = ColorFilter.tint(color),
    )
}

private val RefreshResult.validated: Boolean
    get() = TodayBoard.of(today, player.chests).stage != DayStage.IN_PROGRESS

private val QuickAction.label: Int
    get() = when (this) {
        QuickAction.ADD_GLASS -> R.string.today_action_glass
        QuickAction.ADD_CHAPTER -> R.string.today_action_chapter
        QuickAction.COMPLETE_SESSION -> R.string.today_action_session
    }

private val QuickAction.description: Int
    get() = when (this) {
        QuickAction.ADD_GLASS -> R.string.widget_today_add_glass
        QuickAction.ADD_CHAPTER -> R.string.widget_today_add_chapter
        QuickAction.COMPLETE_SESSION -> R.string.widget_today_complete_session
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
