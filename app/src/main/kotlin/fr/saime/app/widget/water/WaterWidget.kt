package fr.saime.app.widget.water

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.Text
import androidx.glance.unit.ColorProvider
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import fr.saime.app.R
import fr.saime.app.ui.goal.common.volume
import fr.saime.app.ui.nav.AppLinks
import fr.saime.app.ui.theme.Spacing
import fr.saime.app.ui.theme.visuals
import fr.saime.app.ui.today.goalAmount
import fr.saime.app.widget.SaimeWidget
import fr.saime.app.widget.WidgetButton
import fr.saime.app.widget.WidgetCard
import fr.saime.app.widget.WidgetColors
import fr.saime.app.widget.WidgetGauge
import fr.saime.app.widget.WidgetSource
import fr.saime.app.widget.widgetText
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalProgress
import fr.saime.domain.model.GoalStatus
import fr.saime.domain.model.Settings
import fr.saime.domain.usecase.RefreshResult
import fr.saime.domain.usecase.WaterActions
import javax.inject.Inject

/** L'eau du jour et un verre de plus en un tap (conception §8). Un tap ailleurs ouvre le détail de l'objectif. */
class WaterWidget @Inject constructor(source: WidgetSource) : SaimeWidget(source) {
    override val name = "water"
    override val receiver = WaterWidgetReceiver::class.java

    @Composable
    override fun Content(day: RefreshResult?, settings: Settings) {
        if (GoalId.WATER in settings.enabledGoals) {
            WaterContent(day?.today?.goals?.find { it.goal == GoalId.WATER }, settings)
        } else {
            WaterDisabled()
        }
    }
}

@Composable
private fun WaterContent(water: GoalProgress?, settings: Settings) {
    val context = LocalContext.current
    val resources = context.resources
    WidgetCard(onClick = actionStartActivity(AppLinks.intent(context, AppLinks.goal(GoalId.WATER)))) {
        Row(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            Column(GlanceModifier.width(GaugeWidth)) {
                Caption(reached = water?.status == GoalStatus.MET)
                val amount = water?.let { resources.goalAmount(it, settings) } ?: resources.getString(R.string.goal_no_value)
                Text(
                    text = amount,
                    maxLines = 1,
                    style = widgetText(WidgetColors.text, if (amount.length > LONG_AMOUNT) 11 else 13),
                )
                Spacer(GlanceModifier.height(Spacing.xs))
                WidgetGauge(
                    ratio = water?.ratio ?: 0f,
                    color = if (water?.status == GoalStatus.MET) WidgetColors.sprout else WaterColor,
                    width = GaugeWidth,
                )
            }
            Spacer(GlanceModifier.width(Spacing.sm))
            val glass = resources.volume(settings.glassSizeMl.toDouble())
            WidgetButton(
                text = resources.getString(R.string.widget_water_add, glass),
                description = resources.getString(R.string.widget_water_add_description, glass),
                onClick = actionRunCallback<AddGlass>(),
                modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
            )
        }
    }
}

@Composable
private fun WaterDisabled() {
    val context = LocalContext.current
    WidgetCard(onClick = actionStartActivity(AppLinks.intent(context, AppLinks.today()))) {
        Text(context.getString(R.string.goal_status_disabled), style = widgetText(WidgetColors.textMuted, 14))
    }
}

/** « Eau », puis « Atteint » une fois la cible passée. */
@Composable
private fun Caption(reached: Boolean) {
    val resources = LocalContext.current.resources
    Row(verticalAlignment = Alignment.CenterVertically) {
        Image(
            provider = ImageProvider(if (reached) R.drawable.ic_widget_check else GoalId.WATER.visuals.icon),
            contentDescription = null,
            modifier = GlanceModifier.size(Spacing.md),
            colorFilter = ColorFilter.tint(if (reached) WidgetColors.sprout else WaterColor),
        )
        Spacer(GlanceModifier.width(Spacing.xs))
        Text(
            text = resources.getString(if (reached) R.string.widget_water_reached else R.string.widget_water_caption),
            maxLines = 1,
            style = widgetText(WidgetColors.textMuted, 12),
        )
    }
}

private val WaterColor = ColorProvider(GoalId.WATER.visuals.color)

/** Assez pour « 1,25 L / 2 L » ; le bouton prend tout le reste. */
private val GaugeWidth = 66.dp

/** Au-delà, comme « 1,25 L / 2,25 L », le texte ne tient dans [GaugeWidth] qu'en plus petit. */
private const val LONG_AMOUNT = 12

@AndroidEntryPoint
class WaterWidgetReceiver : GlanceAppWidgetReceiver() {
    @Inject lateinit var widget: WaterWidget

    override val glanceAppWidget: GlanceAppWidget get() = widget
}

/** Le bouton du widget. `RefreshDay`, lancé par l'action, redessine ensuite tous les widgets. */
class AddGlass : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        EntryPointAccessors.fromApplication<Dependencies>(context).water().addGlass()
    }

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Dependencies {
        fun water(): WaterActions
    }
}
