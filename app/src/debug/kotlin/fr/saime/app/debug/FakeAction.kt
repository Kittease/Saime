package fr.saime.app.debug

import android.os.Bundle
import fr.saime.domain.model.Entry
import fr.saime.domain.model.EntryKeys
import fr.saime.domain.model.EntryMeta
import fr.saime.domain.model.EntrySource
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.Settings
import fr.saime.domain.model.TrackedApp
import fr.saime.domain.repo.DayRepository
import fr.saime.domain.repo.EntryRepository
import fr.saime.domain.repo.SettingsRepository
import fr.saime.domain.time.Clock
import fr.saime.domain.time.bedtimeToMinutes
import fr.saime.domain.usecase.RefreshDay
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeParseException
import javax.inject.Inject

/**
 * `FAKE --es goal STEPS --ef value 10500` : forcer la valeur d'un objectif automatique, puis rafraîchir.
 *
 * - `--es date 2026-12-24` : une autre journée qu'aujourd'hui, à partir d'hier ;
 * - `BEDTIME` vise hier par défaut : la dernière nuit donne le coucher de la veille, et celui d'aujourd'hui est à venir ;
 * - `--es package com.instagram.android` : l'application visée par `SCREEN_TIME`, la première suivie par défaut ;
 * - `--ez clear true` à la place de `value` : rendre la main aux vraies données et aux saisies.
 */
class FakeAction @Inject constructor(
    private val clock: Clock,
    private val settings: SettingsRepository,
    private val entries: EntryRepository,
    private val days: DayRepository,
    private val refreshDay: RefreshDay,
) : DebugAction {
    override suspend fun run(extras: Bundle): String {
        val goal = goal(extras.required("goal"))
        val latest = if (goal == GoalId.BEDTIME) clock.today().minusDays(1) else clock.today()
        val date = extras.optional("date")?.let(::date) ?: latest
        // Un coucher est rangé avec sa nuit, au jour du réveil.
        val storedOn = if (goal == GoalId.BEDTIME) date.plusDays(1) else date
        // Une journée plus ancienne est figée : la valeur serait enregistrée sans aucun effet.
        require(date >= clock.today().minusDays(1)) { "$date est figé : seuls hier et la suite se recalculent" }
        val app = if (goal == GoalId.SCREEN_TIME) settings.get().trackedApp(extras.optional("package")) else null
        val key = app?.packageName ?: if (goal == GoalId.STEPS) EntryKeys.DAY else EntryKeys.NIGHT

        if (extras.optional("clear")?.toBooleanStrict() == true) {
            entries.deleteByKey(goal, storedOn, EntrySource.DEBUG, key)
        } else {
            entries.put(
                Entry(
                    goal = goal,
                    date = storedOn,
                    at = clock.now(),
                    value = value(goal, extras.required("value")),
                    source = EntrySource.DEBUG,
                    key = key,
                    meta = when (goal) {
                        GoalId.STEPS -> mapOf(EntryMeta.LAST_DATA_AT to clock.now().toString())
                        else -> app?.let { mapOf(EntryMeta.LABEL to it.label) }.orEmpty()
                    },
                ),
            )
        }
        refreshDay()
        val progress = days.getDay(date)?.goals?.find { it.goal == goal }
            ?: return "$goal enregistré pour le $date, sans effet pour l'instant (jour à venir ou objectif inactif)"
        return "$goal le $date : ${progress.value} (cible ${progress.target}), ${progress.status}"
    }

    private fun goal(name: String): GoalId = requireNotNull(AUTOMATIC.find { it.name == name }) {
        "objectif « $name » impossible à forcer, au choix : $AUTOMATIC"
    }

    private fun date(text: String): LocalDate = try {
        LocalDate.parse(text)
    } catch (e: DateTimeParseException) {
        throw IllegalArgumentException("date illisible « $text », attendu 2026-12-25", e)
    }

    /** Dans l'unité de l'objectif ; un coucher s'écrit aussi `23:10`. */
    private fun value(goal: GoalId, text: String): Double {
        if (goal == GoalId.BEDTIME && ':' in text) {
            return try {
                bedtimeToMinutes(LocalTime.parse(text)).toDouble()
            } catch (e: DateTimeParseException) {
                throw IllegalArgumentException("heure illisible « $text », attendu 23:10", e)
            }
        }
        return requireNotNull(text.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 }) { "valeur illisible « $text »" }
    }

    /** Le moteur ignore une application qui n'est pas suivie : mieux vaut le dire. */
    private fun Settings.trackedApp(packageName: String?): TrackedApp =
        requireNotNull(trackedApps.find { packageName == null || it.packageName == packageName }) {
            "application non suivie, au choix : ${trackedApps.map { it.packageName }}"
        }

    private companion object {
        /** Les autres additionnent toutes les sources : une valeur `DEBUG` s'ajouterait sans rien forcer. */
        val AUTOMATIC = listOf(GoalId.STEPS, GoalId.SCREEN_TIME, GoalId.SLEEP_DURATION, GoalId.BEDTIME)
    }
}
