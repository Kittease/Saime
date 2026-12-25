package fr.saime.app.widget.today

import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.width
import androidx.glance.text.Text
import fr.saime.app.R
import fr.saime.app.ui.goal.common.goalValue
import fr.saime.app.ui.goal.common.missedLabel
import fr.saime.app.ui.goal.common.openLabel
import fr.saime.app.ui.theme.visuals
import fr.saime.app.widget.WidgetColors
import fr.saime.domain.engine.day.ringFill
import fr.saime.domain.model.DaySummary
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalProgress
import fr.saime.domain.model.GoalStatus
import kotlin.math.roundToInt

/** Les objectifs que le téléphone et la montre mesurent seuls, s'ils sont actifs. */
internal val DaySummary.measures: List<GoalProgress>
    get() = goals.sortedBy { it.goal }.filter { it.goal in MeasuredGoals }

private val MeasuredGoals = setOf(GoalId.STEPS, GoalId.SCREEN_TIME, GoalId.SLEEP_DURATION, GoalId.BEDTIME)

/**
 * Une mesure : icône, valeur, barre. Ratée ou pas encore reçue, elle est grise. Le coucher est celui de ce soir : l'heure visée,
 * en gris, et une barre vide, puisqu'il ne se connaît que demain. [accessLost] : elle n'arrivera pas, faute
 * d'autorisation, et un point d'exclamation remplace l'icône.
 */
@Composable
internal fun Measure(progress: GoalProgress, accessLost: Boolean, textSize: Int, icon: Dp, modifier: GlanceModifier) {
    val resources = LocalContext.current.resources
    val quiet = progress.status == GoalStatus.MISSED || progress.status == GoalStatus.UNKNOWN
    val tonight = progress.goal == GoalId.BEDTIME && progress.status == GoalStatus.PENDING
    val color = when {
        accessLost -> WidgetColors.coral
        quiet -> WidgetColors.textMuted
        else -> WidgetColors.goal(progress.goal)
    }
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            WidgetIcon(
                icon = if (accessLost) R.drawable.ic_widget_alert else progress.goal.visuals.icon,
                size = icon,
                color = color,
                description = resources.measureDescription(progress, accessLost),
            )
            Spacer(GlanceModifier.width(3.dp))
            Text(
                text = when {
                    accessLost -> resources.getString(R.string.widget_today_access)
                    progress.status == GoalStatus.UNKNOWN -> resources.getString(R.string.widget_today_unknown)
                    tonight -> resources.goalValue(progress.goal, progress.target)
                    progress.goal == GoalId.STEPS -> resources.getString(R.string.today_count, progress.value.roundToInt())
                    else -> resources.goalValue(progress.goal, progress.value)
                },
                maxLines = 1,
                style = todayText(if (quiet || tonight) WidgetColors.textMuted else WidgetColors.text, textSize),
            )
        }
        Spacer(GlanceModifier.height(3.dp))
        Box(GlanceModifier.fillMaxWidth().height(BarHeight).background(WidgetColors.outline).cornerRadius(BarHeight / 2)) {
            if (progress.ringFill > 0f) LevelImage(progress.ringFill, color, GlanceModifier.fillMaxSize())
        }
    }
}

/** « Pas : Atteint ». */
private fun Resources.measureDescription(progress: GoalProgress, accessLost: Boolean): String {
    val state = when {
        accessLost -> getString(R.string.today_status_no_access)
        progress.status == GoalStatus.MET -> getString(R.string.today_status_met)
        progress.status == GoalStatus.ON_TRACK -> getString(R.string.today_status_on_track)
        progress.status == GoalStatus.MISSED -> getString(progress.missedLabel)
        progress.goal == GoalId.BEDTIME && progress.status == GoalStatus.PENDING -> getString(R.string.widget_today_tonight)
        else -> getString(progress.openLabel)
    }
    return getString(R.string.widget_today_measure, getString(progress.goal.visuals.label), state)
}

private val BarHeight = 3.dp
