package fr.saime.app.time

import androidx.test.ext.junit.runners.AndroidJUnit4
import dagger.hilt.android.testing.BindValue
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import fr.saime.domain.time.Clock
import fr.saime.domain.time.FixedClock
import java.time.LocalDate
import javax.inject.Inject
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Fournir `@ClockOverride` suffit à remplacer l'horloge de toute l'application. */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
@Config(application = HiltTestApplication::class)
class ClockOverrideTest {
    @get:Rule
    val hilt = HiltAndroidRule(this)

    private val shifted = FixedClock("2027-02-03T21:00")

    @BindValue
    @ClockOverride
    val override: Clock = shifted

    @Inject lateinit var clock: Clock

    @Test
    fun `l'horloge injectée suit le remplacement`() {
        hilt.inject()

        assertEquals(LocalDate.of(2027, 2, 3), clock.today())
        shifted.set("2027-02-04T00:05")
        assertEquals(LocalDate.of(2027, 2, 4), clock.today())
    }
}
