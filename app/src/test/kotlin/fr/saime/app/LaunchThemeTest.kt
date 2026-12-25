package fr.saime.app

import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.ColorDrawable
import android.util.TypedValue
import android.view.ContextThemeWrapper
import androidx.compose.ui.graphics.toArgb
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.saime.app.ui.theme.DarkSaimeColors
import fr.saime.app.ui.theme.LightSaimeColors
import fr.saime.app.ui.theme.SaimeColors
import kotlin.test.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Tout ce que le système peint avant Compose a déjà la couleur de fond de l'application. */
@RunWith(AndroidJUnit4::class)
class LaunchThemeTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    @Config(qualifiers = "notnight")
    fun `en theme clair le lancement est creme`() = assertLaunchMatches(LightSaimeColors)

    @Test
    @Config(qualifiers = "night")
    fun `en theme sombre le lancement est sombre`() = assertLaunchMatches(DarkSaimeColors)

    private fun assertLaunchMatches(colors: SaimeColors) {
        val background = colors.background.toArgb()

        val activity = context.packageManager.getActivityInfo(ComponentName(context, MainActivity::class.java), 0)
        val launch = ContextThemeWrapper(context, activity.themeResource)
        assertEquals(background, launch.resolve(android.R.attr.windowSplashScreenBackground).data)
        assertEquals(
            R.drawable.ic_launcher_foreground,
            launch.resolve(android.R.attr.windowSplashScreenAnimatedIcon).resourceId,
        )

        val afterLaunch = launch.resolve(androidx.core.splashscreen.R.attr.postSplashScreenTheme).resourceId
        assertEquals(context.applicationInfo.theme, afterLaunch)
        val window = ContextThemeWrapper(context, afterLaunch)
        assertEquals(background, (window.getDrawableAttribute(android.R.attr.windowBackground) as ColorDrawable).color)
        assertEquals(if (colors.isDark) 0 else -1, window.resolve(android.R.attr.isLightTheme).data)
    }

    private fun Context.resolve(attribute: Int) = TypedValue().also { check(theme.resolveAttribute(attribute, it, true)) }

    private fun Context.getDrawableAttribute(attribute: Int) =
        theme.obtainStyledAttributes(intArrayOf(attribute)).use { it.getDrawable(0) }
}
