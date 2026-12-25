package fr.saime.domain.engine.sport

import fr.saime.domain.model.Entry
import fr.saime.domain.model.EntryMeta
import fr.saime.domain.model.EntrySource
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.PausePeriod
import fr.saime.domain.model.SportCycle
import fr.saime.domain.model.SportStepType
import fr.saime.domain.model.SportStepType.CARDIO
import fr.saime.domain.model.SportStepType.REST
import fr.saime.domain.model.SportStepType.STRENGTH
import java.time.Instant
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SportCycleEngineTest {
    private val default = SportCycle()
    private val noSession = emptyList<Entry>()

    private fun entry(goal: GoalId, meta: Map<String, String> = emptyMap()) = Entry(
        goal = goal,
        date = LocalDate.of(2026, 12, 22),
        at = Instant.parse("2026-12-22T17:00:00Z"),
        value = 30.0,
        source = EntrySource.MANUAL,
        meta = meta,
    )

    private fun session(type: SportStepType) = entry(GoalId.SPORT, mapOf(EntryMeta.TYPE to type.name))

    private fun cycleOf(vararg steps: SportStepType) = SportCycle(steps.toList())

    private fun dueStep(cycle: SportCycle, state: SportCycleState) = SportCycleEngine.dueStep(cycle, state.position)

    @Test
    fun `trois jours réussis parcourent le cycle par défaut et en terminent un`() {
        var state = SportCycleState(cyclesCompleted = 4)
        val days = listOf(CARDIO to listOf(session(CARDIO)), STRENGTH to listOf(session(STRENGTH)), REST to noSession)
        days.forEach { (expectedStep, entries) ->
            assertEquals(4, state.cyclesCompleted)
            assertEquals(expectedStep, dueStep(default, state))
            assertTrue(SportCycleEngine.evaluate(expectedStep, entries).met)
            state = SportCycleEngine.close(default, state, entries)
        }
        assertEquals(CARDIO, dueStep(default, state))
        assertEquals(SportCycleState(position = 0, cyclesCompleted = 5), state)
    }

    @Test
    fun `sans séance un jour de cardio, le cardio reste dû le lendemain`() {
        assertEquals(
            SportDayResult(CARDIO, met = false, bonus = false, advances = false),
            SportCycleEngine.evaluate(CARDIO, noSession),
        )
        val next = SportCycleEngine.close(default, SportCycleState(), noSession)
        assertEquals(SportCycleState(), next)
        assertEquals(CARDIO, dueStep(default, next))
    }

    @Test
    fun `une séance de renfo un jour de cardio atteint l'objectif sans avancer le cycle`() {
        val entries = listOf(session(STRENGTH))
        assertEquals(
            SportDayResult(CARDIO, met = true, bonus = false, advances = false),
            SportCycleEngine.evaluate(CARDIO, entries),
        )
        assertEquals(SportCycleState(), SportCycleEngine.close(default, SportCycleState(), entries))
    }

    @Test
    fun `plusieurs séances le même jour n'avancent le cycle que d'une étape`() {
        val entries = listOf(session(STRENGTH), session(CARDIO), session(CARDIO))
        assertEquals(SportCycleState(position = 1), SportCycleEngine.close(default, SportCycleState(), entries))
    }

    @Test
    fun `une séance de type inconnu atteint l'objectif sans avancer le cycle`() {
        val result = SportCycleEngine.evaluate(CARDIO, listOf(entry(GoalId.SPORT)))
        assertTrue(result.met)
        assertFalse(result.advances)
    }

    @Test
    fun `les entrées des autres objectifs ne sont pas des séances`() {
        val entries = listOf(entry(GoalId.WATER), entry(GoalId.STEPS))
        assertFalse(SportCycleEngine.evaluate(CARDIO, entries).met)
        assertFalse(SportCycleEngine.evaluate(REST, entries).bonus)
    }

    @Test
    fun `un jour de repos est atteint sans rien faire et avance à la clôture`() {
        assertEquals(
            SportDayResult(REST, met = true, bonus = false, advances = true),
            SportCycleEngine.evaluate(REST, noSession),
        )
        assertEquals(
            SportCycleState(position = 0, cyclesCompleted = 1),
            SportCycleEngine.close(default, SportCycleState(position = 2), noSession),
        )
    }

    @Test
    fun `une séance un jour de repos est un bonus sans effet sur la position`() {
        val resting = SportCycleState(position = 2)
        for (type in listOf(CARDIO, STRENGTH)) {
            val entries = listOf(session(type))
            val result = SportCycleEngine.evaluate(REST, entries)
            assertTrue(result.met)
            assertTrue(result.bonus)
            assertEquals(
                SportCycleEngine.close(default, resting, noSession),
                SportCycleEngine.close(default, resting, entries),
            )
        }
    }

    @Test
    fun `une position hors d'un cycle raccourci reprend à la première étape sans compter de cycle`() {
        val shortened = cycleOf(CARDIO, STRENGTH)
        for (position in listOf(2, 7, -1)) {
            val state = SportCycleState(position, cyclesCompleted = 3)
            assertEquals(CARDIO, dueStep(shortened, state))
            assertEquals(SportCycleState(0, 3), SportCycleEngine.close(shortened, state, noSession))
            assertEquals(SportCycleState(1, 3), SportCycleEngine.close(shortened, state, listOf(session(CARDIO))))
        }
    }

    @Test
    fun `un cycle vide est atteint d'office et n'avance jamais`() {
        val empty = cycleOf()
        for (position in listOf(0, 2)) {
            val state = SportCycleState(position, cyclesCompleted = 3)
            assertTrue(SportCycleEngine.evaluate(dueStep(empty, state), noSession).met)
            assertEquals(SportCycleState(0, 3), SportCycleEngine.close(empty, state, noSession))
            assertEquals(SportCycleState(0, 3), SportCycleEngine.close(empty, state, listOf(session(CARDIO))))
        }
    }

    @Test
    fun `un cycle entièrement en repos est atteint d'office et ne compte aucun cycle terminé`() {
        val resting = cycleOf(REST, REST)
        var state = SportCycleState(cyclesCompleted = 3)
        for (expectedPosition in listOf(1, 0, 1, 0)) {
            assertTrue(SportCycleEngine.evaluate(dueStep(resting, state), noSession).met)
            state = SportCycleEngine.close(resting, state, noSession)
            assertEquals(SportCycleState(expectedPosition, 3), state)
        }
    }

    @Test
    fun `un cycle personnalisé suit son ordre et sa longueur`() {
        val cycle = cycleOf(STRENGTH, CARDIO, CARDIO, REST, STRENGTH)
        var state = SportCycleState()
        for (step in cycle.steps) {
            assertEquals(step, dueStep(cycle, state))
            state = SportCycleEngine.close(cycle, state, if (step == REST) noSession else listOf(session(step)))
        }
        assertEquals(SportCycleState(position = 0, cyclesCompleted = 1), state)
    }

    @Test
    fun `trois jours manqués clôturés d'un coup valent trois clôtures quotidiennes`() {
        val missed = List(3) { noSession }
        // Depuis le repos, le cycle revient au cardio, qui reste dû ensuite.
        val expected = mapOf(
            0 to SportCycleState(0, 0),
            1 to SportCycleState(1, 0),
            2 to SportCycleState(0, 1),
        )
        for ((position, end) in expected) {
            var daily = SportCycleState(position)
            repeat(3) { daily = SportCycleEngine.close(default, daily, noSession) }
            assertEquals(end, daily)
            assertEquals(end, SportCycleEngine.closeAll(default, SportCycleState(position), missed))
        }
    }

    @Test
    fun `des journées différentes clôturées d'un coup le sont dans l'ordre`() {
        val days = listOf(listOf(session(CARDIO)), noSession, listOf(session(STRENGTH)), noSession)
        assertEquals(SportCycleState(0, 1), SportCycleEngine.closeAll(default, SportCycleState(), days))
        assertEquals(SportCycleState(), SportCycleEngine.closeAll(default, SportCycleState(), emptyList()))
    }

    // --- Aperçu

    private val today = LocalDate.of(2026, 12, 25)

    @Test
    fun `l'aperçu déroule deux semaines de cycle à partir de l'étape due`() {
        val preview = SportCycleEngine.preview(default, position = 1, today)

        assertEquals(List(14) { today.plusDays(it.toLong()) }, preview.map { it.date })
        assertEquals(List(14) { default.steps[(it + 1) % 3] }, preview.map { it.step })
    }

    @Test
    fun `l'aperçu donne ce que donneraient des clôtures avec chaque séance faite`() {
        val cycle = cycleOf(CARDIO, CARDIO, REST, STRENGTH, REST)
        var state = SportCycleState(position = 3)
        SportCycleEngine.preview(cycle, state.position, today).forEach { (_, step) ->
            assertEquals(dueStep(cycle, state), step)
            state = SportCycleEngine.close(cycle, state, listOf(session(STRENGTH), session(CARDIO)))
        }
    }

    @Test
    fun `l'aperçu saute les jours de pause sans perdre l'étape due`() {
        val pause = PausePeriod(from = today.minusDays(3), until = today.plusDays(1))

        assertEquals(
            listOf(null, null, STRENGTH, REST, CARDIO),
            SportCycleEngine.preview(default, position = 1, today, days = 5, pause).map { it.step },
        )
        assertTrue(SportCycleEngine.preview(default, 0, today, pause = PausePeriod(today)).all { it.step == null })
    }

    @Test
    fun `l'aperçu d'un cycle vide ou raccourci ne plante pas`() {
        assertTrue(SportCycleEngine.preview(cycleOf(), position = 4, today).all { it.step == REST })
        assertEquals(CARDIO, SportCycleEngine.preview(default, position = 4, today).first().step)
    }
}
