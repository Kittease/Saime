package fr.saime.domain.source

import java.time.LocalDate

/** Une source automatique d'entrées. S'enregistre par multibinding Hilt (`@IntoSet`). */
interface AutoSource {
    val id: String

    /** Vrai si l'autorisation est accordée et la source utilisable. */
    suspend fun isAvailable(): Boolean

    /** Écrit dans EntryRepository les entrées des jours demandés. Ne lève pas : renvoie l'échec. */
    suspend fun refresh(days: List<LocalDate>): SourceResult
}

sealed interface SourceResult {
    /** Lecture réussie. [written] vaut 0 quand la source n'a encore aucune donnée pour ces jours. */
    data class Success(val written: Int) : SourceResult

    /** Autorisation absente ou service inutilisable. Rien n'a été écrit. */
    data object Unavailable : SourceResult

    /** La lecture a échoué. [message] sert au diagnostic, pas à l'affichage. */
    data class Failure(val message: String, val cause: Throwable? = null) : SourceResult
}
