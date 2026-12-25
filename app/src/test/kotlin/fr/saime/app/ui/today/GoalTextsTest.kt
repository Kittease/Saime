package fr.saime.app.ui.today

import android.content.Context
import android.content.res.Resources
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.saime.domain.engine.day.DayEvaluator
import fr.saime.domain.model.Entry
import fr.saime.domain.model.EntrySource
import fr.saime.domain.model.GoalId
import fr.saime.domain.model.GoalProgress
import fr.saime.domain.model.GoalStatus
import fr.saime.domain.model.Settings
import fr.saime.domain.model.SportStepType
import java.time.Instant
import java.time.LocalDate
import kotlin.test.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Valeur et cible affichées sur les cartes, à partir de ce que rend vraiment le moteur. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "fr-rFR")
class GoalTextsTest {

    private val resources: Resources = ApplicationProvider.getApplicationContext<Context>().resources
    private val settings = Settings()

    private fun text(goal: GoalId, vararg values: Double, step: SportStepType = SportStepType.CARDIO): String {
        val key = if (goal == GoalId.SCREEN_TIME) "com.instagram.android" else null
        val entries = values.map {
            Entry(goal = goal, date = LocalDate.EPOCH, at = Instant.EPOCH, value = it, source = EntrySource.MANUAL, key = key)
        }
        val progress = DayEvaluator.evaluate(settings, entries, step, closed = false).goals.single { it.goal == goal }
        // Les espaces insécables, fines ou non, comptent ici comme des espaces.
        return resources.goalAmount(progress, settings).replace(Regex("[\u00A0\u202F]"), " ")
    }

    @Test
    fun `les valeurs mesurees se lisent avec leur cible`() {
        assertEquals("6 200 / 10 000 pas", text(GoalId.STEPS, 6_200.0))
        assertEquals("Instagram 9 / 15 min", text(GoalId.SCREEN_TIME, 9.0))
        assertEquals("Instagram 9 / 15 min", text(GoalId.SCREEN_TIME, 9.9))
        assertEquals("0 / 1 chapitre", text(GoalId.READING))
        assertEquals("7 h 05 / 7 h 30", text(GoalId.SLEEP_DURATION, 425.0))
        assertEquals("22 h 50, visé 23 h 00", text(GoalId.BEDTIME, 650.0))
        assertEquals("0 h 30, visé 23 h 00", text(GoalId.BEDTIME, 750.0))
    }

    @Test
    fun `l'eau passe des centilitres aux litres`() {
        assertEquals("0 / 2 L", text(GoalId.WATER))
        assertEquals("25 cL / 2 L", text(GoalId.WATER, 250.0))
        assertEquals("1 L / 2 L", text(GoalId.WATER, 750.0, 250.0))
        assertEquals("1,25 L / 2 L", text(GoalId.WATER, 1_250.0))
        assertEquals("1,5 L / 2 L", text(GoalId.WATER, 1_500.0))
    }

    @Test
    fun `une donnee pas encore recue ne s'affiche jamais comme un zero`() {
        assertEquals("Cible : 10 000 pas", text(GoalId.STEPS))
        assertEquals("Instagram : 15 min max", text(GoalId.SCREEN_TIME))
        assertEquals("Cible : 7 h 30", text(GoalId.SLEEP_DURATION))
        assertEquals("Coucher visé : 23 h 00", text(GoalId.BEDTIME))
    }

    @Test
    fun `le coucher d'hier se lit avec son resultat, ou ce qui l'attend`() {
        fun yesterday(status: GoalStatus, minutes: Double) = resources
            .lastBedtimeText(GoalProgress(GoalId.BEDTIME, status, minutes, 660.0, ratio = 0f, halfDone = false))
            .replace('\u00A0', ' ')
        assertEquals("Hier : 22 h 50, atteint", yesterday(GoalStatus.MET, 650.0))
        assertEquals("Hier : 2 h 45, raté", yesterday(GoalStatus.MISSED, 885.0))
        assertEquals("Hier : en attente de la nuit", yesterday(GoalStatus.UNKNOWN, 0.0))
        assertEquals("Hier : aucune mesure reçue", yesterday(GoalStatus.MISSED, 0.0))
    }

    @Test
    fun `le sport dit l'etape due`() {
        assertEquals("Cardio à faire", text(GoalId.SPORT))
        assertEquals("Renfo à faire", text(GoalId.SPORT, step = SportStepType.STRENGTH))
        assertEquals("Séance faite", text(GoalId.SPORT, 0.0))
        assertEquals("Jour de repos", text(GoalId.SPORT, step = SportStepType.REST))
        assertEquals("Repos, séance bonus", text(GoalId.SPORT, 30.0, step = SportStepType.REST))
    }
}
