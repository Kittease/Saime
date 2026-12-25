package fr.saime.domain.engine.sport

import fr.saime.domain.model.DayClosure
import fr.saime.domain.model.Entry
import fr.saime.domain.model.EntryMeta
import fr.saime.domain.model.EntrySource
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.PlayerState
import fr.saime.domain.model.Settings
import fr.saime.domain.model.SportCheckpoint
import fr.saime.domain.model.SportCycle
import fr.saime.domain.model.SportStepType
import fr.saime.domain.model.SportStepType.CARDIO
import fr.saime.domain.model.SportStepType.REST
import fr.saime.domain.model.SportStepType.STRENGTH
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SportDayTest {
    private val today = LocalDate.of(2026, 12, 25)
    private val yesterday = today.minusDays(1)

    private fun session(
        type: SportStepType,
        minutes: Int = 0,
        at: LocalDateTime = today.atTime(18, 0),
        id: Long = 1,
        key: String? = null,
    ) = Entry(
        id = id, goal = GoalId.SPORT, date = today, at = at.toInstant(ZoneOffset.UTC), value = minutes.toDouble(),
        source = EntrySource.MANUAL, key = key, meta = mapOf(EntryMeta.TYPE to type.name),
    )

    private fun day(position: Int, vararg entries: Entry, cycle: SportCycle = SportCycle()) =
        SportDay.of(today, entries.toList(), DayCycle(cycle, position), ZoneOffset.UTC)

    private val SportDay.states get() = path.map { it.state }

    @Test
    fun `le chemin montre l'étape du jour entre celles qui sont franchies et celles qui viennent`() {
        val day = day(position = 1)

        assertEquals(listOf(CARDIO, STRENGTH, REST), day.path.map { it.type })
        assertEquals(listOf(CycleStepState.PASSED, CycleStepState.DUE, CycleStepState.UPCOMING), day.states)
        assertEquals(STRENGTH, day.dueStep)
        assertEquals(REST, day.nextStep)
        assertFalse(day.dueDone)
    }

    @Test
    fun `seule une séance du type dû franchit l'étape`() {
        val other = day(0, session(STRENGTH))
        assertFalse(other.dueDone)
        assertEquals(CycleStepState.DUE, other.path.first().state)

        val done = day(0, session(STRENGTH), session(CARDIO, id = 2))
        assertTrue(done.dueDone)
        assertEquals(CycleStepState.DUE_DONE, done.path.first().state)
    }

    @Test
    fun `un jour de repos est franchi d'office et ramène au début du cycle`() {
        val day = day(position = 2)

        assertTrue(day.isRest)
        assertTrue(day.dueDone)
        assertEquals(CARDIO, day.nextStep)
        assertEquals(CARDIO, day.suggestedType)
        assertEquals(STRENGTH, day(position = 1).suggestedType)
    }

    @Test
    fun `un cycle raccourci reprend au début, un cycle vide est au repos`() {
        val short = day(position = 5, cycle = SportCycle(listOf(STRENGTH, REST)))
        assertEquals(listOf(CycleStepState.DUE, CycleStepState.UPCOMING), short.states)
        assertEquals(STRENGTH, short.dueStep)

        val empty = day(position = 0, cycle = SportCycle(emptyList()))
        assertEquals(listOf(CycleStep(REST, CycleStepState.DUE_DONE)), empty.path)
        assertEquals(REST, empty.nextStep)
    }

    @Test
    fun `les séances vont de la plus récente à la plus ancienne, sans les autres saisies`() {
        val watch = session(CARDIO, minutes = 32, at = today.atTime(7, 30), id = 1, key = "hc-1")
        val glass = watch.copy(id = 2, goal = GoalId.WATER, key = null)
        val late = session(STRENGTH, at = today.plusDays(1).atTime(9, 0), id = 3)

        assertEquals(
            listOf(
                SportSession(3, STRENGTH, null, today.plusDays(1).atTime(9, 0), fromWatch = false, addedLater = true),
                SportSession(1, CARDIO, 32, today.atTime(7, 30), fromWatch = true, addedLater = false),
            ),
            day(0, watch, glass, late).sessions,
        )
    }

    @Test
    fun `une séance sans type connu reste affichée`() {
        assertNull(day(0, session(CARDIO).copy(meta = emptyMap())).sessions.single().type)
    }

    @Test
    fun `hier garde le cycle et l'étape de sa clôture`() {
        val old = Settings(sportCycle = SportCycle(listOf(CARDIO, REST)))
        val player = PlayerState(
            sportPosition = 0,
            lastClosure = DayClosure(yesterday, old, SportCheckpoint(position = 1), SportCheckpoint(0, 1)),
        )

        assertEquals(DayCycle(old.sportCycle, 1), player.sportCycleOn(yesterday, today, Settings()))
        assertEquals(DayCycle(SportCycle(), 0), player.sportCycleOn(today, today, Settings()))
        assertNull(player.copy(lastClosure = null).sportCycleOn(yesterday, today, Settings()))
    }

    @Test
    fun `la durée se règle par pas de cinq minutes, entre zéro et le maximum`() {
        val input = SessionInput(CARDIO)
        assertFalse(input.canShorten)
        assertEquals(0, input.shorter().durationMinutes)
        assertEquals(5, input.longer().durationMinutes)
        assertEquals(0, input.copy(durationMinutes = 3).shorter().durationMinutes)

        val longest = input.copy(durationMinutes = SessionInput.MAX)
        assertFalse(longest.canLengthen)
        assertEquals(longest, longest.longer())
    }
}
