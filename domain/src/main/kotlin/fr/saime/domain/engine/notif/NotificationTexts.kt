package fr.saime.domain.engine.notif

import fr.saime.domain.engine.notif.NotificationTone.ENCOURAGING
import fr.saime.domain.engine.notif.NotificationTone.INSISTENT
import fr.saime.domain.engine.notif.NotificationTone.STAKES
import fr.saime.domain.model.NotificationKind

enum class NotificationTone {
    ENCOURAGING,
    INSISTENT,

    /** Rappelle la série en jeu, sans reproche. */
    STAKES,
}

internal val PLACEHOLDER = Regex("""\{(\w+)\}""")

/**
 * Une variante de texte. Les marqueurs `{…}` sont remplis par [NotificationComposer] ; une variante n'est
 * proposée que si toutes leurs valeurs sont connues.
 *
 * [id] est écrit dans le journal : ne pas le réattribuer à un autre texte.
 */
internal data class NotificationText(
    val id: String,
    val kind: NotificationKind,
    val tone: NotificationTone,
    val title: String,
    val body: String,
) {
    val placeholders: Set<String> = PLACEHOLDER.findAll("$title $body").map { it.groupValues[1] }.toSet()
}

/**
 * Tout ce que Saime écrit dans ses notifications, selon `docs/ton.md` : le titre dit de quoi il s'agit, le texte donne
 * le chiffre et ce qu'il reste à faire. Lisible devant quelqu'un, sans reproche. Tutoiement, et aucun accord qui suppose
 * le genre de l'utilisateur ou de la mascotte.
 *
 * Un texte ne cite que ce qui est toujours vrai quand il part : pas d'objectif que l'utilisateur a pu désactiver, pas de
 * série perdue à minuit alors qu'un gel peut la garder.
 */
internal object NotificationTexts {
    val all: List<NotificationText> = buildList {
        texts(NotificationKind.MORNING_BRIEF) {
            add("greeting", ENCOURAGING, "Bonjour", "{brief}")
            add("today", ENCOURAGING, "Aujourd'hui", "{brief}")
            add("your_day", ENCOURAGING, "Ta journée", "{brief} Bonne journée.")
            add("morning_point", ENCOURAGING, "Résumé du matin", "{brief}")
            add("this_morning", ENCOURAGING, "Ce matin", "{brief} Tu as jusqu'à minuit.")
            add("new_day", ENCOURAGING, "Nouvelle journée", "{brief} Le détail est dans l'application.")
            add("programme", ENCOURAGING, "Programme du jour", "{brief}")
            add("start", ENCOURAGING, "Pour commencer la journée", "{brief}")
            add("first_name", ENCOURAGING, "Bonjour {name}", "{brief}")
        }
        texts(NotificationKind.ANCHOR_READING) {
            add("goal", ENCOURAGING, "Lecture du jour", "Encore {chapters} pour atteindre ton objectif.")
            add("moment", ENCOURAGING, "Un moment pour lire", "Il reste {chapters} aujourd'hui.")
            add("soon_time", ENCOURAGING, "Bientôt l'heure de lire", "Il te reste {chapters}. Quand tu veux, avant minuit.")
            add("break", ENCOURAGING, "Pause lecture", "{chapters}, et l'objectif est atteint.")
            add("not_done", INSISTENT, "Lecture pas encore faite", "Il manque {chapters}. Tu peux noter chaque chapitre d'ici.")
            add("chapters_left", INSISTENT, "Il manque {chapters}", "C'est tout ce qu'il reste pour la lecture d'aujourd'hui.")
            add("after_this", INSISTENT, "Lecture", "Encore {chapters}. Tu peux poser le téléphone juste après ce message.")
            add("before_midnight", INSISTENT, "Lecture\u00A0: encore {chapters}", "Mieux vaut maintenant que juste avant minuit.")
            add("book_title", ENCOURAGING, "«\u00A0{book}\u00A0»", "Encore {chapters} aujourd'hui.")
            add("book_next", INSISTENT, "«\u00A0{book}\u00A0», la suite", "Il manque {chapters} pour la lecture du jour.")
        }
        texts(NotificationKind.ANCHOR_SPORT) {
            add("today", ENCOURAGING, "Séance de {session} aujourd'hui", "Elle n'est pas encore faite. Une séance courte compte aussi.")
            add("gear", ENCOURAGING, "Sport du jour\u00A0: {session}", "Prépare tes affaires maintenant, ce sera plus simple tout à l'heure.")
            add("soon_time", ENCOURAGING, "Bientôt l'heure du sport", "Au programme, {session}.")
            add("start_with_ten", ENCOURAGING, "Une séance de {session}", "Commence par dix minutes. Tu verras ensuite si tu continues.")
            add("one_tap", INSISTENT, "Il manque ta séance de {session}", "Elle se note en un appui une fois faite.")
            add("comes_back", INSISTENT, "Séance de {session} à faire", "Si tu la sautes, elle revient demain.")
            add("not_done", INSISTENT, "Sport pas encore fait", "Il reste une séance de {session} aujourd'hui.")
            add("putting_shoes_on", INSISTENT, "Ta séance de {session}", "Le plus long, c'est de mettre les baskets.")
        }
        texts(NotificationKind.BEHIND_WATER) {
            add("count", INSISTENT, "Eau\u00A0: {water} sur {waterTarget}", "Il reste {glasses} à boire d'ici ce soir.")
            add("behind", INSISTENT, "Hydratation en retard", "{water} sur {waterTarget}. Un verre maintenant\u00A0?")
            add("under_half", INSISTENT, "Moins de la moitié de l'eau du jour", "Encore {glasses}. Autant ne pas tout garder pour ce soir.")
            add("glasses_left", INSISTENT, "Encore {glasses} d'eau", "Tu en es à {water} sur {waterTarget}.")
            add("drink", INSISTENT, "Pense à boire de l'eau", "Il manque {glasses} pour atteindre {waterTarget}.")
            add("kitchen", INSISTENT, "L'eau du jour", "{water} sur {waterTarget}. Remplis un verre au prochain passage en cuisine.")
            add("one_glass", ENCOURAGING, "Un verre d'eau", "Tu en es à {water}. Il reste {glasses} pour finir.")
            add("afternoon", ENCOURAGING, "Hydratation\u00A0: encore {glasses}", "Un verre maintenant, les autres dans l'après-midi.")
        }
        texts(NotificationKind.BEHIND_STEPS) {
            add("count", INSISTENT, "{steps} sur {stepsTarget}", "Il reste {stepsLeft} d'ici minuit.")
            add("under_half", INSISTENT, "Moins de la moitié des pas du jour", "Encore {stepsLeft}. Dix minutes de marche en font environ mille.")
            add("behind", INSISTENT, "Les pas sont en retard", "Tu en es à {steps}. Il manque {stepsLeft}.")
            add("bakery", INSISTENT, "Pas du jour\u00A0: un tour dehors", "Il reste {stepsLeft}. Même un aller-retour à la boulangerie compte.")
            add("bus_stop", INSISTENT, "Encore {stepsLeft}", "Descends un arrêt plus tôt en rentrant, ça aide.")
            add("tonight", ENCOURAGING, "Une marche ce soir", "{steps} depuis ce matin, encore {stepsLeft} à faire.")
            add("whole_evening", ENCOURAGING, "Marche\u00A0: {steps}", "Il reste {stepsLeft}, et toute la soirée pour les faire.")
            add("longer_way", ENCOURAGING, "Objectif pas\u00A0: encore {stepsLeft}", "Prends le chemin le plus long pour rentrer.")
        }
        texts(NotificationKind.STREAK_SAVER) {
            add("day_open", ENCOURAGING, "Journée pas encore validée", "Il manque {path}.")
            add("day_sum", INSISTENT, "Il est encore temps de valider", "{sum}, et la journée est validée.")
            add("day_shortest", ENCOURAGING, "Le plus court pour valider la journée", "{path}. C'est faisable {midnight}.")
            add("day_last_hours", INSISTENT, "Dernières heures pour valider", "Il faut encore {path} {midnight}.")
            add("day_before_midnight", INSISTENT, "Journée à valider {midnight}", "Il reste {path}.")
            add("streak_goes_on", ENCOURAGING, "Série de {streak}", "{sum}, et elle continue.")
            add("streak_count", INSISTENT, "Série en danger", "Série de {streak}\u00A0: il manque {path} {midnight}.")
            add("streak_keep", INSISTENT, "Garde ta série de {streak}", "Il faut {path} {midnight}.")

            add("bedtime_enough", ENCOURAGING, "Un coucher à l'heure suffit", "Avant {bedtimeLimit}, et la journée est validée.")
            add("bedtime_last_one", INSISTENT, "Il manque 1 objectif", "Avec un coucher avant {bedtimeLimit}, la journée est validée.")
            add("bedtime_streak", INSISTENT, "Série de {streak}", "Un coucher avant {bedtimeLimit} valide ta journée.")

            add("stakes_streak", STAKES, "{streak} de série en jeu", "Il manque {path} {midnight}.")
            add("stakes_not_validated", STAKES, "Série de {streak}, journée non validée", "Avec {path}, elle avance d'un jour.")
            add("stakes_so_far", STAKES, "Ta série de {streak}", "Il manque {path} aujourd'hui. Tu as tenu jusqu'ici.")
            add("stakes_tonight", STAKES, "Ta série de {streak} se joue ce soir", "Il reste {path} {midnight}.")
            add("stakes_one_more_day", STAKES, "Ta série est à {streak}", "Pour un jour de plus, il faut {path}.")
            add("stakes_extend", STAKES, "Série de {streak} à prolonger", "{path} {midnight}, et c'est bon pour ce soir.")

            add("freeze_protects", ENCOURAGING, "Un gel protège ta série", "La journée ne peut plus être validée, mais ta série reste à {streak}. En stock\u00A0: {freezes}.")
            add("freeze_this_evening", ENCOURAGING, "Série protégée pour ce soir", "Un gel protège ta série de {streak}. Tu as {freezes} en stock.")
            add("freeze_safe", ENCOURAGING, "Ta série de {streak} est à l'abri", "La journée ne peut plus être validée, un gel protège ta série. Tu as {freezes} en stock.")
            add("freeze_nothing_to_do", ENCOURAGING, "Rien à rattraper ce soir", "Un gel protège ta série de {streak}. Elle reprend demain. En stock\u00A0: {freezes}.")
        }
        texts(NotificationKind.WIND_DOWN) {
            add("sleep_soon", ENCOURAGING, "Bientôt l'heure de dormir", "Coucher visé\u00A0: {bedtime}.")
            add("put_away", ENCOURAGING, "Coucher à {bedtime}", "Tu peux commencer à ranger le téléphone.")
            add("slow_down", ENCOURAGING, "L'heure du coucher approche", "Pour dormir avant {bedtime}, c'est le moment de ralentir.")
            add("teeth", ENCOURAGING, "Préparer la nuit", "Brosse-toi les dents maintenant et tu seras à l'heure pour {bedtime}.")
            add("counts_today", ENCOURAGING, "Le coucher compte pour aujourd'hui", "Si tu dors avant {bedtime}, ta journée finit avec un objectif de plus.")
            add("next_episode", INSISTENT, "Coucher visé\u00A0: {bedtime}", "Le prochain épisode peut attendre demain.")
            add("almost_time", INSISTENT, "C'est bientôt {bedtime}", "Pense à poser le téléphone.")
            add("five_more", INSISTENT, "Heure du coucher\u00A0: {bedtime}", "«\u00A0Encore cinq minutes\u00A0», ça en fait souvent trente.")
        }
        texts(NotificationKind.WEEKLY_RECAP) {
            add("week", ENCOURAGING, "Bilan de la semaine", "Tes journées validées et le détail de chaque objectif.")
            add("numbers", ENCOURAGING, "Ta semaine en chiffres", "Le nombre de jours où chaque objectif a été atteint.")
            add("sunday_ready", ENCOURAGING, "Le bilan du dimanche est prêt", "Il se lit en une minute.")
            add("week_ends", ENCOURAGING, "Ton bilan est prêt", "Ce qui a bien marché cette semaine, et ce qui a moins suivi.")
            add("plan", ENCOURAGING, "Bilan et plan de la semaine", "Si un objectif a moins suivi, un plan t'est proposé pour lundi.")
            add("still_counting", ENCOURAGING, "Où en est ta semaine", "Objectif par objectif. Le dimanche n'est pas encore fini.")
            add("monday", INSISTENT, "Ton bilan avant lundi", "Une minute pour voir sur quoi insister la semaine prochaine.")
            add("tonight", INSISTENT, "Bilan à lire ce soir", "La semaine objectif par objectif, et de quoi préparer la suivante.")
        }
        texts(NotificationKind.FRESH_START) {
            add("one_goal", ENCOURAGING, "Nouvelle semaine", "Choisis un objectif pour aujourd'hui, un seul suffit pour reprendre.")
            add("reminders_back", ENCOURAGING, "Reprendre aujourd'hui", "Les rappels étaient en pause. Ils reviennent si tu ouvres l'application.")
            add("monday", ENCOURAGING, "C'est lundi", "Bon jour pour reprendre. Commence par le plus facile.")
            add("data_kept", ENCOURAGING, "Tes données sont toujours là", "Ton niveau et tes badges n'ont pas bougé.")
            add("easiest", ENCOURAGING, "Un objectif pour aujourd'hui", "Le plus simple de la liste. Les autres viendront plus tard.")
            add("new_streak", ENCOURAGING, "Reprendre une série", "Une journée validée suffit pour la démarrer.")
            add("been_a_while", ENCOURAGING, "Ça fait un moment", "Ouvre l'application pour voir où tu en es.")
            add("only_today", ENCOURAGING, "Le point du lundi", "Rien à rattraper des jours passés. Seule la journée d'aujourd'hui compte.")
        }
        texts(NotificationKind.FAREWELL) {
            add("stop", ENCOURAGING, "J'arrête les rappels", "Ils n'ont pas l'air de marcher. Ils reprendront quand tu ouvriras l'application.")
            add("one_week", ENCOURAGING, "Pause des rappels", "Une semaine sans ouvrir l'application, donc j'arrête pour l'instant.")
            add("no_more", ENCOURAGING, "Plus de rappels pour l'instant", "Ouvre l'application quand tu veux les retrouver.")
            add("cut", ENCOURAGING, "Je coupe les rappels", "Tu ne les ouvres plus depuis une semaine. Ils reviennent dès que tu repasses.")
            add("all_saved", ENCOURAGING, "Rappels arrêtés", "Ton niveau et tes badges restent enregistrés.")
            add("last_one", ENCOURAGING, "Dernier rappel pour l'instant", "Inutile d'insister si ça ne t'aide pas. Tu peux revenir quand tu veux.")
            add("stops_today", ENCOURAGING, "Moins de notifications", "Les rappels s'arrêtent aujourd'hui. Tout ce que tu as noté est gardé.")
            add("no_answer", ENCOURAGING, "Fin des rappels pour l'instant", "Sept jours sans réponse, je m'arrête là. Un passage dans l'application les relance.")
        }
    }

    private class Group(private val kind: NotificationKind, private val into: MutableList<NotificationText>) {
        fun add(name: String, tone: NotificationTone, title: String, body: String) {
            into += NotificationText("${kind.name.lowercase()}.$name", kind, tone, title, body)
        }
    }

    private fun MutableList<NotificationText>.texts(kind: NotificationKind, block: Group.() -> Unit) =
        Group(kind, this).block()
}
