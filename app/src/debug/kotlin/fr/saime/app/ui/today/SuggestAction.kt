package fr.saime.app.ui.today

import android.os.Bundle
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoMap
import dagger.multibindings.StringKey
import fr.saime.app.debug.DebugAction
import fr.saime.app.debug.optional
import fr.saime.app.debug.required
import fr.saime.domain.model.SportStepType
import fr.saime.domain.model.Suggestion
import fr.saime.domain.repo.SuggestionRepository
import fr.saime.domain.time.Clock
import java.time.LocalDate
import javax.inject.Inject

/** `SUGGEST --es type CARDIO --ei minutes 32 --es activity course` : une séance, comme si la montre l'avait vue. */
class SuggestAction @Inject constructor(
    private val clock: Clock,
    private val suggestions: SuggestionRepository,
) : DebugAction {
    override suspend fun run(extras: Bundle): String {
        val name = extras.required("type")
        val type = requireNotNull(SESSIONS.find { it.name == name }) { "type inconnu « $name », au choix : $SESSIONS" }
        val minutes = requireNotNull(extras.required("minutes").toIntOrNull()?.takeIf { it > 0 }) {
            "durée illisible, attendu un nombre de minutes"
        }
        val date = extras.optional("date")?.let(LocalDate::parse) ?: clock.today()
        val now = clock.now()
        suggestions.addIfNew(
            Suggestion(
                id = "debug-$now",
                date = date,
                startedAt = now,
                durationMinutes = minutes,
                type = type,
                activity = extras.optional("activity"),
            ),
        )
        return "Séance proposée pour le $date : $type, $minutes min"
    }

    private companion object {
        val SESSIONS = SportStepType.entries - SportStepType.REST
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class TodayDebugModule {
    @Binds
    @IntoMap
    @StringKey("SUGGEST")
    abstract fun suggest(impl: SuggestAction): DebugAction
}
