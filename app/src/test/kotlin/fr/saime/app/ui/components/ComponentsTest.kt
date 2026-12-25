package fr.saime.app.ui.components

import android.content.Context
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.saime.app.ui.theme.SaimeTheme
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ComponentsTest {

    @get:Rule
    val compose = createComposeRule()

    private var target by mutableFloatStateOf(0.7f)
    private val shown = mutableListOf<Float>()

    /** Affiche une jauge et note chaque valeur qu'elle prend, image par image. */
    private fun showProgress() = compose.setContent {
        SaimeTheme {
            val value by animatedProgress(target)
            shown += value
        }
    }

    private fun setAnimatorScale(scale: Float) {
        val resolver = ApplicationProvider.getApplicationContext<Context>().contentResolver
        Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, scale)
    }

    @Test
    fun `une jauge se remplit depuis zero`() {
        showProgress()
        compose.waitForIdle()
        assertEquals(0f, shown.first())
        assertTrue(shown.size > 5, "$shown")
        assertEquals(0.7f, shown.last())
    }

    @Test
    fun `sans animations une jauge ne prend que ses valeurs finales`() {
        setAnimatorScale(0f)
        showProgress()
        compose.waitForIdle()
        target = 0.9f
        compose.waitForIdle()
        assertEquals(listOf(0.7f, 0.9f), shown.distinct())
    }

    @Test
    fun `un bouton desactive ne reagit pas`() {
        var taps = 0
        compose.setContent {
            SaimeTheme {
                Column {
                    SaimeButton("Actif", { taps++ })
                    SaimeButton("Inactif", { taps += 100 }, enabled = false)
                }
            }
        }
        compose.onNodeWithText("Inactif").assertIsNotEnabled().performClick()
        compose.onNodeWithText("Actif").performClick()
        compose.waitForIdle()
        assertEquals(1, taps)
    }
}
