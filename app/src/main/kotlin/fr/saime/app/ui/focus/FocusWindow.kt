package fr.saime.app.ui.focus

import android.view.Window
import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.areStatusBarsVisible
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.delay

/** Le temps de lire l'heure ou d'ouvrir le volet. */
private const val BARS_SHOWN_MILLIS = 4_000L

/** Masque les barres du système tant que [active] et que la page est au premier plan. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FullScreenEffect(active: Boolean) {
    if (!active) return
    val window = LocalActivity.current?.window ?: return
    LifecycleResumeEffect(window) {
        val bars = window.bars
        val lightStatusBar = bars.isAppearanceLightStatusBars
        val lightNavigationBar = bars.isAppearanceLightNavigationBars
        // La vue est sombre dans les deux thèmes : des icônes foncées y seraient invisibles si on rappelle les barres.
        bars.isAppearanceLightStatusBars = false
        bars.isAppearanceLightNavigationBars = false
        // Par défaut, et non « transitoires » : le geste de retour marche alors du premier coup.
        bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_DEFAULT
        bars.hide(WindowInsetsCompat.Type.systemBars())
        onPauseOrDispose {
            bars.isAppearanceLightStatusBars = lightStatusBar
            bars.isAppearanceLightNavigationBars = lightNavigationBar
            bars.show(WindowInsetsCompat.Type.systemBars())
        }
    }
    // Rappelées d'un geste, elles resteraient affichées jusqu'à la fin du focus.
    val visible = WindowInsets.areStatusBarsVisible
    LaunchedEffect(window, visible) {
        if (visible) {
            delay(BARS_SHOWN_MILLIS)
            window.bars.hide(WindowInsetsCompat.Type.systemBars())
        }
    }
}

/** Empêche l'écran de s'éteindre tant que [active] et que la page est au premier plan. Ni permission, ni wake lock. */
@Composable
internal fun KeepScreenOnEffect(active: Boolean) {
    if (!active) return
    val window = LocalActivity.current?.window ?: return
    LifecycleResumeEffect(window) {
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onPauseOrDispose { window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
}

private val Window.bars: WindowInsetsControllerCompat get() = WindowCompat.getInsetsController(this, decorView)
