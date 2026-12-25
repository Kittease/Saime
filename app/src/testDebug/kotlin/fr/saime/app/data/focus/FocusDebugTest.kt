package fr.saime.app.data.focus

import android.os.Bundle
import androidx.test.ext.junit.runners.AndroidJUnit4
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import fr.saime.app.data.usage.NoUsageAccess
import fr.saime.app.debug.DebugActions
import fr.saime.app.debug.DebugClock
import javax.inject.Inject
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** `FOCUS` et la clé `focus` de `DUMP`, sur le vrai graphe Hilt. */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
@Config(application = HiltTestApplication::class)
class FocusDebugTest {
    @get:Rule
    val hilt = HiltAndroidRule(this)

    @get:Rule
    val noUsageAccess = NoUsageAccess()

    @Inject lateinit var actions: DebugActions
    @Inject lateinit var clock: DebugClock

    @Before
    fun inject() {
        hilt.inject()
        clock.reset()
    }

    private suspend fun attempt(action: String, extras: Array<out Pair<String, String>>) =
        actions.run(action, Bundle().apply { extras.forEach { (key, value) -> putString(key, value) } })

    private suspend fun run(action: String, vararg extras: Pair<String, String>): String {
        val outcome = attempt(action, extras)
        assertTrue(outcome.success, outcome.text)
        return outcome.text
    }

    private suspend fun dump() = Json.parseToJsonElement(run("DUMP")).jsonObject.getValue("focus").jsonObject
    private fun JsonObject.text(key: String) = getValue(key).jsonPrimitive.content
    private fun JsonObject.number(key: String) = getValue(key).jsonPrimitive.int

    @Test
    fun `SET_TIME fait défiler un focus, sync le note et RESET efface tout`() = runTest {
        run("RESET")
        assertEquals("IDLE", dump().text("phase"))
        run("SET_TIME", "at" to "2026-12-25T10:00")
        run("FOCUS", "do" to "start")
        assertEquals("RUNNING", dump().text("phase"))
        assertTrue(dump().number("remainingSeconds") in 1_490..1_500)

        run("SET_TIME", "at" to "2026-12-25T10:26")
        with(dump()) {
            assertEquals("SHORT_BREAK", text("kind"))
            assertEquals(1, number("endsNotSaved"))
            assertEquals(0, number("completedToday"))
        }
        assertContains(run("FOCUS", "do" to "sync"), "segments finis : 1, focus notés : 1")
        assertEquals(0, dump().number("endsNotSaved"))
        assertEquals(1, dump().number("completedToday"))

        run("RESET")
        assertEquals("IDLE", dump().text("phase"))
        assertEquals(0, dump().number("completedToday"))
    }

    @Test
    fun `seconds raccourcit le segment en cours`() = runTest {
        run("RESET")
        run("FOCUS", "do" to "start", "seconds" to "20")
        assertEquals(20, dump().number("plannedSeconds"))
        assertTrue(dump().number("remainingSeconds") in 10..20)
    }

    @Test
    fun `une demande incorrecte dit quoi corriger`() = runTest {
        run("RESET")
        val unknown = attempt("FOCUS", arrayOf("do" to "dormir"))
        assertFalse(unknown.success)
        assertContains(unknown.text, "start")
        assertFalse(attempt("FOCUS", arrayOf("do" to "sync", "seconds" to "20")).success)
        assertFalse(attempt("FOCUS", arrayOf("do" to "start", "seconds" to "0")).success)
        assertEquals("IDLE", dump().text("phase"))
    }
}
