package fr.saime.app.sync

import android.util.Log
import fr.saime.domain.source.SourceResult
import fr.saime.domain.usecase.RefreshDay
import javax.inject.Inject
import kotlin.time.measureTimedValue
import kotlinx.coroutines.CancellationException

/**
 * Un [RefreshDay] lancé par le système plutôt que par un geste (premier plan, travail périodique) : il note son
 * déroulement dans logcat, tag `SaimeSync`, et une erreur ne fait pas planter l'application.
 */
class DaySync @Inject constructor(private val refreshDay: RefreshDay) {

    /** @return faux si le rafraîchissement a échoué ; une source en échec ne suffit pas. */
    suspend fun run(trigger: String): Boolean = try {
        val (result, duration) = measureTimedValue { refreshDay() }
        result.sources.forEach { (id, outcome) ->
            if (outcome is SourceResult.Failure) Log.w(TAG, "Source $id en échec : ${outcome.message}", outcome.cause)
        }
        result.listenerFailures.forEach { Log.w(TAG, "Abonné en échec", it) }
        Log.i(TAG, "Rafraîchi ($trigger) en ${duration.inWholeMilliseconds} ms : ${result.today.date}")
        true
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "Rafraîchissement impossible ($trigger)", e)
        false
    }

    companion object {
        const val TAG = "SaimeSync"
    }
}
