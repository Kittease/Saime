package fr.saime.app.debug

import java.time.LocalTime

/** Ce que l'utilisateur a fait d'une journée. */
data class DayScript(
    val steps: Int,
    val screenMinutes: Int,
    val chapters: Int,
    /** Séance due faite ; sans objet un jour de repos, atteint d'office. */
    val sport: Boolean,
    /** Nuit finie ce matin-là. */
    val sleepMinutes: Int,
    /** Coucher du soir : il est rangé avec la nuit du lendemain, et reste donc à venir pour aujourd'hui. */
    val bedtime: LocalTime,
    val glasses: Int,
    val paused: Boolean = false,
)

/**
 * Un état connu de l'application. Seuls les gestes et les mesures sont décrits : série, gels, XP, badges et coffres
 * sont calculés par `RefreshDay`, comme en vrai.
 */
data class Scenario(
    /** Journées passées, de la plus ancienne à hier. */
    val past: List<DayScript> = emptyList(),
    /** `null` : aucune mesure, les vraies sources ont la main. */
    val today: DayScript? = null,
    /** Heure à laquelle régler l'horloge ; `null` pour ne pas y toucher. */
    val time: LocalTime? = null,
)

/** Pensés pour les réglages par défaut : 7 objectifs, seuil de 5, cycle cardio, renfo, repos. */
object Scenarios {
    /** 5/7 : ni coucher, ni hydratation. */
    private val VALIDATED = DayScript(
        steps = 10_200,
        screenMinutes = 8,
        chapters = 1,
        sport = true,
        sleepMinutes = 460,
        bedtime = LocalTime.of(23, 40),
        glasses = 5,
    )
    private val PERFECT = VALIDATED.copy(bedtime = LocalTime.of(22, 40), glasses = 8)

    /** 0/7, ou 1/7 un jour de repos. */
    private val FAILED = DayScript(
        steps = 3_900,
        screenMinutes = 32,
        chapters = 0,
        sport = false,
        sleepMinutes = 380,
        bedtime = LocalTime.of(0, 30),
        glasses = 3,
    )

    /** 4/7 en cours de journée : il manque le sport et trois verres, et le coucher est à venir. */
    private val FOUR_MET = DayScript(
        steps = 10_300,
        screenMinutes = 6,
        chapters = 1,
        sport = false,
        sleepMinutes = 470,
        bedtime = LocalTime.of(22, 50),
        glasses = 5,
    )

    /** 2/7 : la nuit et le temps d'écran. */
    private val MORNING = FOUR_MET.copy(steps = 1_200, screenMinutes = 2, chapters = 0, glasses = 1)

    /** Une lettre par journée. Une journée ratée est gelée, réparée ou perdue selon ce qui l'entoure. */
    private val SCRIPTS = mapOf(
        'V' to VALIDATED,
        'P' to PERFECT,
        // 6/7, de quoi réparer une série.
        'R' to VALIDATED.copy(glasses = 8),
        'X' to FAILED,
        'Z' to FAILED.copy(paused = true),
        // D'autres façons d'avoir 5/7 : sans sport ni eau, sans pas ni coucher, sans lecture ni eau.
        'S' to VALIDATED.copy(sport = false, bedtime = LocalTime.of(22, 40)),
        'W' to VALIDATED.copy(steps = 6_400, glasses = 8),
        'L' to VALIDATED.copy(chapters = 0, bedtime = LocalTime.of(22, 40)),
    )

    /** Accueil terminé aujourd'hui, rien d'autre. */
    val FRESH = Scenario()

    val all: Map<String, Scenario> = mapOf(
        "fresh" to FRESH,
        "streak6" to Scenario(past("VVVVVV"), today = FOUR_MET),
        // Deux journées sans sport, pour qu'aujourd'hui ne soit pas un jour de repos.
        "streak29" to Scenario(past("SS" + "V".repeat(27)), today = FOUR_MET),
        // La réparation du 5e jour empêche d'en faire une autre avant 30 jours.
        "broken" to Scenario(past("VXVXRVVVVXVVVVVX"), today = MORNING),
        "repairable" to Scenario(past("VXVVVVX"), today = FOUR_MET),
        "perfect_yesterday" to Scenario(past("VVVP"), today = MORNING),
        "month" to Scenario(past("VSPWVXLPVWXVXRVPZZSVPXLXXVWPLV"), today = FOUR_MET),
        "evening_danger" to Scenario(
            past = past("V".repeat(10)),
            // 3/7 avec les pas. Le chemin le plus court : deux verres et un chapitre.
            today = FOUR_MET.copy(screenMinutes = 11, chapters = 0, glasses = 6),
            time = LocalTime.of(21, 0),
        ),
    )

    private fun past(letters: String): List<DayScript> =
        letters.mapIndexed { index, letter -> SCRIPTS.getValue(letter).varied(index) }

    /** Des valeurs différentes chaque jour, pour les courbes, sans qu'aucun objectif ne change de côté. */
    private fun DayScript.varied(index: Int) = copy(
        steps = steps + index * 737 % 2_900,
        screenMinutes = screenMinutes + index * 3 % 7,
        chapters = if (chapters > 0 && index % 4 == 3) chapters + 1 else chapters,
        sleepMinutes = sleepMinutes + index * 17 % 50,
        bedtime = bedtime.plusMinutes(index * 7L % 30),
        glasses = glasses + index % 2,
    )
}
