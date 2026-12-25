package fr.saime.app.widget.today

import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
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
import androidx.glance.unit.ColorProvider
import fr.saime.app.R
import fr.saime.app.ui.mascot.MascotBitmapRenderer
import fr.saime.app.ui.mascot.description
import fr.saime.app.ui.theme.SaimeColors
import fr.saime.app.ui.theme.visuals
import fr.saime.app.widget.WidgetColors
import fr.saime.app.widget.described
import fr.saime.domain.engine.day.DayNotice
import fr.saime.domain.engine.day.circle
import fr.saime.domain.engine.mascot.MascotState
import fr.saime.domain.engine.streak.DayMark
import fr.saime.domain.engine.streak.RecentDay
import fr.saime.domain.engine.streak.recentDays
import fr.saime.domain.model.DayOutcome
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.MascotMood
import fr.saime.domain.usecase.RefreshResult
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

/** Les mesures du panneau de gauche, en 4×2 et en 4×3. */
internal enum class PanelLook(
    val width: Dp,
    val top: Dp,
    val bottom: Dp,
    val flame: Dp,
    val streakText: Int,
    val circle: Dp,
    val stroke: Dp,
    val labelText: Int,
    val labelHeight: Dp,
    val weekWidth: Dp,
    val dot: Dp,
) {
    STANDARD(122.dp, 8.dp, 10.dp, 26.dp, 22, 100.dp, 8.dp, 12, 19.dp, weekWidth = 97.dp, dot = 13.dp),
    TALL(144.dp, 14.dp, 16.dp, 34.dp, 28, 130.dp, 10.dp, 14, 24.dp, weekWidth = 124.dp, dot = 17.dp),
    ;

    /** Le cercle, réduit si le lanceur donne moins de hauteur que prévu. */
    fun circleIn(height: Dp): Dp =
        (height - ANNOUNCED_EXCESS - top - bottom - flame - TEXT_MARGIN - dot - CIRCLE_MARGIN).coerceIn(MIN_CIRCLE, circle)

    private companion object {
        /** `LocalSize` dépasse la hauteur affichée par HyperOS (plateforme.md §7). */
        val ANNOUNCED_EXCESS = 6.dp

        /** Une ligne de texte est plus haute que la flamme à côté. */
        val TEXT_MARGIN = 5.dp
        val CIRCLE_MARGIN = 4.dp
        val MIN_CIRCLE = 56.dp
    }
}

/** La série, le cercle d'aujourd'hui autour de la mascotte, et les six jours passés. Le fond suit l'humeur. */
@Composable
internal fun DayPanel(day: RefreshResult, notice: DayNotice, look: PanelLook, height: Dp) {
    val tint = day.panelTint
    val diameter = look.circleIn(height)
    Column(
        modifier = GlanceModifier
            .width(look.width)
            .fillMaxHeight()
            .background(panelColor(tint))
            .padding(top = look.top, bottom = look.bottom),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // La flamme a du vide sur les côtés : décalée, la série paraît centrée.
        Box(GlanceModifier.padding(end = 5.dp)) {
            Streak(day, look.streakText, look.flame, WidgetColors.text, heart = trackColor(tint))
        }
        Spacer(GlanceModifier.defaultWeight())
        Box(GlanceModifier.fillMaxWidth().height(diameter), contentAlignment = Alignment.Center) {
            Circle(day, notice, CircleShape(diameter, look.stroke, LABEL_OPENING), tint)
            Box(
                modifier = GlanceModifier.fillMaxSize().padding(bottom = diameter * 0.13f),
                contentAlignment = Alignment.BottomCenter,
            ) { MascotImage(day.mascot, diameter * 0.8f) }
            Box(
                modifier = GlanceModifier.fillMaxSize().padding(bottom = diameter * 0.015f),
                contentAlignment = Alignment.BottomCenter,
            ) { NoticeLabel(notice, look.labelText, look.labelHeight) }
        }
        Spacer(GlanceModifier.defaultWeight())
        Week(day.streak.recentDays(PAST_DAYS), look.weekWidth, look.dot, trackColor(tint))
    }
}

/** En 4×1 : le cercle seul, sans ouverture ni étiquette. */
@Composable
internal fun CompactPanel(day: RefreshResult, notice: DayNotice, height: Dp) {
    val tint = day.panelTint
    val diameter = (height - 10.dp).coerceIn(30.dp, 69.dp)
    val stroke = 6.dp
    Box(
        modifier = GlanceModifier.width(80.dp).fillMaxHeight().background(panelColor(tint)),
        contentAlignment = Alignment.Center,
    ) {
        Circle(day, notice, CircleShape(diameter, stroke, opening = 0f), tint)
        Box(
            modifier = GlanceModifier.height(diameter).padding(bottom = stroke + 1.dp),
            contentAlignment = Alignment.BottomCenter,
        ) { MascotImage(day.mascot, diameter * 0.72f) }
    }
}

/** Un morceau par objectif à atteindre pour valider. */
@Composable
private fun Circle(day: RefreshResult, notice: DayNotice, shape: CircleShape, tint: (SaimeColors) -> Color) {
    val today = day.today
    val circle = today.circle
    val description = LocalContext.current.resources
        .getQuantityString(R.plurals.day_gauge_description, today.metCount, today.metCount, today.activeCount, today.threshold)
        // En pause, il n'y a rien à valider : l'étiquette suffit.
        .takeIf { notice != DayNotice.Paused }
    CircleImage(shape, circle.pieces, circle.lit, circle.pieces, trackColor(tint), description)
    if (circle.lit == 0) return
    val color = when (notice) {
        DayNotice.Paused -> WidgetColors.textMuted
        DayNotice.Validated, DayNotice.Perfect -> WidgetColors.coral
        DayNotice.OutOfReach, is DayNotice.Remaining -> WidgetColors.sun
    }
    CircleImage(shape, circle.pieces, 0, circle.lit, color)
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

/** « Encore 2 », ou ce que la journée est devenue. */
@Composable
private fun NoticeLabel(notice: DayNotice, textSize: Int, height: Dp) {
    val validated = notice == DayNotice.Validated || notice == DayNotice.Perfect
    val (background, ink) = when {
        validated || (notice as? DayNotice.Remaining)?.urgent == true -> WidgetColors.coral to WidgetColors.onAccent
        notice is DayNotice.Remaining -> WidgetColors.sun to WidgetColors.onAccent
        else -> WidgetColors.surface to WidgetColors.text
    }
    Row(
        modifier = GlanceModifier.height(height).background(background).cornerRadius(height / 2).padding(horizontal = height / 2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (validated) {
            WidgetIcon(R.drawable.ic_widget_check, textSize.dp, ink)
            Spacer(GlanceModifier.width(3.dp))
        }
        Text(LocalContext.current.resources.text(notice), maxLines = 1, style = todayText(ink, textSize))
    }
}

internal fun Resources.text(notice: DayNotice): String = when (notice) {
    DayNotice.Paused -> getString(R.string.widget_today_paused)
    DayNotice.Perfect -> getString(R.string.widget_today_perfect)
    DayNotice.Validated -> getString(R.string.widget_today_validated)
    DayNotice.OutOfReach -> getString(R.string.widget_today_out_of_reach)
    is DayNotice.Remaining -> getString(R.string.widget_today_remaining, notice.goals)
}

/**
 * La flamme est grise tant que la journée n'est pas validée, comme dans l'application. [color] et [heart] : le nombre et le cœur
 * de la flamme en attendant.
 */
@Composable
internal fun Streak(day: RefreshResult, textSize: Int, flame: Dp, color: ColorProvider, heart: ColorProvider) {
    val days = day.streak.current
    val lit = day.validated
    val description = LocalContext.current.resources.getQuantityString(R.plurals.streak_badge_description, days, days)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box {
            WidgetIcon(R.drawable.ic_flame_outer, flame, if (lit) WidgetColors.coral else WidgetColors.textMuted)
            WidgetIcon(R.drawable.ic_flame_inner, flame, if (lit) WidgetColors.sun else heart)
        }
        Spacer(GlanceModifier.width(2.dp))
        Text(
            text = days.toString(),
            modifier = GlanceModifier.described(description),
            maxLines = 1,
            style = todayText(if (lit) WidgetColors.text else color, textSize),
        )
    }
}

@Composable
private fun Week(days: List<RecentDay>, width: Dp, dot: Dp, track: ColorProvider) {
    Row(GlanceModifier.width(width)) {
        days.forEach { day ->
            Box(GlanceModifier.defaultWeight(), contentAlignment = Alignment.Center) { DayDot(day, dot, track) }
        }
    }
}

/** L'initiale du jour, ou le signe d'une journée qui n'a pas été validée. */
@Composable
private fun DayDot(day: RecentDay, size: Dp, track: ColorProvider) {
    val color = when (day.mark) {
        DayMark.DONE -> WidgetColors.sun
        DayMark.FROZEN -> WidgetColors.goal(GoalId.WATER)
        DayMark.MISSED, DayMark.PAUSED, DayMark.PENDING, DayMark.NONE -> track
    }
    val description = LocalContext.current.resources.description(day)
    Box(
        modifier = GlanceModifier.size(size).background(color).cornerRadius(size / 2),
        contentAlignment = Alignment.Center,
    ) {
        when (day.mark) {
            DayMark.DONE, DayMark.PENDING, DayMark.NONE -> Text(
                text = day.date.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.FRENCH),
                modifier = GlanceModifier.described(description),
                maxLines = 1,
                style = todayText(
                    color = if (day.mark == DayMark.DONE) WidgetColors.onAccent else WidgetColors.textMuted,
                    size = (size.value * 0.54f).roundToInt(),
                ),
            )
            DayMark.FROZEN -> WidgetIcon(R.drawable.ic_freeze, size * 0.7f, WidgetColors.onAccent, description)
            DayMark.MISSED -> WidgetIcon(R.drawable.ic_widget_cross, size * 0.6f, WidgetColors.textMuted, description)
            DayMark.PAUSED -> WidgetIcon(R.drawable.ic_pause, size * 0.7f, WidgetColors.textMuted, description)
        }
    }
}

/** « jeudi : Validée ». */
private fun Resources.description(day: RecentDay): String {
    val outcome = when (day.outcome) {
        DayOutcome.PERFECT -> R.string.journey_day_perfect
        DayOutcome.VALIDATED -> R.string.journey_day_validated
        DayOutcome.FROZEN -> R.string.journey_day_frozen
        DayOutcome.REPAIRED -> R.string.journey_day_repaired
        DayOutcome.PAUSED -> R.string.journey_day_paused
        DayOutcome.MISSED -> R.string.journey_day_missed
        // Un jour passé n'est plus en cours : il attend le coucher de sa soirée.
        DayOutcome.IN_PROGRESS -> R.string.goal_status_awaiting_night
        null -> R.string.journey_day_untracked
    }
    val name = day.date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.FRENCH)
    return getString(R.string.journey_day_description, name, getString(outcome))
}

private val RefreshResult.panelTint: (SaimeColors) -> Color
    get() = when {
        today.paused -> { colors -> colors.textMuted }
        else -> when (mascot.mood) {
            MascotMood.ASLEEP -> { _ -> GoalId.SLEEP_DURATION.visuals.color }
            MascotMood.NEUTRAL, MascotMood.HAPPY -> { colors -> colors.sprout }
            MascotMood.RADIANT -> { colors -> colors.sun }
            MascotMood.WILTING -> { colors -> colors.coral }
        }
    }

private fun panelColor(tint: (SaimeColors) -> Color) = WidgetColors.blend(0.2f, tint) { it.surface }

/** Un morceau ou un jour vide, sur le fond du panneau. */
private fun trackColor(tint: (SaimeColors) -> Color) = WidgetColors.blend(0.35f, tint) { it.outline }

private const val PAST_DAYS = 6
private const val LABEL_OPENING = 84f
