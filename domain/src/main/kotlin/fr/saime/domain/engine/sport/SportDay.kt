package fr.saime.domain.engine.sport

import fr.saime.domain.model.Entry
import fr.saime.domain.model.EntryMeta
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.PlayerState
import fr.saime.domain.model.Settings
import fr.saime.domain.model.SportCycle
import fr.saime.domain.model.SportStepType
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.roundToInt

/** Le cycle tel qu'il était un jour donné : hier garde le sien, même si les réglages ont changé depuis. */
data class DayCycle(val cycle: SportCycle, val position: Int)

/**
 * Le cycle du [date], aujourd'hui ou hier. `null` pour hier si sa clôture n'a pas laissé de trace : une séance ajoutée
 * ce jour-là ne serait pas relue.
 */
fun PlayerState.sportCycleOn(date: LocalDate, today: LocalDate, settings: Settings): DayCycle? {
    val closure = lastClosure?.takeIf { it.date == date }
    return when {
        closure != null -> DayCycle(closure.settings.sportCycle, closure.sportBefore.position)
        date == today -> DayCycle(settings.sportCycle, sportPosition)
        else -> null
    }
}

enum class CycleStepState {
    /** Franchie dans le cycle en cours. */
    PASSED,

    /** Étape du jour, pas encore faite. */
    DUE,

    /** Étape du jour, faite : jour de repos compris. */
    DUE_DONE,
    UPCOMING,
}

data class CycleStep(val type: SportStepType, val state: CycleStepState)

data class SportSession(
    val id: Long,
    /** `CARDIO` ou `STRENGTH` ; `null` s'il n'est pas connu. */
    val type: SportStepType?,
    /** `null` si elle n'est pas connue. */
    val durationMinutes: Int?,
    /** Début de la séance si elle vient de la montre, sinon moment de la saisie. */
    val at: LocalDateTime,
    val fromWatch: Boolean,
    /** Notée le lendemain : [at] n'est pas l'heure de la séance. */
    val addedLater: Boolean,
)

/** Le sport d'une journée, tel que l'écran de détail le montre (conception §2.2). */
data class SportDay(
    val dueStep: SportStepType,
    /** Le cycle entier, dans l'ordre. */
    val path: List<CycleStep>,
    /** Ce qui viendra une fois l'étape du jour franchie. */
    val nextStep: SportStepType,
    /** L'étape du jour est franchie : la séance due est faite, ou c'est un jour de repos. */
    val dueDone: Boolean,
    /** De la plus récente à la plus ancienne. */
    val sessions: List<SportSession>,
) {
    val isRest: Boolean get() = dueStep == SportStepType.REST

    /** Type à présélectionner pour une séance choisie à la main. */
    val suggestedType: SportStepType get() = if (isRest) SportStepType.CARDIO else dueStep

    companion object {
        /** @param entries entrées de la journée [date], tous objectifs confondus, dans l'ordre du dépôt. */
        fun of(date: LocalDate, entries: List<Entry>, day: DayCycle, zone: ZoneId): SportDay {
            val dueStep = SportCycleEngine.dueStep(day.cycle, day.position)
            val done = SportCycleEngine.evaluate(dueStep, entries).advances
            // Un cycle vide ne demande que du repos : c'est aussi ce qu'il montre.
            val steps = day.cycle.steps.ifEmpty { listOf(SportStepType.REST) }
            val position = day.position.takeIf { it in steps.indices } ?: 0
            return SportDay(
                dueStep = dueStep,
                path = steps.mapIndexed { index, type ->
                    CycleStep(
                        type,
                        when {
                            index < position -> CycleStepState.PASSED
                            index > position -> CycleStepState.UPCOMING
                            done -> CycleStepState.DUE_DONE
                            else -> CycleStepState.DUE
                        },
                    )
                },
                nextStep = steps[(position + 1) % steps.size],
                dueDone = done,
                sessions = entries.filter { it.goal == GoalId.SPORT }.asReversed().map { it.toSession(date, zone) },
            )
        }

        private fun Entry.toSession(date: LocalDate, zone: ZoneId): SportSession {
            val time = at.atZone(zone).toLocalDateTime()
            return SportSession(
                id = id,
                type = SportStepType.entries.find { it.name == meta[EntryMeta.TYPE] },
                durationMinutes = value.roundToInt().takeIf { it > 0 },
                at = time,
                fromWatch = key != null,
                addedLater = time.toLocalDate() > date,
            )
        }
    }
}
