package fr.saime.app.data.usage

import fr.saime.domain.engine.screentime.ScreenTimeEngine
import fr.saime.domain.model.Entry
import fr.saime.domain.model.EntryMeta
import fr.saime.domain.model.EntrySource
import fr.saime.domain.model.GoalId
import fr.saime.domain.repo.EntryRepository
import fr.saime.domain.repo.SettingsRepository
import fr.saime.domain.source.AutoSource
import fr.saime.domain.source.SourceResult
import fr.saime.domain.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.CancellationException

/**
 * Temps d'écran : une entrée par application suivie et par jour, 0 minute comprise. Sans l'accès, rien n'est écrit :
 * l'objectif reste inconnu au lieu d'afficher un faux 0.
 *
 * [deviceClock] est l'heure du téléphone, celle du journal d'usage, même si les outils de debug décalent l'application.
 */
class UsageSource(
    private val access: UsageAccess,
    private val log: UsageEventLog,
    private val settings: SettingsRepository,
    private val entries: EntryRepository,
    private val deviceClock: Clock,
) : AutoSource {
    override val id = ID

    override suspend fun isAvailable(): Boolean = access.isGranted()

    override suspend fun refresh(days: List<LocalDate>): SourceResult = try {
        val labels = settings.get().trackedApps.associate { it.packageName to it.label }
        if (labels.isEmpty() || days.isEmpty()) SourceResult.Success(written = 0) else measure(days, labels)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        SourceResult.Failure(e.message ?: e.toString(), e)
    }

    private suspend fun measure(days: List<LocalDate>, labels: Map<String, String>): SourceResult {
        val now = deviceClock.now()
        val zone = deviceClock.zone()
        val from = minOf(days.min().atStartOfDay(zone).toInstant(), now) - MARGIN
        val events = log.read(from, now, labels.keys)
        // Vérifié après la lecture : si l'accès vient d'être retiré, une liste vide passerait pour 0 minute.
        if (!access.isGranted()) return SourceResult.Unavailable
        if (events == null) return SourceResult.Failure("Le téléphone ne donne pas son journal d'usage")

        val measured = ScreenTimeEngine.dailyMinutes(events, labels.keys, days, now, zone).flatMap { (day, minutes) ->
            minutes.map { (packageName, value) ->
                Entry(
                    goal = GoalId.SCREEN_TIME,
                    date = day,
                    at = measuredAt(day, now),
                    value = value,
                    source = EntrySource.USAGE_STATS,
                    key = packageName,
                    meta = mapOf(EntryMeta.LABEL to labels.getValue(packageName)),
                )
            }
        }
        entries.putAll(measured)
        return SourceResult.Success(measured.size)
    }

    /** Maintenant, ou la fin de la journée si elle est passée. */
    private fun measuredAt(day: LocalDate, now: Instant): Instant =
        minOf(now, day.plusDays(1).atStartOfDay(deviceClock.zone()).toInstant().minusMillis(1))

    companion object {
        const val ID = "usage"

        /** Lu avant le premier jour demandé : voir [ScreenTimeEngine.dailyMinutes]. */
        private val MARGIN = Duration.ofDays(1)
    }
}
