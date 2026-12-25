package fr.saime.domain.repo

import fr.saime.domain.model.Entry
import fr.saime.domain.model.EntrySource
import fr.saime.domain.model.GoalId
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

/** Les mesures. Les listes sont triées par [Entry.at] puis [Entry.id] ; les périodes incluent leurs bornes. */
interface EntryRepository {
    fun observeRange(days: ClosedRange<LocalDate>): Flow<List<Entry>>
    fun observeDay(date: LocalDate): Flow<List<Entry>> = observeRange(date..date)

    suspend fun getRange(days: ClosedRange<LocalDate>): List<Entry>
    suspend fun getDay(date: LocalDate): List<Entry> = getRange(date..date)
    suspend fun get(id: Long): Entry?

    /**
     * Écrit l'entrée et renvoie son identifiant. Elle remplace celle qui porte le même
     * `(goal, date, source, key)` si [Entry.key] est non nulle, et celle qui porte le même [Entry.id] s'il est
     * non nul ; sinon elle s'ajoute.
     */
    suspend fun put(entry: Entry): Long

    /** Comme [put] pour chaque entrée, en une seule transaction et une seule émission des flux. */
    suspend fun putAll(entries: List<Entry>)

    suspend fun delete(id: Long)

    /** Supprime l'entrée portant cette clé, s'il y en a une. */
    suspend fun deleteByKey(goal: GoalId, date: LocalDate, source: EntrySource, key: String)

    /** Supprime l'entrée la plus récente (selon [Entry.at]) et la renvoie ; `null` s'il n'y en a pas. */
    suspend fun deleteLatest(goal: GoalId, date: LocalDate, source: EntrySource = EntrySource.MANUAL): Entry?
}
