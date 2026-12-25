package fr.saime.domain.engine.recap

import fr.saime.domain.model.GoalId

/** Un plan « si… alors… » : un moment qui revient déjà, et le geste à y accrocher. */
data class WeeklyPlan(
    /** Identifiant stable : c'est lui qu'on enregistre quand le plan est choisi. */
    val id: String,
    val goal: GoalId,
    val text: String,
)

/**
 * Trois plans par objectif. L'identifiant vient de la position : reformuler un plan est sans risque, changer l'ordre
 * ferait passer un plan déjà choisi pour un autre.
 *
 * Les cibles et les applications suivies se règlent : les plans n'en citent aucune. Pas d'accord en genre.
 */
object WeeklyPlans {
    fun forGoal(goal: GoalId): List<WeeklyPlan> =
        texts(goal).mapIndexed { index, text -> WeeklyPlan("${goal.name.lowercase()}_${index + 1}", goal, text) }

    val all: List<WeeklyPlan> = GoalId.entries.flatMap(::forGoal)

    /** `null` si le plan n'existe pas ou plus. */
    fun byId(id: String): WeeklyPlan? = all.find { it.id == id }

    private fun texts(goal: GoalId): List<String> = when (goal) {
        GoalId.STEPS -> listOf(
            "Si je finis de déjeuner, alors je marche dix minutes avant de me rasseoir.",
            "Si je passe un appel, alors je marche pendant que je parle.",
            "Si mon trajet est court, alors je le fais à pied.",
        )
        GoalId.SCREEN_TIME -> listOf(
            "Si j'ouvre une application par ennui, alors je pose le téléphone et je respire trois fois.",
            "Si je passe à table, alors je laisse mon téléphone dans une autre pièce.",
            "Si Saime me dit que la limite approche, alors je ferme l'application tout de suite.",
        )
        GoalId.READING -> listOf(
            "Si je me brosse les dents le soir, alors je lis un chapitre juste après.",
            "Si je me mets au lit, alors j'ouvre mon livre avant de toucher au téléphone.",
            "Si je m'assois dans les transports, alors je sors mon livre.",
        )
        GoalId.SPORT -> listOf(
            "Si je rentre chez moi un jour de séance, alors je mets ma tenue avant de m'asseoir.",
            "Si une séance m'attend demain, alors je prépare mes affaires ce soir.",
            "Si je n'ai pas envie de bouger, alors je fais dix minutes et je décide après.",
        )
        GoalId.SLEEP_DURATION -> listOf(
            "Si j'ai envie d'un café après le déjeuner, alors je prends un déca.",
            "Si je me réveille en pleine nuit, alors je laisse mon téléphone où il est.",
            "Si je dois me lever plus tôt demain, alors j'avance mon coucher d'autant.",
        )
        GoalId.BEDTIME -> listOf(
            "Si Saime me rappelle l'heure du coucher, alors je mets mon téléphone à charger loin du lit.",
            "Si je termine un épisode le soir, alors j'éteins l'écran sans lancer le suivant.",
            "Si je finis de ranger la cuisine, alors je me mets en pyjama.",
        )
        GoalId.WATER -> listOf(
            "Si je me lève le matin, alors je bois un verre d'eau avant toute autre chose.",
            "Si je passe à table, alors je remplis mon verre d'eau et je le finis.",
            "Si je fais une pause, alors je commence par boire un verre d'eau.",
        )
    }
}
