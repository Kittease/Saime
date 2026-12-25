package fr.saime.app.notif

import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dagger.hilt.android.testing.HiltTestApplication
import fr.saime.domain.engine.notif.NotificationChannelId
import kotlin.test.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(application = HiltTestApplication::class)
class NotificationChannelsTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun `les canaux du planificateur et de la veille et du minuteur existent, avec leur importance`() {
        NotificationChannels(context).create()

        val importances = context.getSystemService(NotificationManager::class.java)
            .notificationChannels.associate { it.id to it.importance }
        assertEquals(
            mapOf(
                "reminders" to NotificationManager.IMPORTANCE_DEFAULT,
                "streak" to NotificationManager.IMPORTANCE_HIGH,
                "recap" to NotificationManager.IMPORTANCE_DEFAULT,
                "screen_live" to NotificationManager.IMPORTANCE_HIGH,
                "watch" to NotificationManager.IMPORTANCE_LOW,
                "focus" to NotificationManager.IMPORTANCE_HIGH,
            ),
            importances,
        )
        assertEquals(emptySet(), NotificationChannelId.entries.map { it.id }.toSet() - importances.keys)
    }
}
