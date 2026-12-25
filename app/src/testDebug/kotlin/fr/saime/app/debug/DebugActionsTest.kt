package fr.saime.app.debug

import android.os.Bundle
import androidx.test.ext.junit.runners.AndroidJUnit4
import dagger.hilt.android.testing.BindValueIntoMap
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import dagger.multibindings.StringKey
import fr.saime.app.data.usage.NoUsageAccess
import fr.saime.domain.model.Entry
import fr.saime.domain.model.EntryMeta
import fr.saime.domain.model.EntrySource
import fr.saime.domain.model.GoalId
import fr.saime.domain.repo.DayRepository
import fr.saime.domain.repo.EntryRepository
import fr.saime.domain.repo.SettingsRepository
import fr.saime.domain.usecase.WaterActions
import java.time.LocalDate
import javax.inject.Inject
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Les actions de debug, sur le vrai graphe Hilt et les vrais dépôts. */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
@Config(application = HiltTestApplication::class)
class DebugActionsTest {
    @get:Rule
    val hilt = HiltAndroidRule(this)

    @get:Rule
    val noUsageAccess = NoUsageAccess()

    @Inject lateinit var actions: DebugActions
    @Inject lateinit var clock: DebugClock
    @Inject lateinit var settings: SettingsRepository
    @Inject lateinit var entries: EntryRepository
    @Inject lateinit var days: DayRepository
    @Inject lateinit var water: WaterActions

    /** Ce que fait le module Hilt d'un autre ticket : une action et une clé de `DUMP`, sans toucher à ce paquet. */
    @BindValueIntoMap
    @StringKey("HELLO")
    val otherAction: DebugAction = DebugAction { extras -> "bonjour ${extras.required("name")}" }

    @BindValueIntoMap
    @StringKey("nextAlarm")
    val otherSection: DumpSection = DumpSection { JsonPrimitive("21:00") }

    @Before
    fun inject() {
        hilt.inject()
        clock.reset()
    }

    private fun bundle(extras: Array<out Pair<String, Any>>) = Bundle().apply {
        for ((key, value) in extras) when (value) {
            is Float -> putFloat(key, value)
            is Int -> putInt(key, value)
            is Boolean -> putBoolean(key, value)
            else -> putString(key, value.toString())
        }
    }

    private suspend fun run(action: String, vararg extras: Pair<String, Any>): String {
        val outcome = actions.run(action, bundle(extras))
        assertTrue(outcome.success, outcome.text)
        return outcome.text
    }

    private suspend fun fail(action: String, vararg extras: Pair<String, Any>): String {
        val outcome = actions.run(action, bundle(extras))
        assertFalse(outcome.success, outcome.text)
        return outcome.text
    }

    private suspend fun dump(): JsonObject = Json.parseToJsonElement(run("DUMP")).jsonObject

    private fun JsonObject.at(path: String): JsonElement =
        path.split('.').fold(this as JsonElement) { json, key -> json.jsonObject[key] ?: JsonNull }

    private fun JsonObject.text(path: String): String = at(path).jsonPrimitive.content

    private fun JsonObject.met(): String = "${text("today.met")}/${text("today.active")}"

    private fun JsonObject.outcomes(): List<String> =
        at("streak.outcomes").jsonObject.values.map { it.jsonPrimitive.content }

    private fun JsonObject.celebrations(): List<String> =
        at("celebrations").jsonArray.map { it.jsonPrimitive.content.substringBefore(':') }

    @Test
    fun `un autre module ajoute une action et une clé de DUMP sans modifier ce paquet`() = runTest {
        assertEquals("bonjour Saime", run("HELLO", "name" to "Saime"))
        assertEquals("21:00", dump().text("nextAlarm"))
    }

    @Test
    fun `une demande incorrecte est refusée avec la marche à suivre`() = runTest {
        assertContains(fail("HELO"), "HELLO")
        assertContains(fail("SEED"), "scenario")
        assertContains(fail("SEED", "scenario" to "streak7"), "streak6")
        assertContains(fail("SET_TIME", "at" to "demain"), "2026-12-25T21:00")
        assertContains(fail("FAKE", "goal" to "WATER", "value" to 3f), "STEPS")
        assertContains(fail("FAKE", "goal" to "STEPS", "value" to "beaucoup"), "beaucoup")
        assertContains(fail("FAKE", "goal" to "STEPS", "value" to -1f), "-1")
    }

    @Test
    fun `fresh, accueil terminé et rien d'autre`() = runTest {
        run("SEED", "scenario" to "month")
        run("SEED", "scenario" to "fresh")

        val state = dump()
        assertEquals("true", state.text("onboardingDone"))
        assertEquals(clock.today().toString(), state.text("startDate"))
        assertEquals("0", state.text("streak.current"))
        assertEquals("20", state.text("xp.total"))
        assertEquals(emptyList(), state.outcomes())
        assertEquals(emptyList(), entries.getRange(LocalDate.EPOCH..clock.today().plusYears(1)))
        assertEquals(emptyList(), state.celebrations())
    }

    @Test
    fun `streak6, la prochaine validation donne un gel`() = runTest {
        run("SEED", "scenario" to "streak6")

        val before = dump()
        assertEquals("6", before.text("streak.current"))
        assertEquals("4/7", before.met())
        assertEquals("1", before.text("streak.freezes"))
        assertEquals(List(6) { "VALIDATED" }, before.outcomes())
        assertEquals(emptyList(), before.celebrations())

        repeat(3) { water.addGlass() }

        val after = dump()
        assertEquals("7", after.text("streak.current"))
        assertEquals("2", after.text("streak.freezes"))
        assertContains(after.celebrations(), "freeze_earned")
    }

    @Test
    fun `streak29, la prochaine validation atteint le palier de 30`() = runTest {
        run("SEED", "scenario" to "streak29")

        val before = dump()
        assertEquals("29", before.text("streak.current"))
        assertEquals("4/7", before.met())
        assertEquals("CARDIO", before.text("today.goals.SPORT.dueStep"))

        repeat(3) { water.addGlass() }
        assertContains(dump().celebrations(), "streak_milestone")
    }

    @Test
    fun `broken, une série de 12 perdue hier sans gel ni réparation possible`() = runTest {
        run("SEED", "scenario" to "broken")

        val state = dump()
        assertEquals("0", state.text("streak.current"))
        assertEquals("12", state.text("streak.best"))
        assertEquals("0", state.text("streak.freezes"))
        assertEquals("MISSED", state.text("yesterday.outcome"))
        assertEquals(JsonNull, state.at("streak.repairOffer"))
        assertEquals(listOf("streak_lost"), state.celebrations())
        assertEquals("2/7", state.met())
    }

    @Test
    fun `repairable, une série perdue hier à rétablir avec 6 objectifs`() = runTest {
        run("SEED", "scenario" to "repairable")

        val state = dump()
        assertEquals("0", state.text("streak.current"))
        assertEquals("5", state.text("streak.repairOffer.lostStreak"))
        assertEquals("6", state.text("streak.repairOffer.goalsNeeded"))
        assertEquals("4/7", state.met())
        assertEquals("MISSED", state.text("yesterday.outcome"))

        repeat(3) { water.addGlass() }
        val session = mapOf(EntryMeta.TYPE to state.text("today.goals.SPORT.dueStep"))
        entries.put(Entry(0, GoalId.SPORT, clock.today(), clock.now(), 35.0, EntrySource.MANUAL, meta = session))
        run("REFRESH")

        val repaired = dump()
        assertEquals("6", repaired.text("streak.current"))
        assertEquals("REPAIRED", repaired.text("yesterday.outcome"))
    }

    @Test
    fun `perfect_yesterday, un coffre à ouvrir`() = runTest {
        run("SEED", "scenario" to "perfect_yesterday")

        val state = dump()
        assertEquals("PERFECT", state.text("yesterday.outcome"))
        assertEquals("4", state.text("streak.current"))
        assertEquals(1, state.at("chestsToOpen").jsonArray.size)
        assertEquals(listOf("chest_available"), state.celebrations())
    }

    @Test
    fun `month, 30 jours avec tous les résultats possibles`() = runTest {
        run("SEED", "scenario" to "month")

        val state = dump()
        assertEquals(
            listOf(
                "VALIDATED", "VALIDATED", "PERFECT", "VALIDATED", "VALIDATED", "FROZEN", "VALIDATED", "PERFECT",
                "VALIDATED", "VALIDATED", "FROZEN", "VALIDATED", "REPAIRED", "VALIDATED", "VALIDATED", "PERFECT",
                "PAUSED", "PAUSED", "VALIDATED", "VALIDATED", "PERFECT", "FROZEN", "VALIDATED", "MISSED", "MISSED",
                "VALIDATED", "VALIDATED", "PERFECT", "VALIDATED", "VALIDATED",
            ),
            state.outcomes(),
        )
        assertEquals("5", state.text("streak.current"))
        assertEquals("4/7", state.met())
        assertEquals(emptyList(), state.celebrations())
        assertEquals(0, state.at("chestsToOpen").jsonArray.size)
        // Les courbes varient : aucune valeur de pas ne se répète d'un jour à l'autre.
        val steps = days.getRange(LocalDate.EPOCH..clock.today()).map { day -> day.goals.first().value }
        assertTrue(steps.zipWithNext().all { (a, b) -> a != b }, steps.toString())
    }

    @Test
    fun `evening_danger, 21 h, 3 sur 5 et une série de 10 en danger`() = runTest {
        run("SEED", "scenario" to "evening_danger")

        val state = dump()
        assertEquals("21", state.text("now").substringAfter('T').substringBefore(':'))
        assertEquals("3/7", state.met())
        assertEquals("5", state.text("today.threshold"))
        assertEquals("10", state.text("streak.current"))
        assertEquals("true", state.text("streak.atRisk"))
        assertEquals("WILTING", state.text("mascot.mood"))
        assertEquals("1500.0", state.text("today.goals.WATER.value"))
    }

    @Test
    fun `chaque scénario se charge, à toute heure et depuis n'importe quel état`() = runTest {
        for (time in listOf("2027-03-28T00:01", "2027-03-28T12:00", "2027-03-28T23:59")) {
            run("SET_TIME", "at" to time)
            for (name in Scenarios.all.keys) {
                run("SEED", "scenario" to name)
                val today = clock.today()
                assertEquals(today.toString(), dump().text("today.date"), "$name à $time")
                assertTrue(entries.getDay(today).all { it.at <= clock.now() }, "$name à $time")
            }
        }
    }

    @Test
    fun `FAKE force la valeur d'un objectif automatique, puis lui rend la main`() = runTest {
        run("SEED", "scenario" to "fresh")
        val today = clock.today()
        entries.put(Entry(0, GoalId.STEPS, today, clock.now(), 42.0, EntrySource.HEALTH_CONNECT, "day"))

        run("FAKE", "goal" to "STEPS", "value" to 10_500f)
        run("FAKE", "goal" to "SLEEP_DURATION", "value" to 455)
        run("FAKE", "goal" to "SCREEN_TIME", "value" to "16", "package" to "com.instagram.android")

        val state = dump()
        fun goal(name: String, day: String = "today") =
            state.text("$day.goals.$name.value") to state.text("$day.goals.$name.status")
        assertEquals("10500.0" to "MET", goal("STEPS"))
        assertEquals("455.0" to "MET", goal("SLEEP_DURATION"))
        assertEquals("16.0" to "MISSED", goal("SCREEN_TIME"))
        assertContains(fail("FAKE", "goal" to "SCREEN_TIME", "value" to 1, "package" to "autre"), "instagram")

        run("FAKE", "goal" to "STEPS", "clear" to true)
        assertEquals("42.0", dump().text("today.goals.STEPS.value"))
    }

    @Test
    fun `FAKE BEDTIME donne le coucher d'hier, rangé avec la nuit de ce matin`() = runTest {
        run("SEED", "scenario" to "streak6")
        fun JsonObject.bedtime(day: String) = text("$day.goals.BEDTIME.status")

        run("FAKE", "goal" to "BEDTIME", "value" to "23:10")

        val forced = dump()
        assertEquals("670.0", forced.text("yesterday.goals.BEDTIME.value"))
        assertEquals("MET", forced.bedtime("yesterday"))
        assertEquals("PENDING", forced.bedtime("today"))
        assertEquals("6", forced.text("yesterday.met"))

        run("FAKE", "goal" to "BEDTIME", "clear" to true)
        assertEquals("UNKNOWN", dump().bedtime("yesterday"))
    }

    @Test
    fun `FAKE corrige aussi hier, mais pas une journée figée`() = runTest {
        run("SEED", "scenario" to "streak6")
        val yesterday = clock.today().minusDays(1)

        run("FAKE", "goal" to "STEPS", "value" to 100, "date" to yesterday.toString())

        assertEquals("4", dump().text("yesterday.met"))
        assertContains(
            fail("FAKE", "goal" to "STEPS", "value" to 100, "date" to yesterday.minusDays(1).toString()),
            "figé",
        )
    }

    @Test
    fun `passer minuit clôture la journée et fait avancer la série`() = runTest {
        run("SEED", "scenario" to "streak6")
        repeat(3) { water.addGlass() }
        val today = clock.today()
        val tomorrow = today.plusDays(1)

        run("SET_TIME", "at" to "${tomorrow}T00:05")
        run("REFRESH")

        val state = dump()
        assertEquals("$tomorrow", state.text("today.date"))
        assertEquals("$today", state.text("yesterday.date"))
        assertEquals("true", state.text("yesterday.closed"))
        assertEquals("VALIDATED", state.text("yesterday.outcome"))
        assertEquals("7", state.text("streak.current"))

        run("SET_TIME", "at" to "now")
        run("REFRESH")
        assertEquals("$today", dump().text("today.date"))
    }

    @Test
    fun `RESET efface tout, remet l'heure réelle et peut ramener à l'accueil`() = runTest {
        run("SEED", "scenario" to "month")
        run("SET_TIME", "at" to "2027-02-03T12:00")

        run("RESET", "onboarding" to true)

        assertEquals("PT0S", clock.offset.toString())
        assertFalse(settings.get().onboardingDone)
        assertNull(settings.get().startDate)
        assertEquals(emptyList(), entries.getRange(LocalDate.EPOCH..clock.today().plusYears(1)))
        assertEquals("0", dump().text("xp.total"))

        run("RESET")
        assertTrue(settings.get().onboardingDone)
    }

    @Test
    fun `un extra se lit quel que soit son type`() {
        val extras = Bundle().apply {
            putFloat("a", 10_500f)
            putInt("b", 3)
        }
        assertEquals("10500.0", extras.required("a"))
        assertEquals("3", extras.required("b"))
    }
}
