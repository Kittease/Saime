package fr.saime.app.widget

import androidx.compose.ui.graphics.Color
import androidx.glance.color.ColorProvider
import androidx.glance.unit.ColorProvider
import fr.saime.app.ui.theme.DarkSaimeColors
import fr.saime.app.ui.theme.LightSaimeColors
import fr.saime.app.ui.theme.SaimeColors
import fr.saime.app.ui.theme.visuals
import fr.saime.domain.model.GoalId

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

    /** La couleur d'un objectif, la même dans les deux thèmes. */
    fun goal(goal: GoalId): ColorProvider = ColorProvider(goal.visuals.color)

    /** [share] de [top] posé sur [base] : un fond teinté, opaque pour que rien ne se voie à travers. */
    fun blend(share: Float, top: (SaimeColors) -> Color, base: (SaimeColors) -> Color): ColorProvider =
        token { mix(top(it), base(it), share) }

    private fun token(pick: (SaimeColors) -> Color): ColorProvider =
        ColorProvider(day = pick(LightSaimeColors), night = pick(DarkSaimeColors))
}

/** Mélange composante par composante, comme `color-mix(in srgb, …)` du prototype ; `lerp` passerait par un autre espace. */
private fun mix(top: Color, base: Color, share: Float) = Color(
    red = top.red * share + base.red * (1 - share),
    green = top.green * share + base.green * (1 - share),
    blue = top.blue * share + base.blue * (1 - share),
)
