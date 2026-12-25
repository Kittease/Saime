package fr.saime.app.screentime

import fr.saime.domain.time.FixedClock
import java.time.Duration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class WatchStatsTest {
    private val clock = FixedClock("2026-12-25T15:00")
    private val stats = WatchStats(clock)

    @Test
    fun `chaque événement se compte à part, avec l'heure du dernier`() {
        assertEquals(0, stats[WatchEvent.GUARD].count)
        assertNull(stats[WatchEvent.GUARD].last)

        stats.count(WatchEvent.PROBE)
        clock.advance(Duration.ofSeconds(2))
        stats.count(WatchEvent.PROBE)
        assertEquals(WatchStats.Tally(2, clock.now()), stats[WatchEvent.PROBE])
        assertEquals(0, stats[WatchEvent.GUARD].count)
    }

    @Test
    fun `seul le processeur consommé écran éteint s'additionne, extinction en cours comprise`() {
        stats.noteScreen(on = true, cpu = 1_000)
        assertEquals(0, stats.screenOffCpuMillis(cpu = 5_000))

        stats.noteScreen(on = false, cpu = 5_000)
        // Une veille relancée écran éteint redit que l'écran est éteint.
        stats.noteScreen(on = false, cpu = 5_100)
        assertEquals(300, stats.screenOffCpuMillis(cpu = 5_300))

        stats.noteScreen(on = true, cpu = 5_400)
        stats.noteScreen(on = false, cpu = 9_000)
        assertEquals(450, stats.screenOffCpuMillis(cpu = 9_050))
    }
}
