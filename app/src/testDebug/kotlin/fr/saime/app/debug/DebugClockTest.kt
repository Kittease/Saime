package fr.saime.app.debug

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import dagger.hilt.android.testing.UninstallModules
import fr.saime.domain.time.Clock
import fr.saime.domain.time.SystemClock
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import javax.inject.Inject
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** En debug, l'horloge injectée partout est celle qu'on décale. */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
@Config(application = HiltTestApplication::class)
class DebugClockTest {
    @get:Rule
    val hilt = HiltAndroidRule(this)

    @Inject lateinit var debugClock: DebugClock
    @Inject lateinit var clock: Clock

    @Test
    fun `décaler l'horloge change l'heure de toute l'application`() {
        hilt.inject()

        debugClock.setTo(LocalDateTime.parse("2027-02-03T23:59:30"))
        assertEquals(LocalDate.of(2027, 2, 3), clock.today())

        debugClock.setTo(LocalDateTime.parse("2027-02-04T00:05"))
        assertEquals(LocalDate.of(2027, 2, 4), clock.today())

        debugClock.reset()
        assertTrue(Duration.between(SystemClock.now(), clock.now()).abs() < Duration.ofSeconds(5))
    }

    @Test
    fun `le décalage survit au redémarrage de l'application`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        DebugClock(context).setTo(LocalDateTime.parse("2027-02-03T12:00"))

        assertEquals(LocalDate.of(2027, 2, 3), DebugClock(context).today())

        DebugClock(context).reset()
        assertEquals(Duration.ZERO, DebugClock(context).offset)
    }
}

/** Sans le module de debug, comme dans un build release. */
@HiltAndroidTest
@UninstallModules(DebugClockModule::class)
@RunWith(AndroidJUnit4::class)
@Config(application = HiltTestApplication::class)
class ReleaseClockTest {
    @get:Rule
    val hilt = HiltAndroidRule(this)

    @Inject lateinit var clock: Clock

    @Test
    fun `sans remplacement, l'horloge est celle du téléphone`() {
        hilt.inject()

        assertSame(SystemClock, clock)
    }
}
