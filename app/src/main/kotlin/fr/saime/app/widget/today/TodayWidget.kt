package fr.saime.app.widget.today

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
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
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import fr.saime.app.R
import fr.saime.app.sync.goalsWithoutAccess
import fr.saime.app.ui.nav.AppLinks
import fr.saime.app.widget.SaimeWidget
import fr.saime.app.widget.WidgetCard
import fr.saime.app.widget.WidgetColors
import fr.saime.app.widget.WidgetSource
import fr.saime.domain.engine.day.DayNotice
import fr.saime.domain.engine.day.DayStage
import fr.saime.domain.engine.day.QuickAction
import fr.saime.domain.engine.day.TodayBoard
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalProgress
import fr.saime.domain.model.Settings
import fr.saime.domain.time.Clock
import fr.saime.domain.usecase.ReadingActions
import fr.saime.domain.usecase.RefreshResult
import fr.saime.domain.usecase.SportActions
import fr.saime.domain.usecase.WaterActions
import javax.inject.Inject

/** Les trois mises en page. [minHeight] est la hauteur à partir de laquelle chacune tient. */
internal enum class TodayLayout(val minHeight: Dp) {
    /** 4×1 : ni mesures, ni jours passés. */
    COMPACT(0.dp),

    /** 4×2. */
    STANDARD(130.dp),

    /** 4×3. */
    TALL(216.dp),
}

/**
 * La journée entière et ses trois gestes les plus fréquents (conception §8). Un tap ailleurs ouvre Aujourd'hui. Les places
 * et les tailles sont celles du prototype, `prototypes/widget-aujourdhui`, entrée « Le cercle ».
 */
class TodayWidget @Inject constructor(source: WidgetSource, private val clock: Clock) : SaimeWidget(source) {
    override val name = "today"
    override val receiver = TodayWidgetReceiver::class.java

    // Pas Responsive : au redimensionnement, le lanceur de HyperOS passe seul d'une taille à l'autre et perd du contenu.
    override val sizeMode = SizeMode.Exact

    @Composable
    override fun Content(day: RefreshResult?, settings: Settings) {
        val context = LocalContext.current
        val height = LocalSize.current.height
        val layout = TodayLayout.entries.last { height >= it.minHeight }
        // Le panneau de gauche touche les bords.
        WidgetCard(onClick = actionStartActivity(AppLinks.intent(context, AppLinks.today())), padding = 0.dp) {
            if (day == null || day.today.goals.isEmpty()) {
                Message(if (day == null) R.string.widget_today_unavailable else R.string.today_no_goal)
                return@WidgetCard
            }
            val notice = DayNotice.of(day.today, day.streak, clock.now().atZone(clock.zone()).toLocalTime())
            when (layout) {
                TodayLayout.COMPACT -> Compact(day, notice, settings, height)
                TodayLayout.STANDARD -> Standard(day, notice, settings, height)
                TodayLayout.TALL -> Tall(day, notice, settings, height)
            }
        }
    }
}

@Composable
private fun Message(text: Int) {
    Box(GlanceModifier.fillMaxSize().padding(10.dp), contentAlignment = Alignment.Center) {
        Text(LocalContext.current.getString(text), style = todayText(WidgetColors.textMuted, 14))
    }
}

@Composable
private fun Compact(day: RefreshResult, notice: DayNotice, settings: Settings, height: Dp) {
    Row(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        CompactPanel(day, notice, height)
        Column(GlanceModifier.width(72.dp).padding(start = 6.dp)) {
            Streak(day, textSize = 16, flame = 20.dp, color = WidgetColors.textMuted, heart = WidgetColors.outline)
            Spacer(GlanceModifier.height(4.dp))
            CompactNotice(notice, accessLost = day.goalsWithoutAccess.isNotEmpty())
        }
        Row(GlanceModifier.defaultWeight().fillMaxHeight().padding(top = 8.dp, end = 8.dp, bottom = 8.dp)) {
            day.today.tiles.forEachIndexed { index, goal ->
                if (index > 0) Spacer(GlanceModifier.width(5.dp))
                // « chapitres » demande plus de place que les deux autres légendes.
                val width = if (goal.goal == GoalId.READING) GlanceModifier.width(57.dp) else GlanceModifier.defaultWeight()
                NarrowTile(goal, settings, width.fillMaxHeight())
            }
        }
    }
}

/** L'étiquette du cercle, en texte. Les mesures ne sont pas montrées : un accès manquant se signale ici. */
@Composable
private fun CompactNotice(notice: DayNotice, accessLost: Boolean) {
    val resources = LocalContext.current.resources
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (accessLost) {
            WidgetIcon(R.drawable.ic_widget_alert, 12.dp, WidgetColors.coral, resources.getString(R.string.today_status_no_access))
        } else if ((notice as? DayNotice.Remaining)?.urgent == true) {
            Box(GlanceModifier.size(8.dp).background(WidgetColors.coral).cornerRadius(4.dp)) {}
            Spacer(GlanceModifier.width(4.dp))
        }
        Text(
            text = resources.text(notice),
            // « Hors de portée » est la seule à passer sur deux lignes.
            maxLines = if (notice == DayNotice.OutOfReach) 2 else 1,
            style = todayText(WidgetColors.text, 12),
        )
    }
}

@Composable
private fun Standard(day: RefreshResult, notice: DayNotice, settings: Settings, height: Dp) {
    val tiles = day.today.tiles
    val measures = day.today.measures
    Row(GlanceModifier.fillMaxSize()) {
        DayPanel(day, notice, PanelLook.STANDARD, height)
        Spacer(GlanceModifier.width(9.dp))
        if (tiles.isNotEmpty()) {
            Tiles(tiles, settings, TileLook.STANDARD, 5.dp, GlanceModifier.defaultWeight().fillMaxHeight().padding(vertical = 10.dp))
            Spacer(GlanceModifier.width(8.dp))
        }
        if (measures.isNotEmpty()) {
            val width = if (tiles.isEmpty()) GlanceModifier.defaultWeight() else GlanceModifier.width(57.dp)
            Column(width.fillMaxHeight().padding(vertical = 11.dp)) {
                measures.forEachIndexed { index, goal ->
                    if (index > 0) Spacer(GlanceModifier.defaultWeight())
                    Measure(goal, goal.goal in day.goalsWithoutAccess, 11, 12.dp, GlanceModifier.fillMaxWidth())
                }
            }
            Spacer(GlanceModifier.width(10.dp))
        }
    }
}

@Composable
private fun Tall(day: RefreshResult, notice: DayNotice, settings: Settings, height: Dp) {
    val tiles = day.today.tiles
    val measures = day.today.measures
    Row(GlanceModifier.fillMaxSize()) {
        DayPanel(day, notice, PanelLook.TALL, height)
        Column(GlanceModifier.defaultWeight().fillMaxHeight().padding(10.dp)) {
            if (tiles.isNotEmpty()) {
                Tiles(tiles, settings, TileLook.TALL, 6.dp, GlanceModifier.defaultWeight().fillMaxWidth())
            }
            measures.chunked(2).forEachIndexed { index, pair ->
                if (tiles.isNotEmpty() || index > 0) Spacer(GlanceModifier.height(10.dp))
                Row(GlanceModifier.fillMaxWidth().padding(horizontal = 2.dp)) {
                    pair.forEachIndexed { column, goal ->
                        if (column > 0) Spacer(GlanceModifier.width(12.dp))
                        Measure(goal, goal.goal in day.goalsWithoutAccess, 13, 14.dp, GlanceModifier.defaultWeight())
                    }
                }
            }
        }
    }
}

@Composable
private fun Tiles(goals: List<GoalProgress>, settings: Settings, look: TileLook, gap: Dp, modifier: GlanceModifier) {
    Column(modifier) {
        goals.forEachIndexed { index, goal ->
            if (index > 0) Spacer(GlanceModifier.height(gap))
            WideTile(goal, settings, look, GlanceModifier.fillMaxWidth().defaultWeight())
        }
    }
}

@Composable
internal fun WidgetIcon(icon: Int, size: Dp, color: ColorProvider, description: String? = null) {
    Image(
        provider = ImageProvider(icon),
        contentDescription = description,
        modifier = GlanceModifier.size(size),
        colorFilter = ColorFilter.tint(color),
    )
}

/**
 * Texte du widget, en graisse normale : c'est ce que HyperOS affiche même quand on demande du gras. Il suit la taille de police
 * du téléphone jusqu'à [MAX_FONT_SCALE] ; au-delà, il serait coupé.
 */
@Composable
internal fun todayText(color: ColorProvider, size: Int): TextStyle {
    val scale = LocalContext.current.resources.configuration.fontScale
    return TextStyle(color = color, fontSize = (size * minOf(1f, MAX_FONT_SCALE / scale)).sp)
}

internal val RefreshResult.validated: Boolean
    get() = TodayBoard.of(today, player.chests).stage != DayStage.IN_PROGRESS

private const val MAX_FONT_SCALE = 1.1f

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
