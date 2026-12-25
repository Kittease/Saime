package fr.saime.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember

/** Thème de l'application : couleurs, typographie, formes et animations de la conception §9. */
@Composable
fun SaimeTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    reducedMotion: Boolean = rememberSystemReducedMotion(),
    content: @Composable () -> Unit,
) = ProvideTheme(if (darkTheme) DarkSaimeColors else LightSaimeColors, reducedMotion, content)

/** Le thème de la vue de focus, le même que le téléphone soit en clair ou en sombre. À placer dans un [SaimeTheme]. */
@Composable
fun SaimeFocusTheme(content: @Composable () -> Unit) =
    ProvideTheme(FocusSaimeColors, SaimeTheme.motion.reduced, content)

@Composable
private fun ProvideTheme(colors: SaimeColors, reducedMotion: Boolean, content: @Composable () -> Unit) {
    val colorScheme = remember(colors) { colors.toColorScheme() }
    val motion = remember(reducedMotion) { SaimeMotion(reducedMotion) }
    CompositionLocalProvider(
        LocalSaimeColors provides colors,
        LocalSaimeMotion provides motion,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            shapes = SaimeShapes,
            typography = SaimeTypography,
            content = content,
        )
    }
}

/** Accès aux jetons propres à Saime ; la typographie et les formes se lisent dans [MaterialTheme]. */
object SaimeTheme {
    val colors: SaimeColors
        @Composable @ReadOnlyComposable get() = LocalSaimeColors.current

    val motion: SaimeMotion
        @Composable @ReadOnlyComposable get() = LocalSaimeMotion.current
}
