package fr.saime.domain.engine.checkup

import java.time.Duration
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CheckupTest {
    private val now = Instant.parse("2026-12-25T14:00:00Z")

    /** Tout ce qui s'accorde est accordé, la montre vient de transmettre. */
    private val healthy = CheckFacts(
        watchApp = WatchAppLink.CONNECTED,
        healthConnectAvailable = true,
        granted = CheckItem.entries.toSet(),
        watchReceivedAt = now,
        liveWatchRunning = true,
    )

    private fun check(item: CheckItem, facts: CheckFacts) = Checkup.of(facts, now)[item]

    private fun assertToFix(issue: CheckIssue, item: CheckItem, facts: CheckFacts) {
        val result = check(item, facts)
        assertEquals(CheckState.TO_FIX, result.state, "$item")
        assertEquals(issue, result.issue, "$item")
    }

    @Test
    fun `tout accordé, chaque élément lisible est bon et aucun ne manque`() {
        val checkup = Checkup.of(healthy, now)
        assertEquals(CheckItem.entries, checkup.results.map { it.item })
        assertEquals(
            CheckItem.entries - CheckItem.AUTOSTART,
            checkup.results.filter { it.state == CheckState.OK }.map { it.item },
        )
        assertEquals(0, checkup.toFix)
        assertEquals(1, checkup.unverifiable)
    }

    @Test
    fun `le démarrage automatique n'est jamais annoncé bon`() {
        val nothing = healthy.copy(granted = emptySet())
        listOf(healthy, nothing).forEach {
            assertEquals(CheckState.UNVERIFIABLE, check(CheckItem.AUTOSTART, it).state)
        }
    }

    @Test
    fun `un accès retiré ne touche que son élément`() {
        // La batterie touche aussi la veille : voir plus bas.
        val grantable = CheckItem.entries - CheckItem.MI_FITNESS - CheckItem.AUTOSTART - CheckItem.LIVE_WATCH -
            CheckItem.BATTERY
        grantable.forEach { item ->
            val facts = healthy.copy(granted = healthy.granted - item)
            assertToFix(CheckIssue.ACCESS_MISSING, item, facts)
            assertEquals(1, Checkup.of(facts, now).toFix, "$item")
        }
    }

    @Test
    fun `sans Santé Connect, ses quatre lignes le disent`() {
        val facts = healthy.copy(healthConnectAvailable = false, granted = healthy.granted - CheckItem.HEALTH)
        CheckItem.HEALTH.forEach { assertToFix(CheckIssue.HEALTH_CONNECT_UNAVAILABLE, it, facts) }
        assertEquals(CheckState.OK, check(CheckItem.USAGE_STATS, facts).state)
    }

    @Test
    fun `une lecture en échec se distingue d'une absence de donnée`() {
        assertEquals(CheckState.OK, check(CheckItem.STEPS, healthy).state)
        assertNull(check(CheckItem.STEPS, healthy).lastDataAt)

        val failing = healthy.copy(failures = mapOf(CheckItem.STEPS to CheckIssue.STEPS_NOT_COUNTED))
        assertToFix(CheckIssue.STEPS_NOT_COUNTED, CheckItem.STEPS, failing)
        assertEquals(CheckState.OK, check(CheckItem.SLEEP, failing).state)
    }

    @Test
    fun `l'accès manquant passe avant l'échec qu'il provoque`() {
        val facts = healthy.copy(
            granted = healthy.granted - CheckItem.STEPS,
            failures = mapOf(CheckItem.STEPS to CheckIssue.READ_FAILED),
        )
        assertToFix(CheckIssue.ACCESS_MISSING, CheckItem.STEPS, facts)
    }

    @Test
    fun `la dernière donnée reste connue quand l'accès est retiré`() {
        val at = now - Duration.ofHours(1)
        val facts = healthy.copy(
            granted = healthy.granted - CheckItem.USAGE_STATS,
            lastData = mapOf(CheckItem.USAGE_STATS to at),
        )
        assertEquals(at, check(CheckItem.USAGE_STATS, facts).lastDataAt)
    }

    @Test
    fun `la montre est en retard au-delà de deux heures, ou si elle n'a rien envoyé`() {
        fun stateAfter(elapsed: Duration) =
            check(CheckItem.MI_FITNESS, healthy.copy(watchReceivedAt = now - elapsed)).state
        assertEquals(CheckState.OK, stateAfter(Duration.ofHours(2)))
        assertEquals(CheckState.LATE, stateAfter(Duration.ofHours(2).plusSeconds(1)))

        val silent = Checkup.of(healthy.copy(watchReceivedAt = null), now)
        assertEquals(CheckState.LATE, silent[CheckItem.MI_FITNESS].state)
        assertEquals(0, silent.toFix)
    }

    @Test
    fun `sans rien pouvoir lire, le silence de la montre n'est ni bon ni en retard`() {
        val facts = healthy.copy(watchReadable = false, watchReceivedAt = null)
        assertEquals(CheckState.UNVERIFIABLE, check(CheckItem.MI_FITNESS, facts).state)
    }

    @Test
    fun `Mi Fitness absent ou non relié est à corriger, même si ses mesures sont récentes`() {
        assertToFix(
            CheckIssue.NOT_INSTALLED,
            CheckItem.MI_FITNESS,
            healthy.copy(watchApp = WatchAppLink.NOT_INSTALLED),
        )
        assertToFix(
            CheckIssue.NOT_CONNECTED,
            CheckItem.MI_FITNESS,
            healthy.copy(watchApp = WatchAppLink.NOT_CONNECTED),
        )
    }

    @Test
    fun `une catégorie de notifications coupée se voit, sauf si tout est coupé`() {
        val muted = healthy.copy(channelMuted = true)
        assertToFix(CheckIssue.CHANNEL_MUTED, CheckItem.NOTIFICATIONS, muted)
        assertToFix(
            CheckIssue.ACCESS_MISSING,
            CheckItem.NOTIFICATIONS,
            muted.copy(granted = muted.granted - CheckItem.NOTIFICATIONS),
        )
    }

    @Test
    fun `la veille arrêtée est à corriger, sauf si elle est coupée dans les réglages`() {
        val stopped = healthy.copy(liveWatchRunning = false)
        assertToFix(CheckIssue.STOPPED, CheckItem.LIVE_WATCH, stopped)

        val off = check(CheckItem.LIVE_WATCH, stopped.copy(liveWatchOn = false))
        assertEquals(CheckState.OFF, off.state)
        assertNull(off.issue)
    }

    @Test
    fun `batterie restreinte, la veille n'est jamais annoncée bonne`() {
        val restricted = healthy.copy(granted = healthy.granted - CheckItem.BATTERY)
        assertToFix(CheckIssue.ACCESS_MISSING, CheckItem.BATTERY, restricted)
        assertToFix(CheckIssue.FREEZABLE, CheckItem.LIVE_WATCH, restricted)
        assertToFix(CheckIssue.STOPPED, CheckItem.LIVE_WATCH, restricted.copy(liveWatchRunning = false))
        assertEquals(CheckState.OFF, check(CheckItem.LIVE_WATCH, restricted.copy(liveWatchOn = false)).state)
    }
}
