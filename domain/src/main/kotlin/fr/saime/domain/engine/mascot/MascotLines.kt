package fr.saime.domain.engine.mascot

import fr.saime.domain.model.GoalId
import java.time.LocalDate

/** Ce que les répliques peuvent citer. */
internal class LineValues(
    firstName: String,
    streak: Int,
    metCount: Int,
    remaining: Int,
    idea: GoalId?,
) {
    /** Valeur de chaque marqueur ; `null` s'il n'y a rien à citer, ce qui écarte les répliques qui l'emploient. */
    private val byMarker: Map<String, String?> = mapOf(
        // Le prénom se met en apostrophe, virgule comprise : sans prénom, la phrase reste correcte.
        "name" to firstName.trim().let { if (it.isEmpty()) "" else ", $it" },
        "streak" to counted(streak, "jour"),
        "met" to counted(metCount, "objectif"),
        "remaining" to counted(remaining, "objectif"),
        "idea" to idea?.let(::phrase),
    )

    /** Texte final, ou `null` si une valeur manque. */
    fun render(template: String): String? {
        if (MARKER.findAll(template).any { byMarker.getValue(it.groupValues[1]) == null }) return null
        return template
            .replace(SPACE_BEFORE_SIGN, NBSP)
            .replace(MARKER) { byMarker.getValue(it.groupValues[1]).orEmpty() }
    }

    private fun counted(count: Int, noun: String): String? = when {
        count <= 0 -> null
        count == 1 -> "1$NBSP$noun"
        else -> "$count$NBSP${noun}s"
    }

    private fun phrase(goal: GoalId): String? = when (goal) {
        GoalId.WATER -> "un verre d'eau"
        GoalId.READING -> "un chapitre"
        GoalId.SPORT -> "la séance du jour"
        GoalId.STEPS -> "quelques pas"
        GoalId.SLEEP_DURATION, GoalId.BEDTIME -> "une synchro de la montre"
        GoalId.SCREEN_TIME -> null
    }

    private companion object {
        const val NBSP = "\u00A0"
        val MARKER = Regex("\\{(\\w+)\\}")

        /** Un signe double ne doit pas se retrouver seul au début d'une ligne de la bulle. */
        val SPACE_BEFORE_SIGN = Regex(" (?=[!?:;])")
    }
}

/**
 * Le catalogue des répliques. Marqueurs : `{name}` (« , Prénom » ou rien), `{streak}` (« 6 jours »), `{met}` et
 * `{remaining}` (« 2 objectifs »), `{idea}` (« un verre d'eau »).
 *
 * Chaque situation garde au moins deux répliques sans autre marqueur que `{name}` : il y a toujours de quoi dire.
 *
 * Pas d'accord en genre, ni pour l'utilisateur ni pour la mascotte. Éviter 7 répliques par situation : chacune
 * serait attachée à un jour de la semaine.
 */
internal object MascotLines {

    /**
     * Les répliques se suivent jour après jour dans l'ordre du catalogue : le choix ne dépend que de la date et de
     * la situation, et une réplique ne revient qu'une fois toutes les autres passées.
     */
    fun pick(situation: MascotSituation, date: LocalDate, values: LineValues, previousId: String?): MascotLine {
        val lines = catalog.getValue(situation).mapIndexedNotNull { index, template ->
            values.render(template)?.let { MascotLine("${situation.name.lowercase()}_${index + 1}", it) }
        }
        val index = Math.floorMod(date.toEpochDay(), lines.size)
        return lines[index].takeIf { it.id != previousId } ?: lines[(index + 1) % lines.size]
    }

    val catalog: Map<MascotSituation, List<String>> = mapOf(
        MascotSituation.NIGHT to listOf(
            "Chut. Je pousse en dormant.",
            "Zzz… Encore cinq minutes. Ou huit heures.",
            "Je dors{name}. Tu devrais essayer, c'est très bien.",
            "La nuit, les plantes grandissent et les humains récupèrent. Au lit ?",
            "J'ai replié ma feuille. L'écran a le droit de se reposer aussi.",
            "Je rêve d'un grand jardin. Tu y es{name}, et tu arroses.",
            "Mode nuit. Je ne réponds plus, sauf en cas de soleil.",
            "Doucement{name}, je dors. On se retrouve au soleil.",
        ),
        MascotSituation.PAUSED to listOf(
            "Mode pause. Je fais la sieste au soleil, viens donc.",
            "Rien à valider aujourd'hui{name}. Je garde la série au chaud.",
            "On souffle. Même les jardins ont une saison de repos.",
            "La série ne bouge pas, moi non plus. Prends ton temps.",
            "Repose-toi{name}. Je t'attends, bien au chaud dans mon pot.",
            "Aujourd'hui, je pousse sans me presser. Fais pareil.",
            "Pas de compte à rendre pendant la pause. Je regarde passer les nuages.",
            "Tu reprends quand tu veux{name}. Une racine, ça sait attendre.",
        ),
        MascotSituation.MORNING to listOf(
            "Bonjour{name} ! On fait pousser quoi aujourd'hui ?",
            "J'ai pris le soleil, à toi de jouer. On commence par {idea} ?",
            "Nouvelle journée, terre toute fraîche. J'ai déjà les racines qui frétillent.",
            "Salut{name}. Je m'étire une feuille et je te suis.",
            "Encore {remaining} et la journée est dans le pot.",
            "Je ne suis pas du matin, mais pour {idea}, je veux bien faire un effort.",
            "Un petit effort de ta part, et c'est moi qui grandis. Avoue, c'est rentable.",
            "Aujourd'hui, je vise le soleil. Toi, vise encore {remaining}.",
        ),
        MascotSituation.SLOW_START to listOf(
            "C'est calme par ici. On s'y met avec {idea} ?",
            "Je ne juge pas{name}. Je suis une plante, j'attends.",
            "Encore {remaining} pour valider. J'ai vu pire : j'ai connu l'hiver.",
            "Il n'est pas trop tard pour faire pousser quelque chose.",
            "Un petit objectif, et je te montre ma feuille la plus joyeuse.",
            "Je compte les nuages en t'attendant. J'en suis à beaucoup.",
            "On démarre en douceur{name} ? Par exemple avec {idea}.",
            "Psst. Une journée, ça se remplit un objectif à la fois.",
        ),
        MascotSituation.MIDWAY to listOf(
            "On a bien poussé. Encore {remaining} et la journée est validée.",
            "Je commence à sentir le soleil. On continue avec {idea} ?",
            "Déjà {met} au vert. Et le vert, c'est ma couleur.",
            "Le plus dur est fait. Enfin, c'est ce que je me raconte.",
            "Joli rythme{name}. Mes voisines de rebord de fenêtre sont jalouses.",
            "Encore {remaining}. Je ne dis rien, mais je regarde.",
            "Question d'une plante curieuse : {idea}, c'est pour quand ?",
            "Ça bourgeonne, ça bourgeonne. Ne me laisse pas en bouton.",
        ),
        MascotSituation.ALMOST_VALIDATED to listOf(
            "Plus qu'un objectif. Je sens déjà la photosynthèse.",
            "Un dernier effort{name} : encore un objectif et c'est validé.",
            "Si près du but, je propose {idea}.",
            "Un seul petit objectif nous sépare du soleil.",
            "On y est à un objectif près. Ce serait dommage de faire demi-tour.",
            "Je tends une feuille vers la ligne d'arrivée. Tu pousses ?",
            "Il en manque un. Un seul. Je dis ça, je ne dis rien.",
            "Allez{name}, le dernier. J'ai déjà préparé ma pose de victoire.",
        ),
        MascotSituation.VALIDATED to listOf(
            "Journée validée ! Même les tournesols se retournent sur moi.",
            "C'est dans le pot{name} ! Notre série : {streak}.",
            "Validé. Je rayonne, et c'est un peu grâce à toi. Beaucoup, même.",
            "Bravo{name} ! Le reste, c'est du bonus. J'aime bien les bonus.",
            "{streak} de série. À ce rythme, il va me falloir un plus grand pot.",
            "Journée gagnée. Tu peux souffler, moi je prends le soleil.",
            "C'est validé. Je fais semblant de rester calme.",
            "Merci pour l'arrosage{name}. La journée est à nous.",
        ),
        MascotSituation.PERFECT to listOf(
            "Journée parfaite ! Je n'ai pas assez de feuilles pour applaudir.",
            "Tout est au vert{name}. Et le vert, je m'y connais.",
            "Sans faute ! Je vais en parler aux cactus, ils ne me croiront pas.",
            "Tout est coché. J'en ai la feuille en cœur qui bat.",
            "Parfait, de la racine à la feuille. Un coffre devrait pousser cette nuit.",
            "Rien à redire{name}. J'ai cherché, pourtant.",
            "Journée parfaite, et {streak} de série. Je frôle l'insolation.",
            "On encadre cette journée{name} ? Je connais un mur bien exposé.",
        ),
        MascotSituation.STREAK_IN_DANGER to listOf(
            "Notre série de {streak} tient à {remaining}. Moi, je tiens à elle.",
            "Je pique un peu du nez. Encore {remaining} avant minuit ?",
            "{streak} de série, et je me fane un peu. On s'y remet avec {idea} ?",
            "La nuit arrive{name}. Il manque {remaining} pour sauver la série.",
            "Je ne veux pas t'inquiéter, mais regarde ma feuille : elle penche.",
            "On n'a pas tenu {streak} pour s'arrêter là, si ?",
            "Il est encore temps{name}. Plus que {remaining}, et je me redresse d'un coup.",
            "Message d'une plante inquiète : la série ne va pas se sauver toute seule.",
        ),
        MascotSituation.AFTER_BREAK to listOf(
            "La série est tombée. Moi, je suis toujours là. On replante ?",
            "Hier, ça n'a pas pris. Ça arrive dans les plus beaux jardins.",
            "J'ai perdu une feuille, pas mes racines. Un objectif et je me redresse.",
            "On repart de la graine{name}. Ça tombe bien, c'est mon rayon.",
            "Un premier objectif aujourd'hui, et je relève la tête. Promis.",
            "Aucun reproche{name}. Juste une plante qui a un peu soif.",
            "Les séries, ça repousse. Je parle en connaissance de cause.",
            "Aujourd'hui, l'XP compte double. Avoue que ça console.",
        ),
        MascotSituation.CHEST_TO_OPEN to listOf(
            "Un coffre t'attend{name}. Je n'ai pas regardé dedans. Presque pas.",
            "J'ai trouvé un coffre entre mes racines. Tu l'ouvres ?",
            "Il y a un coffre à ouvrir. Je n'ai pas de mains, je compte sur toi.",
            "Une journée parfaite, un coffre. C'est la règle, et j'aime cette règle.",
            "Toc toc{name}. C'est ton coffre. Enfin, c'est moi, mais j'ai le coffre.",
            "Ce coffre me fait de l'ombre. Tu veux bien l'ouvrir ?",
            "J'ai gardé ton coffre toute la nuit. Je n'ai dormi que d'une feuille.",
            "XP ou gel ? Ouvre le coffre, qu'on en ait le cœur net.",
        ),
        MascotSituation.COMEBACK to listOf(
            "Retour gagnant{name} : aujourd'hui, l'XP compte double.",
            "XP doublé toute la journée. C'est le moment d'en profiter, non ?",
            "Hier est au compost. Aujourd'hui, tout compte double.",
            "Te revoilà{name} ! J'ai doublé l'XP pour fêter ça.",
            "On remonte la pente, et chaque objectif vaut double. Joli raccourci.",
            "XP double aujourd'hui. Et si on en profitait avec {idea} ?",
            "Après la pluie, l'XP double. C'est de la botanique.",
            "Ça repousse ! Et avec double dose d'XP, ça repousse vite.",
        ),
        MascotSituation.OUT_OF_REACH to listOf(
            "La journée ne sera pas validée, mais chaque objectif rapporte de l'XP.",
            "On ne validera pas aujourd'hui. On peut quand même finir en beauté.",
            "Ce n'est pas notre jour{name}. Demain, on replante.",
            "Même une petite pousse compte. Ce qui est fait aujourd'hui est fait.",
            "Certains jours, on pousse moins. Les racines, elles, continuent.",
            "Pas de validation aujourd'hui, mais je ne boude pas. Enfin, pas longtemps.",
            "Le seuil est trop loin aujourd'hui. Un objectif pour le plaisir ?",
            "Pas de panique{name}. Un jour sans n'a jamais déraciné personne.",
        ),
    )
}
