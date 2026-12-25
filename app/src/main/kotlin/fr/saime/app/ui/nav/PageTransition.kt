package fr.saime.app.ui.nav

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally

/** Ce que l'on voit quand une page en remplace une autre. */
internal enum class PageTransition {
    /** On entre dans une page : elle arrive par la droite, au-dessus de l'ancienne qui recule un peu. */
    ENTER,

    /** On en ressort : le chemin inverse. */
    RETURN,

    /** On passe ailleurs (autre onglet, fin de l'accueil, lien) : un fondu, sans direction. */
    SWITCH,
}

/** Place d'une page dans sa pile. */
internal enum class PageLevel { ROOT, SUB }

/** Les pages en bas d'une pile : les onglets, et l'accueil. Toutes les autres s'ouvrent au-dessus d'une page. */
internal val RootRoutes: List<Route> = AppTab.entries.map { it.route } + Route.Onboarding

internal val Route.level: PageLevel get() = if (this in RootRoutes) PageLevel.ROOT else PageLevel.SUB

/**
 * La règle des transitions entre pages, à cet endroit seulement.
 *
 * @param back on ferme [from] (flèche, touche, geste, ou onglet actif retouché).
 * @param stacked la page quittée et celle qui arrive sont dans la même pile, l'une au-dessus de l'autre. C'est faux
 *   quand on change d'onglet, même pour retrouver une sous-page restée ouverte.
 * @param reducedMotion le système demande de réduire les animations : plus rien ne glisse.
 */
internal fun pageTransition(
    from: PageLevel,
    to: PageLevel,
    back: Boolean,
    stacked: Boolean = true,
    reducedMotion: Boolean = false,
): PageTransition = when {
    reducedMotion || !stacked -> PageTransition.SWITCH
    from == PageLevel.ROOT && to == PageLevel.ROOT -> PageTransition.SWITCH
    back -> PageTransition.RETURN
    else -> PageTransition.ENTER
}

/**
 * Mouvement des pages. La page du dessus traverse toute la largeur ; celle du dessous n'en parcourt qu'une partie et
 * s'estompe. L'opacité se déduit de la position : l'aller et le retour passent donc par les mêmes images.
 *
 * @param curve rythme du mouvement. Linéaire pendant le geste de retour, pour que la page reste sous le doigt.
 */
internal class PageMotion private constructor(private val curve: Easing) {

    fun enter(transition: PageTransition): EnterTransition = when (transition) {
        PageTransition.ENTER ->
            slideInHorizontally(tween(SLIDE_MILLIS, easing = curve)) { it } +
                fadeIn(tween(SLIDE_MILLIS, easing = appearing))
        PageTransition.RETURN ->
            slideInHorizontally(tween(SLIDE_MILLIS, easing = curve)) { -it / UNDER_FRACTION } +
                fadeIn(tween(SLIDE_MILLIS, easing = curve), initialAlpha = UNDER_ALPHA)
        PageTransition.SWITCH -> fadeIn(tween(FADE_MILLIS))
    }

    fun exit(transition: PageTransition): ExitTransition = when (transition) {
        PageTransition.ENTER ->
            slideOutHorizontally(tween(SLIDE_MILLIS, easing = curve)) { -it / UNDER_FRACTION } +
                fadeOut(tween(SLIDE_MILLIS, easing = curve), targetAlpha = UNDER_ALPHA)
        PageTransition.RETURN ->
            slideOutHorizontally(tween(SLIDE_MILLIS, easing = curve)) { it } +
                fadeOut(tween(SLIDE_MILLIS, easing = disappearing))
        // L'ancienne page reste entière dessous : si elle s'effaçait aussi, le fond nu se verrait entre les deux.
        PageTransition.SWITCH -> fadeOut(snap(delayMillis = FADE_MILLIS))
    }

    /** La page du dessus est opaque dès qu'elle a parcouru [FADE_PART] du chemin. */
    private val appearing = Easing { (curve.transform(it) / FADE_PART).coerceAtMost(1f) }

    /** L'inverse exact de [appearing], à position égale. */
    private val disappearing = Easing { 1f - ((1f - curve.transform(it)) / FADE_PART).coerceAtMost(1f) }

    companion object {
        private const val SLIDE_MILLIS = 350

        /** Assez court pour que les deux textes superposés ne se remarquent pas. */
        private const val FADE_MILLIS = 120

        /** La page du dessous recule d'un quart de la largeur, et garde cette opacité au plus loin. */
        private const val UNDER_FRACTION = 4
        private const val UNDER_ALPHA = 0.4f

        private const val FADE_PART = 0.4f

        /** Départ vif, arrivée douce : la courbe standard de Material 3. */
        val Tap = PageMotion(CubicBezierEasing(0.2f, 0f, 0f, 1f))

        val Gesture = PageMotion(LinearEasing)
    }
}
