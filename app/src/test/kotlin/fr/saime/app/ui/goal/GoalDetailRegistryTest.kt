package fr.saime.app.ui.goal

import androidx.test.ext.junit.runners.AndroidJUnit4
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import fr.saime.domain.model.GoalId
import javax.inject.Inject
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
@Config(application = HiltTestApplication::class)
class GoalDetailRegistryTest {

    @get:Rule
    val hilt = HiltAndroidRule(this)

    @Inject lateinit var registry: GoalDetailRegistry

    @Test
    fun `chaque objectif fournit son écran de détail`() {
        hilt.inject()
        val screens = GoalId.entries.map(registry::screenFor)
        assertEquals(GoalId.entries.size, screens.toSet().size)
    }
}
