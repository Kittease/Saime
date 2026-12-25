package fr.saime.domain.engine.sport

import fr.saime.domain.model.SportCycle
import fr.saime.domain.model.SportStepType
import fr.saime.domain.model.SportStepType.CARDIO
import fr.saime.domain.model.SportStepType.REST
import fr.saime.domain.model.SportStepType.STRENGTH
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CycleEditTest {
    private fun day(position: Int, vararg steps: SportStepType) = DayCycle(SportCycle(steps.toList()), position)

    private val default = day(1, CARDIO, STRENGTH, REST)

    @Test
    fun `une étape s'ajoute à la fin sans changer celle qui est due`() {
        assertEquals(day(1, CARDIO, STRENGTH, REST, CARDIO), CycleEdit.Add(CARDIO).applyTo(default))
        assertEquals(day(0, CARDIO), CycleEdit.Add(CARDIO).applyTo(day(0)))
    }

    @Test
    fun `retirer une autre étape garde celle qui est due`() {
        assertEquals(day(0, STRENGTH, REST), CycleEdit.Remove(0).applyTo(default))
        assertEquals(day(1, CARDIO, STRENGTH), CycleEdit.Remove(2).applyTo(default))
    }

    @Test
    fun `retirer l'étape due passe à la suivante, ou au début après la dernière`() {
        assertEquals(day(1, CARDIO, REST), CycleEdit.Remove(1).applyTo(default))
        assertEquals(day(0, CARDIO, STRENGTH), CycleEdit.Remove(2).applyTo(default.copy(position = 2)))
    }

    @Test
    fun `la dernière étape restante ne se retire pas`() {
        val single = day(0, STRENGTH)
        assertFalse(single.canRemoveStep)
        assertTrue(default.canRemoveStep)
        assertEquals(single, CycleEdit.Remove(0).applyTo(single))
    }

    @Test
    fun `déplacer une étape garde la même étape due, quels que soient le départ et l'arrivée`() {
        // Quatre étapes, chacune reconnaissable à sa place d'origine grâce à la position due.
        val steps = listOf(CARDIO, STRENGTH, REST, CARDIO)
        for (from in steps.indices) for (to in steps.indices) {
            val order = steps.indices.toMutableList().apply { add(to, removeAt(from)) }
            for (due in steps.indices) {
                val moved = CycleEdit.Move(from, to).applyTo(DayCycle(SportCycle(steps), due))
                assertEquals(order.map { steps[it] }, moved.cycle.steps)
                assertEquals(due, order[moved.position], "de $from à $to, étape due $due")
            }
        }
    }

    @Test
    fun `reprendre à une étape ne change que l'étape due`() {
        assertEquals(default.copy(position = 2), CycleEdit.ResumeAt(2).applyTo(default))
    }

    @Test
    fun `une étape qui n'existe plus ne change rien`() {
        val edits = listOf(
            CycleEdit.Remove(3), CycleEdit.Remove(-1), CycleEdit.Move(3, 0), CycleEdit.Move(0, 3), CycleEdit.ResumeAt(3),
        )
        edits.forEach { assertEquals(default, it.applyTo(default), "$it") }
    }

    @Test
    fun `une position hors du cycle compte comme la première étape`() {
        assertEquals(day(1, REST, CARDIO, STRENGTH), CycleEdit.Move(2, 0).applyTo(default.copy(position = 7)))
    }
}
