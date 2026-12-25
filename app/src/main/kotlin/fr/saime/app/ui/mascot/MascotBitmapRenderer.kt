package fr.saime.app.ui.mascot

import android.graphics.Bitmap
import androidx.annotation.Px
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.graphics.createBitmap
import fr.saime.domain.model.MascotMood
import fr.saime.domain.model.PlantStage

/** La mascotte en image fixe, sur fond transparent, pour ce que Compose ne dessine pas : widgets et notifications. */
object MascotBitmapRenderer {

    /**
     * Image carrée de [sizePx] de côté, lisible sur fond clair comme sur fond sombre. Demander la taille affichée,
     * pas plus : le système refuse les images de widget trop lourdes.
     */
    fun render(stage: PlantStage, mood: MascotMood, @Px sizePx: Int): Bitmap {
        require(sizePx > 0) { "Taille invalide : $sizePx" }
        val bitmap = createBitmap(sizePx, sizePx)
        CanvasDrawScope().draw(
            // Le dessin ne dépend que de la taille en pixels, pas de la densité de l'écran.
            density = Density(1f),
            layoutDirection = LayoutDirection.Ltr,
            canvas = Canvas(bitmap.asImageBitmap()),
            size = Size(sizePx.toFloat(), sizePx.toFloat()),
        ) { drawMascot(stage, mood.pose) }
        return bitmap
    }
}
