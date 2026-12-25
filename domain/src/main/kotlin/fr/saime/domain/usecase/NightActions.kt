package fr.saime.domain.usecase

import fr.saime.domain.model.Entry
import fr.saime.domain.model.EntryKeys
import fr.saime.domain.model.EntryMeta
import fr.saime.domain.model.EntrySource
import fr.saime.domain.model.GoalId
import fr.saime.domain.repo.EntryRepository
import fr.saime.domain.time.Clock
import fr.saime.domain.time.bedtimeToMinutes
import java.time.LocalDate
import java.time.LocalTime

private const val MINUTES_PER_DAY = 24 * 60

/** La nuit saisie à la main. Elle s'ajoute à la donnée de la montre sans l'effacer, et l'emporte sur elle. */
class NightActions(
    private val clock: Clock,
    private val entries: EntryRepository,
    private val gesture: UserGesture,
) {
    /**
     * Saisit ou corrige la nuit qui se termine le matin de [date]. Une valeur `null` n'est pas touchée : on peut ne
     * corriger que la durée, ou que le coucher.
     *
     * La durée compte pour [date], le coucher pour la veille (conception §2.2). La nuit d'hier garde donc sa durée
     * modifiable, mais son coucher compte pour avant-hier : le corriger seul est refusé.
     */
    suspend fun saveNight(
        sleepMinutes: Int? = null,
        bedtime: LocalTime? = null,
        date: LocalDate = clock.today(),
    ): ActionResult {
        require(sleepMinutes != null || bedtime != null) { "Rien à enregistrer" }
        require(sleepMinutes == null || sleepMinutes in 0..MINUTES_PER_DAY) { "Durée impossible : $sleepMinutes" }
        if (sleepMinutes == null && date < clock.today()) return ActionResult.Refused(Refusal.DAY_LOCKED)
        return gesture.performOn(date) {
            entries.putAll(
                listOfNotNull(
                    sleepMinutes?.let {
                        correction(GoalId.SLEEP_DURATION, date, it, meta = nightBounds(date, bedtime, it))
                    },
                    bedtime?.let { correction(GoalId.BEDTIME, date, bedtimeToMinutes(it)) },
                ),
            )
            true
        }
    }

    /** Efface la saisie manuelle de la durée et du coucher : la donnée de la montre, s'il y en a une, reprend la main. */
    suspend fun clearCorrection(date: LocalDate = clock.today()): ActionResult = gesture.performOn(date) {
        val corrected = entries.getDay(date)
            .filter { it.goal in NIGHT_GOALS && it.source == EntrySource.MANUAL && it.key == EntryKeys.NIGHT }
        corrected.forEach { entries.delete(it.id) }
        corrected.isNotEmpty()
    }

    private fun correction(goal: GoalId, date: LocalDate, value: Int, meta: Map<String, String> = emptyMap()) = Entry(
        goal = goal,
        date = date,
        at = clock.now(),
        value = value.toDouble(),
        source = EntrySource.MANUAL,
        key = EntryKeys.NIGHT,
        meta = meta,
    )

    /** Début et fin de la nuit, connus seulement quand la durée et le coucher sont saisis ensemble. */
    private fun nightBounds(date: LocalDate, bedtime: LocalTime?, sleepMinutes: Int): Map<String, String> {
        if (bedtime == null) return emptyMap()
        val evening = if (bedtime >= LocalTime.NOON) date.minusDays(1) else date
        val start = evening.atTime(bedtime).atZone(clock.zone()).toInstant()
        return mapOf(
            EntryMeta.START to start.toString(),
            EntryMeta.END to start.plusSeconds(sleepMinutes * 60L).toString(),
        )
    }

    private companion object {
        val NIGHT_GOALS = setOf(GoalId.SLEEP_DURATION, GoalId.BEDTIME)
    }
}
