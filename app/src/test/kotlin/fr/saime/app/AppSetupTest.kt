package fr.saime.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlin.test.assertEquals
import kotlin.test.assertIs
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Test d'exemple de l'amorçage : prouve que Robolectric démarre l'application (Hilt compris) et lit
 * ses ressources. À supprimer dès que le module a de vrais tests.
 */
@RunWith(AndroidJUnit4::class)
class AppSetupTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun `l'application demarre sous Robolectric`() {
        assertIs<SaimeApplication>(context)
        assertEquals("fr.saime.app", context.packageName)
    }

    @Test
    fun `le nom de l'application est lu dans les ressources`() {
        assertEquals("Saime", context.getString(R.string.app_name))
    }
}
