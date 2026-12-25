package fr.saime.app.screentime

import android.app.Application
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.saime.app.sync.DaySync
import fr.saime.domain.repo.InMemoryDayRepository
import fr.saime.domain.repo.InMemoryEntryRepository
import fr.saime.domain.repo.InMemoryPlayerRepository
import fr.saime.domain.repo.InMemorySettingsRepository
import fr.saime.domain.source.DayListener
import fr.saime.domain.time.FixedClock
import fr.saime.domain.usecase.RefreshDay
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class LiveWatchViewModelTest {
    private val settings = InMemorySettingsRepository()

    /** Le réglage tel que le voient les abonnés : c'est l'un d'eux qui relance le service. */
    private val seen = mutableListOf<Boolean>()
    private val refreshDay = RefreshDay(
        FixedClock("2026-12-25T18:00"), settings, InMemoryEntryRepository(), InMemoryDayRepository(),
        InMemoryPlayerRepository(), sources = emptySet(),
        listeners = setOf(DayListener { _, _ -> seen += settings.get().notifications.liveWatch }),
    )

    @Before
    fun setMain() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun resetMain() = Dispatchers.resetMain()

    @Test
    fun `changer le réglage l'enregistre, puis rafraîchit la journée`() = runTest {
        val viewModel = LiveWatchViewModel(settings, DaySync(refreshDay))
        viewModel.setEnabled(false)
        viewModel.setEnabled(true)
        assertEquals(listOf(false, true), seen)
        assertEquals(true, settings.get().notifications.liveWatch)
    }
}
