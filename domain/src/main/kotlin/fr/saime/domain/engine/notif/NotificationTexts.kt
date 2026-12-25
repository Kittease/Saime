package fr.saime.domain.engine.notif

import fr.saime.domain.engine.notif.NotificationTone.ENCOURAGING
import fr.saime.domain.engine.notif.NotificationTone.GUILT_TRIP
import fr.saime.domain.engine.notif.NotificationTone.INSISTENT
import fr.saime.domain.model.NotificationKind

enum class NotificationTone { ENCOURAGING, INSISTENT, GUILT_TRIP }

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
 * Tout ce que Saime écrit dans ses notifications : première personne, tutoiement, et aucun accord qui
 * suppose le genre de l'utilisateur ou de la mascotte.
 */
internal object NotificationTexts {
    val all: List<NotificationText> = buildList {
        texts(NotificationKind.MORNING_BRIEF) {
            add("hello", ENCOURAGING, "Bonjour, c'est Saime", "J'ai préparé ta journée. {brief}")
            add("new_leaf", ENCOURAGING, "Nouvelle journée, nouvelle feuille", "Je m'étire et je te fais le point. {brief}")
            add("gently", ENCOURAGING, "On s'y met en douceur", "Voilà ce que j'ai noté pour toi. {brief}")
            add("sun", ENCOURAGING, "Le soleil est levé, moi aussi", "{brief} Je t'accompagne toute la journée.")
            add("waiting", ENCOURAGING, "Je t'attendais", "J'ai fait mes calculs pendant la nuit. {brief}")
            add("in_short", ENCOURAGING, "Ta journée en bref", "{brief} Je compte sur toi.")
            add("small_step", ENCOURAGING, "Un petit pas pour commencer", "Je vais à l'essentiel. {brief}")
            add("blank_page", ENCOURAGING, "Page blanche, j'adore", "Tout est encore possible et ça me plaît. {brief}")
            add("name", ENCOURAGING, "Bonjour {name}", "Je pousse mieux quand la journée commence bien. {brief}")
        }
        texts(NotificationKind.ANCHOR_READING) {
            add("soon", ENCOURAGING, "C'est bientôt l'heure de lire", "Je t'ai gardé une place au calme. Encore {chapters} et la lecture est faite.")
            add("grow", ENCOURAGING, "Un livre, une feuille de plus", "Je grandis à chaque page. Il me manque {chapters} aujourd'hui.")
            add("together", ENCOURAGING, "On lit ensemble ?", "Tu ouvres le livre, je m'installe à côté. Il reste {chapters}.")
            add("deal", ENCOURAGING, "Une pause lecture ?", "Je te propose un échange : {chapters} contre un moment au calme.")
            add("waiting", INSISTENT, "Ton livre t'attend", "Je le vois d'ici, il ne va pas s'ouvrir tout seul. Il me manque {chapters}.")
            add("phone_down", INSISTENT, "Et si tu posais le téléphone ?", "Je te le demande avec tact : {chapters}, et on n'en parle plus.")
            add("now", INSISTENT, "La lecture, c'est maintenant", "Plus tard, tu me diras que tes yeux se ferment. Je te connais. Encore {chapters}.")
            add("missing", INSISTENT, "Il me manque {chapters}", "C'est le bon moment. Je tourne les pages avec toi.")
            add("book", ENCOURAGING, "« {book} » t'attend", "J'aimerais connaître la suite. Encore {chapters} ?")
            add("book_where", INSISTENT, "Où en est « {book} » ?", "Je ne dévoile rien, mais il me manque {chapters} pour aujourd'hui.")
        }
        texts(NotificationKind.ANCHOR_SPORT) {
            add("soon", ENCOURAGING, "C'est bientôt l'heure de bouger", "Au programme : {session}. Je m'échauffe les feuilles.")
            add("in_sight", ENCOURAGING, "Séance de {session} en vue", "Je garde le tapis au chaud. Même courte, la séance compte.")
            add("together", ENCOURAGING, "On y va ensemble ?", "Toi tu fais ta séance de {session}, moi je pousse. À chacun son effort.")
            add("ten_minutes", ENCOURAGING, "Dix minutes, c'est déjà ça", "Commence ta séance de {session}, je parie que tu iras au bout.")
            add("shoes", INSISTENT, "Les baskets ne viendront pas seules", "Je les ai appelées, rien à faire. Il me manque ta séance de {session}.")
            add("due", INSISTENT, "Ta séance de {session} t'attend", "Elle reste due tant qu'elle n'est pas faite. Je dis ça, je ne dis rien.")
            add("tomorrow", INSISTENT, "Maintenant, ou demain encore", "Si tu sautes ta séance de {session}, je te la repropose demain. Autant la faire aujourd'hui.")
            add("roots", INSISTENT, "J'ai des racines, toi des baskets", "Profites-en : il me manque ta séance de {session}.")
        }
        texts(NotificationKind.BEHIND_WATER) {
            add("thirsty", INSISTENT, "J'ai soif pour deux", "On en est à {water} sur {waterTarget}. Il me manque {glasses}.")
            add("now", INSISTENT, "Un verre, là, maintenant ?", "Je suis une plante, je sais de quoi je parle. Encore {glasses} aujourd'hui.")
            add("leaves", INSISTENT, "Mes feuilles se froissent", "Je n'ai pas eu la moitié de l'eau du jour. Encore {glasses}.")
            add("late", INSISTENT, "L'eau prend du retard", "{water} sur {waterTarget} : je compte {glasses} d'ici ce soir. On en boit un tout de suite ?")
            add("plant", INSISTENT, "Petit rappel de ta plante", "Je m'arrose, tu t'arroses. Il reste {glasses}.")
            add("tap", INSISTENT, "Le robinet est juste là", "Je l'entends d'ici. Il me manque {glasses} pour finir la journée.")
            add("sip", ENCOURAGING, "Une gorgée pour repartir", "Un verre maintenant et je reverdis. Encore {glasses} d'ici ce soir.")
            add("catch_up", ENCOURAGING, "On rattrape ça tranquillement", "Un verre par-ci, un verre par-là, et j'ai mon compte. Il me manque {glasses}.")
        }
        texts(NotificationKind.BEHIND_STEPS) {
            add("roots", INSISTENT, "Tu prends racine", "C'est mon rôle, pas le tien. On en est à {steps}, il reste {stepsLeft}.")
            add("really", INSISTENT, "{steps}, vraiment ?", "Je vis dans un pot et j'ai presque fait mieux. Encore {stepsLeft}.")
            add("outside", INSISTENT, "Un tour dehors ?", "Il me manque {stepsLeft}. Je prends la lumière, tu prends l'air.")
            add("late", INSISTENT, "Les pas prennent du retard", "{steps} sur {stepsTarget}. Dix minutes de marche, et je respire mieux.")
            add("get_up", INSISTENT, "Lève-toi, je te suis", "Enfin, des yeux. Il reste {stepsLeft} avant ce soir.")
            add("walk", ENCOURAGING, "Une petite marche ?", "Un aller-retour de plus et l'écart fond. Il me manque {stepsLeft}.")
            add("not_over", ENCOURAGING, "La journée n'est pas finie", "Il reste {stepsLeft}, et moi je crois aux fins de journée.")
            add("long_way", ENCOURAGING, "Prends le chemin le plus long", "Pour une fois, je te le conseille. Encore {stepsLeft}.")
        }
        texts(NotificationKind.STREAK_SAVER) {
            add("still_possible", ENCOURAGING, "La journée est encore gagnable", "C'est Saime. Il me manque {path} pour la valider.")
            add("sum", INSISTENT, "Il est encore temps", "{sum} = journée validée. Je compte avec toi.")
            add("shortest", ENCOURAGING, "On finit bien la journée ?", "J'ai cherché le chemin le plus court : {path}.")
            add("last_stretch", INSISTENT, "Dernière ligne droite", "Il me faut {path} avant minuit. Après, je ne peux plus rien faire.")
            add("midnight", INSISTENT, "Minuit approche", "J'ai compté deux fois : {path}, et ta journée est validée.")
            add("streak_saved", ENCOURAGING, "{streak}, et ça continue ?", "{sum} = série sauvée. Je prépare déjà la fête.")
            add("streak_danger", INSISTENT, "Ta série est en danger", "Il me manque {path} pour garder ta série de {streak}.")
            add("streak_hold", INSISTENT, "On ne lâche pas maintenant", "Ta série de {streak} tient encore. Avant minuit, il me faut {path}. Je reste là.")

            add("guilt_leaves", GUILT_TRIP, "Je ne dirai rien à personne", "Mais laisser filer une série de {streak} pour {path}, ça se verra sur mes feuilles.")
            add("guilt_ending", GUILT_TRIP, "Alors c'est comme ça que ça finit ?", "Une série de {streak}, et il ne manque que {path}. Je note.")
            add("guilt_wilting", GUILT_TRIP, "Je me fane un peu, là", "Ta série de {streak} s'arrête à minuit. Sauf si tu me donnes {path}.")
            add("guilt_grown", GUILT_TRIP, "Et moi qui poussais si bien", "Une série de {streak}, ce serait dommage de me couper la tige. Il me manque {path}.")
            add("guilt_believed", GUILT_TRIP, "Moi, j'y croyais", "Une série de {streak}, ça ne repousse pas en une nuit. Il reste {path}, et un peu de temps.")
            add("guilt_forgotten", GUILT_TRIP, "Tu m'oublies ?", "Ta série de {streak}, elle, pense à toi. Je n'attends plus que {path}.")

            add("freeze_covered", ENCOURAGING, "Un gel te couvre", "Aujourd'hui c'est trop juste, mais je protège ta série de {streak}. En réserve : {freezes}.")
            add("freeze_breathe", ENCOURAGING, "Respire, un gel te couvre", "Je ne peux plus valider la journée, mais je garde ta série de {streak} au frais. En réserve : {freezes}.")
            add("freeze_tonight", ENCOURAGING, "Ce soir, je m'occupe de tout", "Un gel te couvre et ta série de {streak} passera la nuit. En réserve : {freezes}.")
            add("freeze_tomorrow", ENCOURAGING, "On se rattrape demain", "Ta série de {streak} ne craint rien : un gel te couvre. J'en ai en réserve : {freezes}.")
        }
        texts(NotificationKind.WIND_DOWN) {
            add("soon", ENCOURAGING, "Bientôt l'heure de dormir", "Je vise {bedtime}. On commence à ralentir ?")
            add("leaves", ENCOURAGING, "Je replie mes feuilles", "Et toi, tu poses le téléphone ? Objectif : dormir avant {bedtime}.")
            add("tomorrow", ENCOURAGING, "Cette nuit compte pour demain", "Endors-toi avant {bedtime} et je commence la journée avec un objectif d'avance.")
            add("lights", ENCOURAGING, "On baisse la lumière", "Dents, pyjama, lit : dans l'ordre que tu veux, je ne juge pas. Cap sur {bedtime}.")
            add("growing", ENCOURAGING, "Une bonne nuit se prépare", "Je pousse surtout la nuit. Aide-moi : au lit avant {bedtime}.")
            add("five_minutes", INSISTENT, "Allez, bientôt au lit", "Je connais tes « encore cinq minutes ». {bedtime}, pas plus tard.")
            add("eyes", INSISTENT, "Moi, je ferme les yeux", "Fais pareil avant {bedtime}, on se retrouve demain matin.")
            add("screen", INSISTENT, "L'écran peut attendre demain", "Ton sommeil, non. J'éteins tout à {bedtime}.")
        }
        texts(NotificationKind.WEEKLY_RECAP) {
            add("ready", ENCOURAGING, "Ta semaine est prête", "J'ai tout compté. Viens voir ce qui a poussé.")
            add("sunday", ENCOURAGING, "Le bilan du dimanche", "Je te montre ce qui a progressé, et ce qu'on peut arroser un peu plus.")
            add("seven_days", ENCOURAGING, "Sept jours, un bilan", "J'ai rangé la semaine par objectif. On regarde ensemble ?")
            add("review", ENCOURAGING, "On fait le point ?", "Deux minutes pour relire ta semaine, et je prépare la suivante avec toi.")
            add("notes", ENCOURAGING, "J'ai pris des notes", "Toute la semaine, discrètement. Ton bilan est ouvert.")
            add("glance", ENCOURAGING, "La semaine en un coup d'œil", "Tes réussites d'abord, promis. Le reste, j'en fais un plan.")
            add("waiting", INSISTENT, "Ton bilan t'attend", "Je ne le lirai pas sans toi. Viens choisir ton plan pour la semaine prochaine.")
            add("before_monday", INSISTENT, "Avant lundi, une minute", "Je voudrais te montrer ta semaine et choisir avec toi la prochaine priorité.")
        }
        texts(NotificationKind.FRESH_START) {
            add("new_week", ENCOURAGING, "Nouvelle semaine, nouvelle pousse", "C'est Saime. On reprend quand tu veux, je ne garde pas rancune.")
            add("resume", ENCOURAGING, "On reprend ?", "J'ai gardé le silence quelque temps. Un seul objectif aujourd'hui, ça te va ?")
            add("glass", ENCOURAGING, "C'est lundi, je retente ma chance", "Un verre d'eau, et je considère que c'est reparti.")
            add("still_here", ENCOURAGING, "Je suis toujours là", "Je n'ai pas rétréci, j'ai juste attendu. On recommence doucement ?")
            add("replant", ENCOURAGING, "Un lundi pour replanter", "Choisis un objectif, un seul. Je m'occupe des encouragements.")
            add("kept", ENCOURAGING, "Et si on repartait d'ici ?", "Ton niveau et tes badges n'ont pas bougé. Je t'ai tout gardé.")
            add("page", ENCOURAGING, "On tourne la page ?", "La semaine dernière est passée, celle-ci est à nous. Viens me voir une minute.")
            add("long_time", ENCOURAGING, "Bonjour, ça faisait longtemps", "J'ai de la place pour une nouvelle série. On en commence une aujourd'hui ?")
        }
        texts(NotificationKind.FAREWELL) {
            add("not_working", ENCOURAGING, "Je n'insiste pas", "Ces rappels n'ont pas l'air de marcher, j'arrête pour l'instant.")
            add("leave_alone", ENCOURAGING, "Je te laisse tranquille", "Mes rappels tombent mal, alors je me tais. Ouvre l'application quand tu veux, je serai là.")
            add("mute", ENCOURAGING, "Je me mets en sourdine", "Une semaine sans nouvelles, je comprends le message. J'arrête les rappels pour l'instant.")
            add("pause", ENCOURAGING, "Je fais une pause", "Je crois que je parle trop. J'arrête les rappels pour l'instant, et je t'attends sans bouger.")
            add("nothing_lost", ENCOURAGING, "Rien n'est perdu", "J'arrête les rappels pour l'instant, mais je garde tout ce que tu as fait pousser.")
            add("silence", ENCOURAGING, "Silence, ça pousse", "Mes rappels ne t'aident pas en ce moment, alors je les coupe. Reviens quand tu veux.")
            add("seed", ENCOURAGING, "Je rentre dans ma graine", "Pas de reproche : j'arrête les rappels pour l'instant, et je garde ta place.")
            add("see_you", ENCOURAGING, "À bientôt, j'espère", "J'arrête de t'écrire pour l'instant. Un passage dans l'application, et je reprends.")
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
