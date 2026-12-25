package fr.saime.app.widget.today

import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.action.actionRunCallback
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
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.Text
import androidx.glance.unit.ColorProvider
import fr.saime.app.R
import fr.saime.app.ui.goal.common.volume
import fr.saime.app.ui.theme.Dimens
import fr.saime.app.ui.theme.visuals
import fr.saime.app.widget.WidgetColors
import fr.saime.domain.engine.day.QuickAction
import fr.saime.domain.engine.day.isAchieved
import fr.saime.domain.engine.day.quickAction
import fr.saime.domain.model.DaySummary
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalProgress
import fr.saime.domain.model.ProgressDetail
import fr.saime.domain.model.Settings
import fr.saime.domain.model.SportStepType
import kotlin.math.roundToInt

/** Les objectifs qui se saisissent d'un tap, s'ils sont actifs. L'eau, la plus utilisée, est en bas ou à droite. */
internal val DaySummary.tiles: List<GoalProgress>
    get() = TileOrder.mapNotNull { id -> goals.find { it.goal == id } }

private val TileOrder = listOf(GoalId.SPORT, GoalId.READING, GoalId.WATER)

/** Tailles du contenu d'une tuile large, tout sur une rangée. */
internal enum class TileLook(val padding: Dp, val icon: Dp, val gap: Dp, val value: Int, val caption: Int) {
    STANDARD(padding = 10.dp, icon = 20.dp, gap = 8.dp, value = 14, caption = 11),
    TALL(padding = 12.dp, icon = 24.dp, gap = 11.dp, value = 16, caption = 12),
}

/** Icône, valeur et légende, puis ce que fera un appui. */
@Composable
internal fun WideTile(progress: GoalProgress, settings: Settings, look: TileLook, modifier: GlanceModifier) {
    val resources = LocalContext.current.resources
    Tile(progress, modifier) {
        Row(
            modifier = GlanceModifier.fillMaxSize().padding(horizontal = look.padding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TileIcon(progress, settings, look.icon)
            Spacer(GlanceModifier.width(look.gap))
            Column(GlanceModifier.defaultWeight()) {
                TileText(resources.value(progress), look.value, progress)
                TileText(resources.caption(progress), look.caption, progress)
            }
            TileSign(progress, look.icon * SIGN_SHARE)
        }
    }
}

/** La même en 4×1 : icône et signe en haut, texte en bas. */
@Composable
internal fun NarrowTile(progress: GoalProgress, settings: Settings, modifier: GlanceModifier) {
    val resources = LocalContext.current.resources
    Tile(progress, modifier) {
        Column(GlanceModifier.fillMaxSize().padding(start = 6.dp, top = 5.dp, end = 5.dp, bottom = 4.dp)) {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TileIcon(progress, settings, 16.dp)
                Spacer(GlanceModifier.defaultWeight())
                TileSign(progress, 16.dp * SIGN_SHARE)
            }
            Spacer(GlanceModifier.defaultWeight())
            TileText(resources.value(progress), 12, progress)
            // « sur 1,75 L » ne tiendrait pas.
            val water = progress.goal == GoalId.WATER
            TileText(if (water) resources.getString(R.string.widget_water_caption) else resources.caption(progress), 10, progress)
        }
    }
}

/**
 * Le fond à tranche d'un objectif : il se remplit vers la droite, et prend toute sa couleur une fois l'objectif atteint. Séance
 * faite ou jour de repos : la tuile ne s'appuie pas.
 */
@Composable
private fun Tile(progress: GoalProgress, modifier: GlanceModifier, content: @Composable () -> Unit) {
    val achieved = progress.isAchieved
    val color = progress.goal.visuals.color
    val edge = if (achieved) {
        WidgetColors.blend(0.68f, { color }) { Color.Black }
    } else {
        WidgetColors.blend(0.4f, { color }) { it.outline }
    }
    val button = progress.quickAction?.let {
        GlanceModifier.clickable(
            onClick = actionRunCallback<RunQuickAction>(actionParametersOf(RunQuickAction.Action to it.name)),
            rippleOverride = R.drawable.widget_tile_ripple,
        )
    } ?: GlanceModifier
    Box(modifier.background(edge).cornerRadius(TileCorner).then(button).padding(bottom = Dimens.edge)) {
        Box(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(if (achieved) WidgetColors.goal(progress.goal) else WidgetColors.outline)
                .cornerRadius(TileCorner),
        ) {
            if (!achieved && progress.ratio > 0f) {
                LevelImage(progress.ratio, WidgetColors.blend(0.48f, { color }) { it.surface }, GlanceModifier.fillMaxSize())
            }
            content()
        }
    }
}

/** Porte la description de la tuile : ce que fait un appui, ou l'objectif s'il n'y a rien à faire. */
@Composable
private fun TileIcon(progress: GoalProgress, settings: Settings, size: Dp) {
    val color = if (progress.isAchieved) WidgetColors.onAccent else WidgetColors.goal(progress.goal)
    WidgetIcon(progress.goal.visuals.icon, size, color, LocalContext.current.resources.description(progress, settings))
}

@Composable
private fun TileText(text: String, size: Int, progress: GoalProgress) =
    Text(text, maxLines = 1, style = todayText(progress.ink, size))

/** « + » pour l'eau et la lecture, une case à cocher pour la séance, une coche une fois l'objectif atteint. */
@Composable
private fun TileSign(progress: GoalProgress, size: Dp) {
    val sign = when {
        progress.isAchieved -> R.drawable.ic_widget_check
        progress.quickAction == QuickAction.COMPLETE_SESSION -> R.drawable.ic_widget_todo
        else -> R.drawable.ic_widget_plus
    }
    // La coche a un trait plus épais : à taille égale, elle paraîtrait plus grosse.
    WidgetIcon(sign, if (progress.isAchieved) size * CHECK_SHARE else size, progress.ink)
}

private val GoalProgress.ink: ColorProvider get() = if (isAchieved) WidgetColors.onAccent else WidgetColors.text

private fun Resources.value(progress: GoalProgress): String = when (progress.goal) {
    GoalId.SPORT -> getString(
        when (progress.detail[ProgressDetail.DUE_STEP]) {
            SportStepType.REST.name -> R.string.widget_today_rest
            SportStepType.STRENGTH.name -> R.string.widget_today_strength
            else -> R.string.widget_today_cardio
        },
    )
    GoalId.WATER -> if (progress.value > 0) volume(progress.value) else getString(R.string.widget_today_no_water)
    else -> getString(R.string.today_count, progress.value.roundToInt())
}

private fun Resources.caption(progress: GoalProgress): String = when (progress.goal) {
    GoalId.WATER -> getString(R.string.goal_target_of, volume(progress.target))
    GoalId.READING -> getQuantityString(R.plurals.widget_today_chapters, progress.value.roundToInt())
    else -> getString(progress.goal.visuals.label)
}

private fun Resources.description(progress: GoalProgress, settings: Settings): String = when (progress.quickAction) {
    QuickAction.ADD_GLASS -> getString(R.string.widget_water_add_description, volume(settings.glassSizeMl.toDouble()))
    QuickAction.ADD_CHAPTER -> getString(R.string.widget_today_add_chapter)
    QuickAction.COMPLETE_SESSION -> getString(R.string.widget_today_complete_session)
    // Le texte dit déjà « Cardio, Sport ».
    null -> getString(R.string.today_status_met)
}

private val TileCorner = 14.dp
private const val SIGN_SHARE = 0.85f
private const val CHECK_SHARE = 0.85f
