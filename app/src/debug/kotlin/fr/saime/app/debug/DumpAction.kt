package fr.saime.app.debug

import android.os.Bundle
import fr.saime.app.sync.TodayStateHolder
import fr.saime.app.ui.mascot.MascotVoice
import fr.saime.domain.engine.mascot.MascotLine
import fr.saime.domain.model.DaySummary
import fr.saime.domain.repo.DayRepository
import fr.saime.domain.repo.SettingsRepository
import fr.saime.domain.usecase.RefreshDay
import fr.saime.domain.usecase.RefreshResult
import javax.inject.Inject
import javax.inject.Provider
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/** `DUMP` : l'état du jour en JSON, tel que les écrans le voient. Il ne rafraîchit que si rien ne l'a encore fait. */
class DumpAction @Inject constructor(
    private val clock: DebugClock,
    private val settings: SettingsRepository,
    private val days: DayRepository,
    private val holder: TodayStateHolder,
    private val refreshDay: RefreshDay,
    private val mascotVoice: MascotVoice,
    private val sections: Map<String, @JvmSuppressWildcards Provider<DumpSection>>,
) : DebugAction {
    override suspend fun run(extras: Bundle): String {
        val state = holder.state.value ?: refreshDay()
        val settings = settings.get()
        val yesterday = days.getDay(state.today.date.minusDays(1))
        val line = mascotVoice.line.first()
        val contributed = sections.mapValues { (_, section) -> section.get().read() }
        return buildJsonObject {
            put("now", clock.localTime().toString())
            put("clockOffset", clock.offset.toString())
            put("onboardingDone", settings.onboardingDone)
            put("startDate", settings.startDate?.toString())
            putJsonObject("today") { day(state.today, state) }
            if (yesterday != null) putJsonObject("yesterday") { day(yesterday, state) }
            streak(state)
            progress(state, line)
            contributed.forEach { (name, json) -> put(name, json) }
        }.toString()
    }
}

private fun JsonObjectBuilder.day(day: DaySummary, state: RefreshResult) {
    put("date", day.date.toString())
    put("met", day.metCount)
    put("active", day.activeCount)
    put("threshold", day.threshold)
    put("closed", day.closed)
    put("outcome", day.outcome.name)
    put("xp", day.xp)
    putJsonObject("goals") {
        day.goals.forEach { goal ->
            putJsonObject(goal.goal.name) {
                put("status", goal.status.name)
                put("value", goal.value)
                put("target", goal.target)
                if (day.date == state.today.date) put("streak", state.streak.goals.getValue(goal.goal).current)
                goal.detail.forEach { (key, value) -> put(key, value) }
            }
        }
    }
}

private fun JsonObjectBuilder.streak(state: RefreshResult) = putJsonObject("streak") {
    val streak = state.streak
    put("current", streak.current)
    put("best", streak.best)
    put("atRisk", streak.atRisk)
    put("freezes", streak.freezeStock)
    // La veille dont le coucher, pas encore connu, décidera.
    streak.pendingDay?.let { put("pendingDay", it.toString()) }
    streak.repairOffer?.let { offer ->
        putJsonObject("repairOffer") {
            put("lostStreak", offer.lostStreak)
            put("goalsNeeded", offer.goalsNeeded)
            put("lastChance", offer.lastChance)
        }
    }
    put("outcomes", outcomes(state))
}

/** Les 30 derniers jours, pour vérifier un calendrier ou une courbe. */
private fun outcomes(state: RefreshResult): JsonObject = buildJsonObject {
    state.streak.days.dropLast(1).takeLast(30).forEach { put(it.date.toString(), it.outcome.name) }
}

private fun JsonObjectBuilder.progress(state: RefreshResult, line: MascotLine?) {
    putJsonObject("xp") {
        put("total", state.totalXp)
        put("level", state.level.level)
        put("stage", state.level.stage.name)
        put("remaining", state.level.xpRemaining)
    }
    putJsonObject("mascot") {
        put("mood", state.mascot.mood.name)
        put("situation", state.mascot.situation.name)
        put("line", line?.text)
    }
    putJsonObject("sport") {
        put("position", state.player.sportPosition)
        put("cyclesCompleted", state.player.sportCyclesCompleted)
    }
    putJsonArray("chestsToOpen") { state.player.chests.filter { it.openedOn == null }.forEach { add("${it.earnedOn}") } }
    putJsonArray("badges") { state.badges.earned.forEach { add(it.badge.name) } }
    putJsonArray("celebrations") { state.player.pendingCelebrations.forEach { add(it.key) } }
}
