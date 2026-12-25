package fr.saime.app.widget

import android.content.Context
import androidx.compose.ui.graphics.toArgb
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.saime.app.R
import fr.saime.app.ui.theme.DarkSaimeColors
import fr.saime.app.ui.theme.LightSaimeColors
import fr.saime.app.ui.theme.SaimeColors
import fr.saime.app.ui.theme.visuals
import fr.saime.domain.model.GoalId
import kotlin.test.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Les aperçus du sélecteur ont les couleurs des widgets, dans les deux thèmes. */
@RunWith(AndroidJUnit4::class)
class WidgetPreviewTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    @Config(qualifiers = "notnight")
    fun `aperçu clair`() = assertMatches(LightSaimeColors)

    @Test
    @Config(qualifiers = "night")
    fun `aperçu sombre`() = assertMatches(DarkSaimeColors)

    private fun assertMatches(colors: SaimeColors) = assertEquals(
        listOf(
            colors.surface, colors.text, colors.textMuted, colors.sprout, colors.sproutDeep, colors.outline,
            colors.onAccent, colors.coral, colors.sun,
        ).plus(GoalId.entries.map { it.visuals.color }).map { it.toArgb() },
        listOf(
            R.color.widget_surface, R.color.widget_text, R.color.widget_text_muted, R.color.widget_sprout,
            R.color.widget_sprout_deep, R.color.widget_outline, R.color.widget_on_accent, R.color.widget_coral, R.color.widget_sun,
            R.color.widget_steps, R.color.widget_screen_time, R.color.widget_reading, R.color.widget_sport,
            R.color.widget_sleep, R.color.widget_bedtime, R.color.widget_water,
        ).map(context::getColor),
    )
}
