package fr.saime.app.ui.goal.steps

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoMap
import dagger.multibindings.StringKey
import fr.saime.app.debug.DumpSection
import fr.saime.domain.model.EntryMeta
import fr.saime.domain.model.GoalId
import fr.saime.domain.repo.EntryRepository
import fr.saime.domain.time.Clock
import java.time.Instant
import javax.inject.Inject
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.put

@Module
@InstallIn(SingletonComponent::class)
abstract class StepsDebugModule {
    @Binds
    @IntoMap
    @StringKey("steps")
    abstract fun dump(impl: StepsDumpSection): DumpSection
}

/** Dans `DUMP` : les mesures de pas d'hier et d'aujourd'hui telles qu'enregistrées, avec l'heure de leur dernière donnée. */
class StepsDumpSection @Inject constructor(
    private val clock: Clock,
    private val entries: EntryRepository,
) : DumpSection {
    override suspend fun read(): JsonElement {
        val today = clock.today()
        val measures = entries.getRange(today.minusDays(1)..today).filter { it.goal == GoalId.STEPS }
        return buildJsonArray {
            measures.forEach { entry ->
                addJsonObject {
                    put("date", entry.date.toString())
                    put("value", entry.value)
                    put("source", entry.source.name)
                    val lastDataAt = entry.meta[EntryMeta.LAST_DATA_AT]?.let(Instant::parse)
                    put("lastDataAt", lastDataAt?.atZone(clock.zone())?.toLocalDateTime()?.toString())
                }
            }
        }
    }
}
