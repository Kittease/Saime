package fr.saime.app.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Encre des textes et icônes posés sur une couleur vive : le blanc y serait illisible (2,8:1 sur le vert). */
private val Ink = Color(0xFF14201A)

/** Couleurs de la conception §9, sauf [textMuted] et [onAccent], ajoutées pour la lisibilité. */
@Immutable
data class SaimeColors(
    val background: Color,
    val surface: Color,
    val text: Color,
    /** Texte secondaire : légendes, unités, « plus que 120 XP ». */
    val textMuted: Color,
    /** Vert pousse, couleur principale. */
    val sprout: Color,
    /** Vert profond : tranche des boutons principaux. */
    val sproutDeep: Color,
    /** Corail : cœur, accents, alerte. */
    val coral: Color,
    /** Soleil : série et XP. */
    val sun: Color,
    /** Contour doux ; aussi le rail des jauges et la tranche des éléments neutres. */
    val outline: Color,
    /** Texte et icônes posés sur [sprout], [coral] ou [sun]. */
    val onAccent: Color,
    val isDark: Boolean,
)

val LightSaimeColors = SaimeColors(
    background = Color(0xFFFFF8EC),
    surface = Color(0xFFFFFFFF),
    text = Color(0xFF2B3A2E),
    textMuted = Color(0xFF5A665B),
    sprout = Color(0xFF4CAF6A),
    sproutDeep = Color(0xFF2E8B4E),
    coral = Color(0xFFFF6B5E),
    sun = Color(0xFFFFC53D),
    outline = Color(0xFFE8E2D5),
    onAccent = Ink,
    isDark = false,
)

val DarkSaimeColors = SaimeColors(
    background = Color(0xFF14201A),
    surface = Color(0xFF1E2E25),
    text = Color(0xFFF1EFE6),
    textMuted = Color(0xFFA9B5A8),
    sprout = Color(0xFF62C47F),
    sproutDeep = Color(0xFF3B9A5B),
    coral = Color(0xFFFF8377),
    sun = Color(0xFFFFD166),
    outline = Color(0xFF2F4337),
    onAccent = Ink,
    isDark = true,
)

/**
 * La vue de focus, dans les deux thèmes : elle reste affichée longtemps sur un écran OLED. Fond presque noir, couleurs
 * plus sourdes que [DarkSaimeColors], rien de vraiment blanc.
 */
val FocusSaimeColors = DarkSaimeColors.copy(
    background = Color(0xFF060A08),
    surface = Color(0xFF0F1712),
    text = Color(0xFFCBD3C7),
    textMuted = Color(0xFF8A968B),
    sprout = Color(0xFF55B071),
    sproutDeep = Color(0xFF2F7F4A),
    outline = Color(0xFF1A251E),
)

/** Fond teinté discret, assez pâle pour que le texte courant y reste lisible. */
fun Color.soft(): Color = copy(alpha = 0.18f)

internal val LocalSaimeColors = staticCompositionLocalOf { LightSaimeColors }

/**
 * Traduction pour les composants Material (barres, champs, dialogues…). Tous les rôles visibles sont
 * remplis, pour qu'aucun violet par défaut ne ressorte.
 */
internal fun SaimeColors.toColorScheme(): ColorScheme {
    val base = if (isDark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = sprout,
        onPrimary = onAccent,
        primaryContainer = sprout,
        onPrimaryContainer = onAccent,
        inversePrimary = sproutDeep,
        secondary = sun,
        onSecondary = onAccent,
        secondaryContainer = outline,
        onSecondaryContainer = text,
        tertiary = coral,
        onTertiary = onAccent,
        tertiaryContainer = coral,
        onTertiaryContainer = onAccent,
        background = background,
        onBackground = text,
        surface = surface,
        onSurface = text,
        surfaceVariant = outline,
        onSurfaceVariant = textMuted,
        surfaceTint = sprout,
        inverseSurface = text,
        inverseOnSurface = background,
        error = coral,
        onError = onAccent,
        errorContainer = coral,
        onErrorContainer = onAccent,
        outline = textMuted,
        outlineVariant = outline,
        surfaceBright = surface,
        surfaceDim = background,
        surfaceContainerLowest = surface,
        surfaceContainerLow = surface,
        surfaceContainer = surface,
        surfaceContainerHigh = surface,
        surfaceContainerHighest = outline,
    )
}
