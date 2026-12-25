package fr.saime.domain.engine.focus

import fr.saime.domain.model.FocusOutcome.ABANDONED
import fr.saime.domain.model.FocusOutcome.COMPLETED
import fr.saime.domain.model.FocusSegmentKind
import fr.saime.domain.model.FocusSegmentKind.FOCUS
import fr.saime.domain.model.FocusSegmentKind.LONG_BREAK
import fr.saime.domain.model.FocusSegmentKind.SHORT_BREAK
import fr.saime.domain.model.FocusSession
import fr.saime.domain.model.FocusSettings
import fr.saime.domain.model.FocusStep
import fr.saime.domain.model.FocusTimer
import fr.saime.domain.time.FixedClock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class FocusEngineTest {
    private val clock = FixedClock("2026-12-25T10:00")
    private val today = LocalDate.of(2026, 12, 25)
    private var settings = FocusSettings()
    private var timer: FocusTimer = FocusTimer.Idle
    private val journal = mutableListOf<FocusSession>()

    private fun keep(change: FocusChange) = change.also {
        timer = it.timer
        journal += it.sessions
    }

    private fun act(action: FocusAction) = keep(FocusEngine.apply(action, timer, settings, clock.now(), clock.zone()))
    private fun settle() = keep(FocusEngine.settle(timer, settings, clock.now(), clock.zone()))
    private fun status() = FocusEngine.status(timer, settings, clock.now(), clock.zone())

    private fun minutes(count: Long) = clock.advance(Duration.ofMinutes(count))
    private fun step(kind: FocusSegmentKind, number: Int) = FocusStep(kind, number)
    private fun instantOf(time: String): Instant = FixedClock(time).now()

    private fun assertStatus(phase: FocusPhase, step: FocusStep?, remainingMinutes: Long) {
        val status = status()
        assertEquals(phase, status.phase)
        assertEquals(step, status.step)
        assertEquals(Duration.ofMinutes(remainingMinutes), status.remaining)
    }

    @Test
    fun `au repos, rien en cours et la durée d'un focus`() {
        assertStatus(FocusPhase.IDLE, step = null, remainingMinutes = 25)
        assertEquals(4, status().cycleLength)
        assertNull(status().endsAt)
        assertEquals(FocusChange(FocusTimer.Idle), settle())
    }

    @Test
    fun `démarrer lance le premier focus, dont le temps restant suit l'heure`() {
        act(FocusAction.START)
        assertStatus(FocusPhase.RUNNING, step(FOCUS, 1), remainingMinutes = 25)
        assertEquals(instantOf("2026-12-25T10:25"), status().endsAt)

        minutes(10)
        assertStatus(FocusPhase.RUNNING, step(FOCUS, 1), remainingMinutes = 15)
        assertEquals(Duration.ofMinutes(25), status().planned)
    }

    @Test
    fun `un cycle complet fait 4 focus, 3 pauses courtes et 1 pause longue, puis recommence`() {
        val seen = mutableListOf<Pair<FocusStep, Long>>()
        repeat(9) {
            if (status().phase != FocusPhase.RUNNING) act(FocusAction.START)
            seen += status().step!! to status().planned.toMinutes()
            clock.set(status().endsAt!!)
            assertEquals(1, settle().ended.size)
        }

        val cycle = listOf(
            step(FOCUS, 1) to 25L, step(SHORT_BREAK, 1) to 5L,
            step(FOCUS, 2) to 25L, step(SHORT_BREAK, 2) to 5L,
            step(FOCUS, 3) to 25L, step(SHORT_BREAK, 3) to 5L,
            step(FOCUS, 4) to 25L, step(LONG_BREAK, 4) to 15L,
        )
        assertEquals(cycle + cycle.first(), seen)
        assertEquals(5, journal.completedCount)
        assertEquals(journal.size, journal.completedCount)
    }

    @Test
    fun `à la fin d'un focus, la pause s'enchaîne et le focus est noté`() {
        act(FocusAction.START)
        val start = clock.now()
        minutes(26)

        val change = settle()

        assertEquals(listOf(step(FOCUS, 1)), change.ended.map { it.segment.step })
        assertEquals(instantOf("2026-12-25T10:25"), change.ended.single().endedAt)
        assertEquals(listOf(FocusSession(today, start, 1_500, 1_500, COMPLETED)), change.sessions)
        // La pause a commencé à l'heure de fin du focus, pas à celle du rattrapage.
        assertStatus(FocusPhase.RUNNING, step(SHORT_BREAK, 1), remainingMinutes = 4)
        assertEquals(emptyList(), settle().ended)
    }

    @Test
    fun `une fin de segment pile à l'heure est une fin`() {
        act(FocusAction.START)
        clock.set(instantOf("2026-12-25T10:25").minusMillis(1))
        assertEquals(emptyList(), settle().ended)
        clock.advance(Duration.ofMillis(1))
        assertEquals(1, settle().ended.size)
    }

    @Test
    fun `à la fin d'une pause, le focus suivant attend, aussi longtemps qu'il faut`() {
        act(FocusAction.START)
        minutes(24 * 60)

        assertEquals(listOf(step(FOCUS, 1), step(SHORT_BREAK, 1)), settle().ended.map { it.segment.step })

        assertStatus(FocusPhase.WAITING, step(FOCUS, 2), remainingMinutes = 25)
        assertNull(status().endsAt)
        act(FocusAction.START)
        assertStatus(FocusPhase.RUNNING, step(FOCUS, 2), remainingMinutes = 25)
    }

    @Test
    fun `sans enchaînement, la pause attend aussi`() {
        settings = settings.copy(autoStartBreak = false)
        act(FocusAction.START)
        minutes(60)
        settle()

        assertStatus(FocusPhase.WAITING, step(SHORT_BREAK, 1), remainingMinutes = 5)
        assertEquals(1, journal.completedCount)
    }

    @Test
    fun `plusieurs segments passés se rattrapent d'un coup, chacun à son heure`() {
        settings = settings.copy(autoStartFocus = true)
        act(FocusAction.START)
        minutes(25 + 5 + 25 + 5 + 10)

        val change = settle()

        assertEquals(
            listOf("10:25", "10:30", "10:55", "11:00").map { instantOf("2026-12-25T$it") },
            change.ended.map { it.endedAt },
        )
        assertEquals(listOf("10:00", "10:30").map { instantOf("2026-12-25T$it") }, change.sessions.map { it.startedAt })
        assertStatus(FocusPhase.RUNNING, step(FOCUS, 3), remainingMinutes = 15)
    }

    @Test
    fun `rattraper en une fois ou à chaque fin donne le même résultat`() {
        settings = settings.copy(autoStartFocus = true)
        act(FocusAction.START)
        val start = timer
        repeat(60) { minutes(1); settle() }

        assertEquals(FocusEngine.settle(start, settings, clock.now(), clock.zone()).timer, timer)
        assertEquals(FocusEngine.settle(start, settings, clock.now(), clock.zone()).sessions, journal)
    }

    @Test
    fun `tout enchaîné, un téléphone éteint des jours ne compte pas plus d'un cycle`() {
        settings = settings.copy(autoStartFocus = true)
        act(FocusAction.START)
        minutes(3 * 24 * 60)
        settle()

        assertEquals(4, journal.completedCount)
        assertStatus(FocusPhase.WAITING, step(FOCUS, 1), remainingMinutes = 25)
    }

    @Test
    fun `tout enchaîné, un nouveau cycle commence après la pause longue`() {
        settings = settings.copy(autoStartFocus = true)
        act(FocusAction.START)
        minutes(4 * 25 + 3 * 5 + 15 + 2)
        settle()

        assertStatus(FocusPhase.RUNNING, step(FOCUS, 1), remainingMinutes = 23)
    }

    @Test
    fun `suspendu, le temps ne passe plus, et repris, il repart d'où il était`() {
        act(FocusAction.START)
        minutes(10)
        act(FocusAction.PAUSE)
        assertStatus(FocusPhase.PAUSED, step(FOCUS, 1), remainingMinutes = 15)
        assertNull(status().endsAt)

        minutes(300)
        assertEquals(emptyList(), settle().ended)
        assertStatus(FocusPhase.PAUSED, step(FOCUS, 1), remainingMinutes = 15)

        act(FocusAction.RESUME)
        assertEquals(clock.now() + Duration.ofMinutes(15), status().endsAt)
        minutes(15)
        settle()
        // Un focus suspendu puis fini compte pour sa durée prévue, à l'heure où il a commencé.
        assertEquals(listOf(FocusSession(today, instantOf("2026-12-25T10:00"), 1_500, 1_500, COMPLETED)), journal)
    }

    @Test
    fun `une pause se suspend aussi`() {
        act(FocusAction.START)
        minutes(27)
        act(FocusAction.PAUSE)
        assertStatus(FocusPhase.PAUSED, step(SHORT_BREAK, 1), remainingMinutes = 3)
    }

    @Test
    fun `passer un focus l'abandonne et commence la pause`() {
        act(FocusAction.START)
        minutes(10)
        val change = act(FocusAction.SKIP)

        assertEquals(emptyList(), change.ended)
        assertEquals(listOf(FocusSession(today, instantOf("2026-12-25T10:00"), 1_500, 600, ABANDONED)), journal)
        assertEquals(0, journal.completedCount)
        assertStatus(FocusPhase.RUNNING, step(SHORT_BREAK, 1), remainingMinutes = 5)
    }

    @Test
    fun `passer une pause commence le focus suivant, même s'il ne s'enchaîne pas seul`() {
        act(FocusAction.START)
        minutes(26)
        settle()
        act(FocusAction.SKIP)

        assertStatus(FocusPhase.RUNNING, step(FOCUS, 2), remainingMinutes = 25)
        assertEquals(1, journal.size)
    }

    @Test
    fun `passer une pause qui attend commence le focus suivant`() {
        settings = settings.copy(autoStartBreak = false)
        act(FocusAction.START)
        minutes(30)
        settle()
        act(FocusAction.SKIP)

        assertStatus(FocusPhase.RUNNING, step(FOCUS, 2), remainingMinutes = 25)
    }

    @Test
    fun `passer un segment qui vient de finir ne passe pas aussi le suivant`() {
        act(FocusAction.START)
        minutes(25)
        act(FocusAction.SKIP)

        assertStatus(FocusPhase.RUNNING, step(SHORT_BREAK, 1), remainingMinutes = 5)
        assertEquals(1, journal.completedCount)
    }

    @Test
    fun `arrêter abandonne le focus et le cycle`() {
        act(FocusAction.START)
        minutes(26)
        act(FocusAction.SKIP)
        act(FocusAction.SKIP)
        minutes(10)
        act(FocusAction.PAUSE)
        minutes(10)
        act(FocusAction.STOP)

        assertEquals(FocusTimer.Idle, timer)
        assertEquals(listOf(COMPLETED, ABANDONED), journal.map { it.outcome })
        // Le temps suspendu ne compte pas.
        assertEquals(600, journal.last().doneSeconds)
        act(FocusAction.START)
        assertStatus(FocusPhase.RUNNING, step(FOCUS, 1), remainingMinutes = 25)
    }

    @Test
    fun `arrêter pendant une pause ou une attente ne note rien`() {
        act(FocusAction.START)
        minutes(26)
        settle()
        act(FocusAction.STOP)
        assertEquals(1, journal.size)

        act(FocusAction.START)
        minutes(60)
        assertEquals(FocusPhase.WAITING, status().phase)
        act(FocusAction.STOP)
        assertEquals(2, journal.completedCount)
        assertEquals(2, journal.size)
    }

    @Test
    fun `arrêter après la fin compte le focus comme terminé`() {
        act(FocusAction.START)
        minutes(25)
        act(FocusAction.STOP)

        assertEquals(FocusTimer.Idle, timer)
        assertEquals(listOf(COMPLETED), journal.map { it.outcome })
    }

    @Test
    fun `un geste sans objet ne change rien`() {
        for (action in FocusAction.entries - FocusAction.START) {
            assertEquals(FocusChange(FocusTimer.Idle), act(action), "$action")
        }
        act(FocusAction.START)
        val running = timer
        minutes(5)
        for (action in listOf(FocusAction.START, FocusAction.RESUME)) {
            assertEquals(FocusChange(running), act(action), "$action")
        }
        act(FocusAction.PAUSE)
        val paused = timer
        for (action in listOf(FocusAction.START, FocusAction.PAUSE)) {
            assertEquals(FocusChange(paused), act(action), "$action")
        }
    }

    @Test
    fun `un focus qui passe minuit compte pour le jour où il a commencé`() {
        clock.set("2026-12-25T23:50")
        settings = settings.copy(autoStartFocus = true)
        act(FocusAction.START)
        minutes(60)
        settle()

        assertEquals(listOf(today, today.plusDays(1)), journal.map { it.date })
    }

    @Test
    fun `changer de fuseau ne touche ni au temps restant ni au jour du focus`() {
        clock.set("2026-12-25T23:50")
        act(FocusAction.START)
        minutes(10)
        clock.moveTo(ZoneId.of("Asia/Tokyo"))
        assertStatus(FocusPhase.RUNNING, step(FOCUS, 1), remainingMinutes = 15)

        minutes(15)
        settle()
        assertEquals(today, journal.single().date)
    }

    @Test
    fun `le passage à l'heure d'été ne raccourcit pas un focus`() {
        clock.set("2027-03-28T01:50")
        act(FocusAction.START)
        minutes(20)
        assertStatus(FocusPhase.RUNNING, step(FOCUS, 1), remainingMinutes = 5)
    }

    @Test
    fun `l'heure reculée ne bloque pas le minuteur, il repart au pire pour toute sa durée`() {
        act(FocusAction.START)
        minutes(10)
        clock.set("2026-12-25T08:00")
        assertStatus(FocusPhase.RUNNING, step(FOCUS, 1), remainingMinutes = 25)
        settle()
        minutes(25)

        assertEquals(1, settle().ended.size)
    }

    @Test
    fun `des réglages changés pendant un segment s'appliquent au suivant`() {
        act(FocusAction.START)
        settings = settings.copy(focusMinutes = 50, shortBreakMinutes = 10, autoStartFocus = true)
        assertStatus(FocusPhase.RUNNING, step(FOCUS, 1), remainingMinutes = 25)

        minutes(25)
        settle()
        assertStatus(FocusPhase.RUNNING, step(SHORT_BREAK, 1), remainingMinutes = 10)
        minutes(10)
        settle()
        assertStatus(FocusPhase.RUNNING, step(FOCUS, 2), remainingMinutes = 50)
        assertEquals(1_500, journal.single().plannedSeconds)
    }

    @Test
    fun `un segment qui attend prend les derniers réglages`() {
        act(FocusAction.START)
        minutes(30)
        settle()
        settings = settings.copy(focusMinutes = 50)
        assertStatus(FocusPhase.WAITING, step(FOCUS, 2), remainingMinutes = 50)
    }

    @Test
    fun `un cycle raccourci en cours de route finit au focus en cours`() {
        act(FocusAction.START)
        repeat(4) { act(FocusAction.SKIP) }
        assertEquals(step(FOCUS, 3), status().step)
        settings = settings.copy(focusesPerCycle = 2)
        assertEquals(3, status().cycleLength)

        act(FocusAction.SKIP)
        assertEquals(step(LONG_BREAK, 3), status().step)
        act(FocusAction.SKIP)
        assertEquals(step(FOCUS, 1), status().step)
        assertEquals(2, status().cycleLength)
    }

    @Test
    fun `un réglage hors bornes, venu d'un fichier, est ramené à la borne`() {
        settings = FocusSettings(focusMinutes = 0, shortBreakMinutes = -3, focusesPerCycle = 0, autoStartFocus = true)
        act(FocusAction.START)
        assertStatus(FocusPhase.RUNNING, step(FOCUS, 1), remainingMinutes = 5)
        minutes(7)
        settle()

        assertIs<FocusTimer.Running>(timer)
        assertStatus(FocusPhase.RUNNING, step(FOCUS, 2), remainingMinutes = 4)
    }
}
