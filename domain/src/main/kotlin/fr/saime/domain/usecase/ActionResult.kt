package fr.saime.domain.usecase

/** Ce qu'a donné un geste de l'utilisateur. */
sealed interface ActionResult {
    /** Le geste est enregistré ; [refresh] en tient compte. */
    data class Applied(val refresh: RefreshResult) : ActionResult

    /** Il n'y avait rien à faire (aucun verre à annuler, coffre déjà ouvert…) : aucune donnée n'a changé. */
    data class Unchanged(val refresh: RefreshResult) : ActionResult

    /** Le geste n'est pas permis : rien n'a été enregistré ni recalculé. */
    data class Refused(val reason: Refusal) : ActionResult
}

enum class Refusal {
    /** Journée d'avant-hier ou plus ancienne : en lecture seule (conception §2.3). */
    DAY_LOCKED,

    /** Journée pas encore commencée. */
    DAY_IN_FUTURE,

    /** Le coffre s'ouvre le lendemain de la journée parfaite. */
    CHEST_NOT_AVAILABLE,
}
