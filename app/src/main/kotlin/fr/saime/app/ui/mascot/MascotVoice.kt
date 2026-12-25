package fr.saime.app.ui.mascot

import android.util.Log
import androidx.datastore.core.DataStore
import fr.saime.domain.engine.mascot.MascotLine
import fr.saime.domain.engine.mascot.MascotSpeech
import fr.saime.domain.engine.mascot.MascotState
import fr.saime.domain.engine.mascot.ShownLine
import fr.saime.domain.engine.mascot.SpokenLines
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/**
 * La réplique affichée sur l'accueil, et la mémoire de celles déjà dites. Le choix est fait par [MascotSpeech].
 *
 * Un seul appelant à la fois : le modèle de vue de l'accueil.
 */
@Singleton
class MascotVoice @Inject constructor(private val store: DataStore<SpokenLines?>) {
    private val shown = MutableStateFlow<ShownLine?>(null)
    private var spoken: SpokenLines? = null

    /** `null` tant que l'accueil n'a pas été montré depuis le lancement. */
    val line: Flow<MascotLine?> = shown.map { it?.line }

    /** Une nouvelle réplique : l'utilisateur revient sur l'accueil. */
    suspend fun speak(state: MascotState) {
        val speech = MascotSpeech.next(state, spoken ?: load())
        spoken = speech.spoken
        // Affichée avant d'être enregistrée : l'écriture prendrait quelques images.
        shown.value = speech.shown
        try {
            store.updateData { speech.spoken }
        } catch (e: IOException) {
            Log.w(TAG, "Répliques déjà dites non enregistrées", e)
        }
    }

    /** L'accueil est à l'écran et la journée a changé : garde la réplique, sauf si elle n'a plus de sens. */
    suspend fun follow(state: MascotState) {
        val updated = shown.value?.let { MascotSpeech.update(it, state) }
        if (updated == null) speak(state) else shown.value = updated
    }

    private suspend fun load(): SpokenLines = try {
        store.data.first() ?: SpokenLines()
    } catch (e: IOException) {
        Log.w(TAG, "Répliques déjà dites illisibles", e)
        SpokenLines()
    }

    private companion object {
        const val TAG = "SaimeMascot"
    }
}
