package fr.saime.app.debug

import android.os.Bundle
import android.util.Log
import javax.inject.Inject
import javax.inject.Provider
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonElement

/**
 * Une action lancée en ADB (docs/architecture.md §8).
 *
 * Pour en ajouter une, sans toucher aux fichiers de ce paquet : un module Hilt du source set `debug` avec
 * `@Binds @IntoMap @StringKey("NOTIFY")`.
 */
fun interface DebugAction {
    /**
     * @return ce qui s'affiche dans le terminal et dans logcat. Une demande incorrecte lève une
     * [IllegalArgumentException] dont le message dit quoi corriger.
     */
    suspend fun run(extras: Bundle): String
}

/** Une clé de plus dans le JSON de `DUMP`, ajoutée comme une action : `@Binds @IntoMap @StringKey("nextAlarm")`. */
fun interface DumpSection {
    suspend fun read(): JsonElement
}

data class DebugOutcome(val success: Boolean, val text: String)

/** Trouve l'action demandée et la lance. Une erreur est rendue à l'appelant, elle ne fait pas planter l'application. */
class DebugActions @Inject constructor(
    private val actions: Map<String, @JvmSuppressWildcards Provider<DebugAction>>,
) {
    suspend fun run(name: String, extras: Bundle): DebugOutcome = try {
        val action = requireNotNull(actions[name]) { "action inconnue, au choix : ${actions.keys.sorted()}" }
        DebugOutcome(success = true, action.get().run(extras)).also { log(it.text) }
    } catch (e: CancellationException) {
        throw e
    } catch (e: IllegalArgumentException) {
        failure(name, e.message ?: e.toString(), e)
    } catch (e: Exception) {
        failure(name, e.toString(), e)
    }

    private fun failure(name: String, reason: String, cause: Exception): DebugOutcome {
        Log.e(TAG, "$name : $reason", cause)
        return DebugOutcome(success = false, "ERREUR $name : $reason")
    }

    /** Logcat coupe une ligne vers 4 000 octets : un texte plus long s'étale sur plusieurs, à recoller. */
    private fun log(text: String) = text.chunked(LINE_LENGTH).forEach { Log.i(TAG, it) }

    companion object {
        const val TAG = "SaimeDebug"
        private const val LINE_LENGTH = 3_000
    }
}

/** Un extra obligatoire, quel que soit son type : `--ef value 8200` et `--es value 8200` se valent. */
internal fun Bundle.required(key: String): String =
    requireNotNull(optional(key)) { "il manque l'extra « $key »" }

@Suppress("DEPRECATION") // La version typée oblige à connaître le type choisi dans le terminal.
internal fun Bundle.optional(key: String): String? = get(key)?.toString()
