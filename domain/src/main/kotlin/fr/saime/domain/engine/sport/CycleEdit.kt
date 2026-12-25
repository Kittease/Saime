package fr.saime.domain.engine.sport

import fr.saime.domain.model.SportStepType

/**
 * Un changement du cycle de sport (conception §2.2). L'étape due suit son étape quand les autres bougent autour
 * d'elle : seul [ResumeAt], ou son retrait, en désigne une autre.
 */
sealed interface CycleEdit {
    /** Ajoute une étape à la fin. */
    data class Add(val type: SportStepType) : CycleEdit

    /** Retire une étape, sauf la dernière qui reste. Si c'était celle due, la suivante le devient. */
    data class Remove(val index: Int) : CycleEdit

    /** Déplace une étape : [to] est sa place dans le cycle une fois déplacée. */
    data class Move(val from: Int, val to: Int) : CycleEdit

    /** L'étape due devient celle-ci. */
    data class ResumeAt(val index: Int) : CycleEdit

    /** Le cycle après ce changement ; le même s'il est refusé ou si l'étape n'existe plus. */
    fun applyTo(day: DayCycle): DayCycle {
        val steps = day.cycle.steps
        val due = day.position.takeIf { it in steps.indices } ?: 0
        return when (this) {
            is Add -> day.with(steps + type, due)
            is Remove -> if (index !in steps.indices || !day.canRemoveStep) {
                day
            } else {
                val left = steps.filterIndexed { i, _ -> i != index }
                // Retirer la dernière étape, si elle était due, fait repartir le cycle du début.
                day.with(left, if (index < due) due - 1 else due % left.size)
            }
            is Move -> if (from !in steps.indices || to !in steps.indices) {
                day
            } else {
                val moved = steps.toMutableList().apply { add(to, removeAt(from)) }
                day.with(
                    moved,
                    when (due) {
                        from -> to
                        in (from + 1)..to -> due - 1
                        in to..<from -> due + 1
                        else -> due
                    },
                )
            }
            is ResumeAt -> if (index in steps.indices) day.copy(position = index) else day
        }
    }
}

/** Un cycle garde au moins une étape. */
val DayCycle.canRemoveStep: Boolean get() = cycle.steps.size > 1

private fun DayCycle.with(steps: List<SportStepType>, position: Int) =
    DayCycle(cycle.copy(steps = steps), position)
