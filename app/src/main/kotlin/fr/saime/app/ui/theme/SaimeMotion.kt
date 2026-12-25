package fr.saime.app.ui.theme

import android.content.ContentResolver
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext

/** Animations de l'application : à ressort et courtes, ou absentes si [reduced]. */
class SaimeMotion(
    /** Le système demande de réduire les animations : tout s'affiche directement dans son état final. */
    val reduced: Boolean,
) {
    /** Jauges et anneaux : un léger dépassement, sans rebond visible. */
    fun <T> progress(): AnimationSpec<T> =
        if (reduced) snap() else spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessLow)

    /** Bouton qui s'enfonce : assez bref pour suivre le doigt. */
    fun <T> press(): FiniteAnimationSpec<T> = if (reduced) snap() else tween(durationMillis = 60)

    /** Bouton relâché, élément qui prend sa place. */
    fun <T> release(): FiniteAnimationSpec<T> =
        if (reduced) snap() else spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium)
}

internal val LocalSaimeMotion = staticCompositionLocalOf { SaimeMotion(reduced = false) }

private fun ContentResolver.animationsDisabled(): Boolean =
    Settings.Global.getFloat(this, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f

/** Suit le réglage système « supprimer les animations », y compris s'il change pendant l'affichage. */
@Composable
internal fun rememberSystemReducedMotion(): Boolean {
    val resolver = LocalContext.current.contentResolver
    var reduced by remember(resolver) { mutableStateOf(resolver.animationsDisabled()) }
    DisposableEffect(resolver) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                reduced = resolver.animationsDisabled()
            }
        }
        resolver.registerContentObserver(
            Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE),
            false,
            observer,
        )
        onDispose { resolver.unregisterContentObserver(observer) }
    }
    return reduced
}
