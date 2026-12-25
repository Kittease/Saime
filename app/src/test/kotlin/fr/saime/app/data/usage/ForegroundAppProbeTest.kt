package fr.saime.app.data.usage

import android.app.Application
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.saime.domain.time.FixedClock
import java.time.Duration
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class ForegroundAppProbeTest {
    private val clock = FixedClock("2026-12-25T18:00")
    private val log = FakeUsageEventLog()
    private val probe = ForegroundAppProbe(UsageAccess(context()), log, clock)

    @Before
    fun grant() = context().setUsageAccess(granted = true)

    @Test
    fun `suit l'application à l'écran d'un appel à l'autre`() = runTest {
        log.events = listOf(resumed("2026-12-25T17:20"))
        assertEquals(INSTA, probe.foregroundPackage())

        // Ouverte depuis longtemps, sans nouvel événement : toujours là.
        clock.advance(Duration.ofMinutes(30))
        assertEquals(INSTA, probe.foregroundPackage())

        log.events = log.events!! + paused("2026-12-25T18:30") + resumed("2026-12-25T18:30", CHROME)
        assertEquals(CHROME, probe.foregroundPackage())

        clock.advance(Duration.ofMinutes(1))
        log.events = log.events!! + screenLeft("2026-12-25T18:31")
        assertNull(probe.foregroundPackage())
    }

    @Test
    fun `après le premier appel, seuls les derniers événements sont relus`() = runTest {
        probe.foregroundPackage()
        clock.advance(Duration.ofSeconds(2))
        probe.foregroundPackage()

        val (first, second) = log.reads.map { Duration.between(it.start, it.endInclusive) }
        assertTrue(first >= Duration.ofDays(1))
        assertTrue(second < Duration.ofSeconds(15), "$second")
    }

    @Test
    fun `un événement arrivé en retard dans le journal est pris en compte`() = runTest {
        assertNull(probe.foregroundPackage())
        clock.advance(Duration.ofSeconds(2))
        log.events = listOf(resumed("2026-12-25T17:59:59"))
        assertEquals(INSTA, probe.foregroundPackage())
    }

    @Test
    fun `sans l'accès, aucune réponse, puis tout est relu quand il revient`() = runTest {
        log.events = listOf(resumed("2026-12-25T17:20"))
        context().setUsageAccess(granted = false)
        assertNull(probe.foregroundPackage())

        context().setUsageAccess(granted = true)
        assertEquals(INSTA, probe.foregroundPackage())
    }

    @Test
    fun `une horloge du téléphone reculée ne bloque pas la lecture`() = runTest {
        probe.foregroundPackage()
        clock.set("2026-12-25T15:00")
        log.events = listOf(resumed("2026-12-25T14:50"))
        assertEquals(INSTA, probe.foregroundPackage())
    }
}
