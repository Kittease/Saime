package fr.saime.domain.engine.badge

import fr.saime.domain.model.BadgeId

/** Ce qu'un badge affiche et demande (conception §4). Les textes sont prêts à être montrés tels quels. */
data class BadgeDefinition(
    val name: String,
    /** La condition, en une phrase. */
    val description: String,
    /** Quantité à atteindre, comptée en [unit]. */
    val target: Int,
    /** Déjà accordée avec [target] : « jours », « pas ». */
    val unit: String,
)

val BadgeId.definition: BadgeDefinition
    get() = when (this) {
        BadgeId.STREAK_3 -> streak("Première pousse", 3)
        BadgeId.STREAK_7 -> streak("Une semaine", 7)
        BadgeId.STREAK_14 -> streak("Deux semaines", 14)
        BadgeId.STREAK_30 -> streak("Un mois", 30)
        BadgeId.STREAK_50 -> streak("Cinquante", 50)
        BadgeId.STREAK_100 -> streak("Centenaire", 100)
        BadgeId.STREAK_365 -> streak("Un an", 365)
        BadgeId.PERFECT_DAY ->
            BadgeDefinition("Journée parfaite", "Atteins tous tes objectifs dans la même journée.", 1, "journée")
        BadgeId.GOLDEN_WEEK ->
            BadgeDefinition("Semaine en or", "Valide les 7 journées d'une semaine, du lundi au dimanche.", 7, "jours")
        BadgeId.PHOENIX ->
            BadgeDefinition("Phénix", "Répare ta série, ou refais 3 jours de série après une rupture.", 3, "jours")
        BadgeId.WELL_HYDRATED ->
            BadgeDefinition("Bien hydraté", "Atteins ton objectif d'hydratation 7 jours d'affilée.", 7, "jours")
        BadgeId.WALKER ->
            BadgeDefinition("Marcheur", "Fais 70\u00A0000 pas en 7 jours.", 70_000, "pas")
        BadgeId.READER ->
            BadgeDefinition("Lecteur", "Lis 10 chapitres au total.", 10, "chapitres")
        BadgeId.BOOKWORM ->
            BadgeDefinition("Rat de bibliothèque", "Lis 50 chapitres au total.", 50, "chapitres")
        BadgeId.EARLY_BIRD ->
            BadgeDefinition("Couche-tôt", "Couche-toi à l'heure 5 fois.", 5, "couchers")
        BadgeId.MARMOT ->
            BadgeDefinition("Marmotte", "Dors au moins 7\u00A0h\u00A030 pendant 7 nuits.", 7, "nuits")
        BadgeId.DETOX ->
            BadgeDefinition("Détox", "Respecte ton objectif de temps d'écran 7 jours d'affilée.", 7, "jours")
        BadgeId.ATHLETE ->
            BadgeDefinition("Athlète", "Termine 10 cycles de sport.", 10, "cycles")
    }

private fun streak(name: String, days: Int) =
    BadgeDefinition(name, "Atteins une série de $days jours.", days, "jours")
