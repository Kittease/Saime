package fr.saime.app.ui.celebration

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import fr.saime.app.R
import fr.saime.app.ui.theme.Dimens
import fr.saime.app.ui.theme.PillShape
import fr.saime.app.ui.theme.SaimeTheme
import fr.saime.app.ui.theme.Spacing
import kotlinx.coroutines.delay

private val ChestSize = 220.dp
private val ContentSize = 84.dp

/** Le dessin tient dans un carré de ce côté. */
private const val UNIT = 100f
private const val SHAKE_DEGREES = 4f
private const val SHAKE_MILLIS = 80
private const val SHAKE_PAUSE_MILLIS = 1_400L

/** Un coffre qui trépigne, à ouvrir d'un appui ; [content] en sort une fois [open]. */
@Composable
internal fun TreasureChest(open: Boolean, onOpen: () -> Unit, content: @Composable () -> Unit) {
    val reduced = SaimeTheme.motion.reduced
    val haptics = LocalHapticFeedback.current
    val gold = SaimeTheme.colors.sun
    val opening = animatedOpening(open)
    val shake = remember { Animatable(0f) }
    LaunchedEffect(open, reduced) {
        shake.snapTo(0f)
        if (open) haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        while (!open && !reduced) {
            delay(SHAKE_PAUSE_MILLIS)
            listOf(1f, -1f, 0.7f, -0.7f, 0f).forEach { shake.animateTo(it * SHAKE_DEGREES, tween(SHAKE_MILLIS)) }
        }
    }
    val tap = if (open) {
        Modifier
    } else {
        Modifier.clickable(
            interactionSource = null,
            indication = null,
            onClickLabel = stringResource(R.string.celebration_chest_open),
            role = Role.Button,
            onClick = onOpen,
        )
    }
    Box(Modifier.size(ChestSize).then(tap), contentAlignment = Alignment.TopCenter) {
        Canvas(Modifier.fillMaxSize()) { rotate(shake.value) { drawChest(opening, gold) } }
        if (open) {
            Box(
                Modifier
                    .size(ContentSize)
                    .graphicsLayer {
                        val shown = opening.coerceAtLeast(0f)
                        scaleX = shown
                        scaleY = shown
                        translationY = (1f - opening) * size.height
                    }
                    // Un fond uni : l'or du contenu se perdrait sur celui du couvercle.
                    .background(SaimeTheme.colors.surface, PillShape)
                    .border(Dimens.edge, gold, PillShape)
                    .padding(Spacing.lg),
            ) { content() }
        }
    }
}

/** Dessiné de l'arrière vers l'avant : intérieur, lueur, couvercle, caisse. */
private fun DrawScope.drawChest(opening: Float, gold: Color) = scale(size.width / UNIT, pivot = Offset.Zero) {
    val lift = opening.coerceIn(0f, 1.2f)
    if (lift > 0f) {
        val center = Offset(50f, 34f)
        val glow = Brush.radialGradient(listOf(gold.copy(alpha = 0.55f), gold.copy(alpha = 0f)), center, radius = 48f)
        drawCircle(glow, radius = 48f, center = center, alpha = lift.coerceAtMost(1f))
        drawRoundRect(CelebrationPalette.ChestInside, Offset(13f, 50f), Size(74f, 16f), CornerRadius(4f))
    }
    // Le couvercle bascule vers l'arrière autour de son coin gauche.
    rotate(degrees = -24f * lift, pivot = Offset(12f, 58f)) { drawLid(gold) }
    drawBody(gold)
}

private fun DrawScope.drawLid(gold: Color) {
    val lid = Path().apply {
        addRoundRect(
            RoundRect(
                Rect(10f, 34f, 90f, 58f),
                topLeft = CornerRadius(20f),
                topRight = CornerRadius(20f),
                bottomRight = CornerRadius(2f),
                bottomLeft = CornerRadius(2f),
            ),
        )
    }
    drawPath(lid, CelebrationPalette.Wood)
    drawRect(gold, Offset(24f, 34f), Size(7f, 24f))
    drawRect(gold, Offset(69f, 34f), Size(7f, 24f))
    drawRect(CelebrationPalette.WoodDark, Offset(10f, 54f), Size(80f, 4f))
}

private fun DrawScope.drawBody(gold: Color) {
    drawRoundRect(CelebrationPalette.WoodDark, Offset(10f, 58f), Size(80f, 36f), CornerRadius(6f))
    drawRoundRect(CelebrationPalette.Wood, Offset(10f, 58f), Size(80f, 31f), CornerRadius(6f))
    drawRect(gold, Offset(24f, 58f), Size(7f, 36f))
    drawRect(gold, Offset(69f, 58f), Size(7f, 36f))
    drawRoundRect(gold, Offset(42f, 53f), Size(16f, 18f), CornerRadius(4f))
    drawCircle(CelebrationPalette.ChestInside, radius = 2.6f, center = Offset(50f, 60f))
    drawRoundRect(CelebrationPalette.ChestInside, Offset(48.8f, 60f), Size(2.4f, 6.5f), CornerRadius(1f))
}
