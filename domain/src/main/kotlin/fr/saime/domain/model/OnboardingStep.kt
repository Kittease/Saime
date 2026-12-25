package fr.saime.domain.model

/** Les étapes de l'accueil, dans l'ordre (conception §7). */
enum class OnboardingStep {
    WELCOME,
    GOALS,
    RHYTHM,
    COMMITMENT,
    PERMISSIONS,

    /** Réglages de HyperOS pour rester actif en arrière-plan. */
    BACKGROUND,

    /** Synchro de la montre, dans Mi Fitness. */
    WATCH,
    WIDGET,
    SEED_PLANTED,
    ;

    /** `null` à la dernière étape. */
    val next: OnboardingStep? get() = entries.getOrNull(ordinal + 1)

    /** `null` à la première étape. */
    val previous: OnboardingStep? get() = entries.getOrNull(ordinal - 1)

    /** Rang affiché, à partir de 1. */
    val number: Int get() = ordinal + 1
}
