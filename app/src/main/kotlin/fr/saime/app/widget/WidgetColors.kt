package fr.saime.app.widget

import androidx.compose.ui.graphics.Color
import androidx.glance.color.ColorProvider
import androidx.glance.unit.ColorProvider
import fr.saime.app.ui.theme.DarkSaimeColors
import fr.saime.app.ui.theme.LightSaimeColors
import fr.saime.app.ui.theme.SaimeColors

/**
 * Les couleurs de [SaimeColors] pour un widget : le lanceur passe lui-même du clair au sombre, sans redessin.
 * `SaimeTheme` n'existe pas ici, et Nunito non plus : un widget n'affiche que les polices du système.
 */
object WidgetColors {
    val surface = token { it.surface }
    val text = token { it.text }
    val textMuted = token { it.textMuted }
    val sprout = token { it.sprout }
    val sproutDeep = token { it.sproutDeep }
    val coral = token { it.coral }
    val sun = token { it.sun }
    val outline = token { it.outline }
    val onAccent = token { it.onAccent }

    private fun token(pick: (SaimeColors) -> Color): ColorProvider =
        ColorProvider(day = pick(LightSaimeColors), night = pick(DarkSaimeColors))
}
