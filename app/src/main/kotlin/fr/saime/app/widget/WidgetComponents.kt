package fr.saime.app.widget

import android.R as AndroidR
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import fr.saime.app.R
import fr.saime.app.ui.theme.Dimens

/** Le lanceur de HyperOS laisse 144 × 77 dp à un widget 2×1 : chaque dp compte. */
private val WidgetPadding = 10.dp

/**
 * Fond d'un widget, aux coins du lanceur. Un tap hors d'un bouton lance [onClick]. Un contenu qui touche les bords prend un
 * [padding] nul.
 */
@Composable
fun WidgetCard(onClick: Action, padding: Dp = WidgetPadding, content: @Composable () -> Unit) {
    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(WidgetColors.surface)
            .cornerRadius(AndroidR.dimen.system_app_widget_background_radius)
            // Son onde d'appui se verrait aussi en touchant un bouton.
            .clickable(onClick, rippleOverride = AndroidR.color.transparent)
            .padding(padding),
        content = content,
    )
}

/** Ce qu'un lecteur d'écran dit à la place. Sur un texte ou une image seulement : HyperOS répète celle d'un `Box`. */
fun GlanceModifier.described(description: String): GlanceModifier = semantics { contentDescription = description }

/** Le bouton principal de l'application, avec sa tranche ; un widget ne peut pas l'écraser à l'appui. */
@Composable
fun WidgetButton(
    text: String,
    description: String,
    onClick: Action,
    modifier: GlanceModifier = GlanceModifier,
    textSize: Int = 14,
) {
    WidgetButton(onClick, modifier) {
        Text(
            text = text,
            modifier = GlanceModifier.described(description),
            maxLines = 1,
            style = widgetText(WidgetColors.onAccent, textSize),
        )
    }
}

/** Le même, avec un contenu libre, à dessiner en [WidgetColors.onAccent] ; à lui de se décrire ([described]). */
@Composable
fun WidgetButton(
    onClick: Action,
    modifier: GlanceModifier = GlanceModifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .background(WidgetColors.sproutDeep)
            .cornerRadius(Dimens.buttonCorner)
            .clickable(onClick, rippleOverride = R.drawable.widget_button_ripple)
            .padding(bottom = Dimens.edge),
    ) {
        Box(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(WidgetColors.sprout)
                .cornerRadius(Dimens.buttonCorner),
            contentAlignment = Alignment.Center,
            content = content,
        )
    }
}

/**
 * Jauge à bouts ronds. [width] est imposée : un widget ne sait pas remplir une fraction de l'espace, et la taille que
 * le lanceur annonce (`LocalSize`) dépassait celle qu'il affiche.
 */
@Composable
fun WidgetGauge(ratio: Float, color: ColorProvider, width: Dp) {
    val height = GaugeHeight
    Box(GlanceModifier.width(width).height(height).background(WidgetColors.outline).cornerRadius(height / 2)) {
        if (ratio > 0f) {
            // Jamais plus étroite que ses bouts ronds.
            val filled = (width * ratio.coerceAtMost(1f)).coerceAtLeast(height)
            Box(GlanceModifier.width(filled).height(height).background(color).cornerRadius(height / 2)) {}
        }
    }
}

private val GaugeHeight = 10.dp

fun widgetText(color: ColorProvider, size: Int): TextStyle =
    TextStyle(color = color, fontSize = size.sp, fontWeight = FontWeight.Bold)
