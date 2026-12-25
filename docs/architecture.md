# Saime — architecture et contrats de code

Référence technique. Pour construire, installer et dépanner, voir le [README](../README.md). Le produit est décrit dans
[conception.md](conception.md) ; les faits vérifiés sur la plateforme (versions, Health Connect,
HyperOS, commandes ADB) sont dans [plateforme.md](plateforme.md).

## 1. Vue d'ensemble

```
:domain   Kotlin pur (JVM). Modèles, moteurs de calcul, interfaces des dépôts et des sources, cas d'usage.
          Aucune dépendance Android. Tout y est testé unitairement.
:app      Android. Room, DataStore, Health Connect, statistiques d'usage, notifications, service de
          veille, widgets Glance, écrans Compose, injection Hilt.
```

Identifiant d'application `fr.saime.app`, `minSdk 34`, `compileSdk` / `targetSdk` Android 17.
Code et identifiants en anglais ; textes affichés et documentation en français.

Paquets de `:domain` (`fr.saime.domain`) :

| Paquet | Contenu |
|---|---|
| `model` | `GoalId`, `Entry`, `Settings`, `GoalProgress`, `DaySummary`, `PlayerState`… |
| `time` | `Clock`, calcul du jour courant, heure de coucher et jour d'une nuit |
| `repo` | Interfaces des dépôts |
| `source` | `AutoSource`, `DayListener` : contrats des sources automatiques et des abonnés |
| `engine.day` | Évaluation des objectifs et de la journée |
| `engine.screentime` | Temps d'écran à partir des événements d'usage |
| `engine.sleep` | Nuit principale de chaque jour à partir des sessions de sommeil |
| `engine.sport` | Cycle de sport, séances de la montre à proposer |
| `engine.streak` | Séries, gels, réparation |
| `engine.xp` | XP, niveaux, coffres |
| `engine.badge` | Badges |
| `engine.celebration` | Ordre et regroupement des célébrations à montrer |
| `engine.mascot` | Humeur, stade, répliques |
| `engine.notif` | Planificateur de notifications et textes |
| `engine.recap` | Bilan hebdomadaire |
| `engine.history` | Historique d'un objectif jour par jour, pour les courbes |
| `engine.focus` | Minuteur Pomodoro : segments, cycle, rattrapage, bornes des réglages |
| `engine.settings` | Changements des objectifs, du rythme et de la pause : crans, bornes, refus |
| `engine.journey` | Écran Parcours : calendrier, prochain gel, engagement, bilans passés |
| `backup` | Fichier d'export : contenu, lecture stricte, aperçu avant import |
| `engine.checkup` | État des autorisations et des sources, et ce qui ne va pas |
| `usecase` | Actions de l'utilisateur et rafraîchissement de la journée |

Paquets de `:app` (`fr.saime.app`) :

| Paquet | Contenu |
|---|---|
| `data.db`, `data.settings` | Room, DataStore, implémentations des dépôts |
| `data.backup` | Export et import de toutes les données |
| `data.focus` | Minuteur Pomodoro : état en cours, journal, injection |
| `data.health` | Health Connect : pas, sommeil, exercices |
| `data.usage` | Statistiques d'usage |
| `time` | Fourniture de l'horloge (`Clock`, `ClockOverride`) |
| `sync` | Rafraîchissement périodique (WorkManager), points d'entrée |
| `notif` | Canaux, alarmes, envoi, actions |
| `focus` | Minuteur Pomodoro hors de l'écran : alarme de fin, notifications, enregistrement des fins |
| `screentime` | Service de veille en direct |
| `widget` | Widgets Glance |
| `ui.theme`, `ui.components`, `ui.mascot` | Système de design |
| `ui.health` | Explication exigée par Health Connect avant l'accord |
| `ui.nav` | Routes, barre d'onglets, `NavHost` |
| `ui.today`, `ui.goal.<objectif>`, `ui.journey`, `ui.settings`, `ui.onboarding`, `ui.celebration`, `ui.recap` | Écrans |
| `debug` (source set `debug`) | Outils pilotables en ADB |

## 2. Modèle de domaine

Les signatures ci-dessous sont le contrat sur lequel tout le reste s'appuie. Un ticket peut ajouter des types dans son
propre paquet ; il ne change un type partagé que si c'est indispensable, et le signale.

```kotlin
enum class GoalId { STEPS, SCREEN_TIME, READING, SPORT, SLEEP_DURATION, BEDTIME, WATER }

enum class EntrySource { MANUAL, HEALTH_CONNECT, USAGE_STATS, DEBUG }

/** Une mesure. Tout ce que l'app sait d'une journée est une liste d'entrées. */
data class Entry(
    val id: Long = 0,
    val goal: GoalId,
    val date: LocalDate,              // jour pour lequel l'entrée compte ; pour une nuit, le jour du réveil
    val at: Instant,                  // moment de l'événement
    val value: Double,                // unité selon l'objectif, voir tableau
    val source: EntrySource,
    val key: String? = null,          // clé de dédoublonnage ; (goal, date, source, key) est unique si non nulle
    val meta: Map<String, String> = emptyMap(),
)
```

| Objectif | `value` | Lignes par jour | `key` | `meta` |
|---|---|---|---|---|
| `STEPS` | total de pas du jour | 1 (remplacée à chaque synchro) | `"day"` | `lastDataAt` |
| `SCREEN_TIME` | minutes au premier plan | 1 par application | nom du paquet | `label` |
| `READING` | chapitres (1 par tap) | n | — | `book` |
| `SPORT` | durée en minutes (0 si inconnue) | n | id Health Connect si acceptée depuis une suggestion | `type` = `CARDIO` / `STRENGTH` |
| `SLEEP_DURATION` | minutes endormi | 1 par source | `"night"` | `start`, `end` |
| `BEDTIME` | minutes écoulées depuis midi la veille (23 h 10 → 670, 0 h 30 → 750) | 1 par source | `"night"` | — |
| `WATER` | millilitres | n | — | — |

Pour `STEPS`, `SLEEP_DURATION` et `BEDTIME`, une entrée `MANUAL` l'emporte sur une entrée automatique du
même jour.

Une nuit donne deux entrées au jour du réveil, mais son coucher compte pour la **veille** ([conception.md](conception.md) §2.2) :
le coucher de la journée J se lit dans l'entrée `BEDTIME` datée de J+1. Ne pas lire `getDay(date)` pour évaluer ou
montrer un coucher : `Map<LocalDate, List<Entry>>.entriesFor(date)` (`engine.day`) donne les entrées qui comptent pour une
journée.

```kotlin
enum class GoalStatus { PENDING, ON_TRACK, MET, MISSED, UNKNOWN }

data class GoalProgress(
    val goal: GoalId,
    val status: GoalStatus,
    val value: Double,
    val target: Double,
    val ratio: Float,                 // 0..1, borné ; pour SCREEN_TIME et BEDTIME : part de marge consommée
    val halfDone: Boolean,            // donne l'XP partiel
    val detail: Map<String, String> = emptyMap(),   // ex. sport : dueStep ; écran : worstPackage
)

enum class DayOutcome { IN_PROGRESS, PERFECT, VALIDATED, FROZEN, REPAIRED, PAUSED, MISSED }

data class DaySummary(
    val date: LocalDate,
    val goals: List<GoalProgress>,    // objectifs actifs seulement
    val metCount: Int,                // MET + ON_TRACK
    val activeCount: Int,
    val threshold: Int,
    val closed: Boolean,              // journée clôturée
    val paused: Boolean,
    val outcome: DayOutcome,          // rempli par le moteur de série pour les journées clôturées
    val xp: Int,
)
```

Le statut du coucher suit la journée : `PENDING` jusqu'à minuit, `UNKNOWN` une fois la journée clôturée tant que sa nuit n'est
pas reçue, puis `MET` ou `MISSED`. `DaySummary.awaitsBedtime` dit que la nuit manque, `DaySummary.verdictPending` que ce coucher
décidera de la validation : la journée est alors clôturée avec `outcome = IN_PROGRESS`.

Les clés fixes de `key`, `meta` et `detail` sont des constantes : `EntryKeys`, `EntryMeta`, `ProgressDetail`.

`Settings` regroupe tous les réglages ; `Settings()` donne les valeurs par défaut de la conception.

```kotlin
data class Settings(
    val enabledGoals: Set<GoalId>,
    val targets: GoalTargets,         // steps, readingChapters, sleepMinutes, bedtime, waterMl
    val validationThreshold: Int,
    val glassSizeMl: Int,
    val bedtimeToleranceMinutes: Int,
    val sportCycle: SportCycle,       // steps : List<SportStepType> (CARDIO, STRENGTH, REST)
    val trackedApps: List<TrackedApp>,        // packageName, label, limitMinutes
    val wakeTime: LocalTime,
    val notifications: NotificationSettings,  // intensity, quietStart, disabledKinds, liveWatch
    val pause: PausePeriod?,          // from, until? ; `date in pause`
    val firstName: String,
    val currentBook: String,
    val streakCommitmentDays: Int?,
    val onboardingDone: Boolean,
    val onboardingStep: OnboardingStep,       // où reprendre l'accueil
    val startDate: LocalDate?,
    val focus: FocusSettings,         // minuteur : durées, focus par cycle, enchaînements, son, vibration, écran allumé
)
```

L'état qui n'est pas un réglage vit dans `PlayerState`.

```kotlin
data class PlayerState(
    val sportPosition: Int,
    val sportCyclesCompleted: Int,
    val freezeEvents: List<FreezeEvent>,      // date, kind : INITIAL, EARNED, CHEST, CONSUMED, RULE_CHANGE
    val xpBonuses: List<XpBonus>,             // date, amount, reason : SEED_PLANTED, CHEST, RULE_CHANGE
    val badges: List<EarnedBadge>,            // badge : BadgeId, date
    val chests: List<Chest>,                  // earnedOn, openedOn?, reward? : ChestReward.Xp / Freeze
    val pendingCelebrations: List<Celebration>,
    val lastOpenedAt: Instant?,               // dernière interaction : application, widget, notification
    val lastClosure: DayClosure?,             // dernière clôture : date, réglages d'alors, cycle de sport avant / après, étapes déplacées depuis
    val weeklyPlans: List<ChosenPlan>,        // plan choisi dans chaque bilan : recapWeek (lundi du bilan), planId
    val bedtimeShiftedOn: LocalDate?,         // jour où l'historique a été rejugé avec le coucher de chaque soir ; null : à faire
)
```

`EARNED` et `CONSUMED` sont remplacés à chaque rejeu de la série ; `INITIAL`, `CHEST` et `RULE_CHANGE` sont conservés.
L'XP total n'est pas stocké : somme des `DaySummary.xp` et des `xpBonuses`.

`Celebration` est une interface scellée (`GoalMet`, `DayValidated`, `DayPerfect`, `ChestAvailable`, `LevelUp`,
`BadgeEarned`, `StreakMilestone`, `FreezeEarned`, `FreezeUsed`, `StreakRepaired`, `StreakLost`) ; sa `key`
identifie l'événement, qui ne se montre qu'une fois. Les autres types partagés du paquet `model` sont
`Suggestion`, `NotificationLogEntry`, `NotificationKind`, `NotificationIntensity`, `BadgeId`, `MascotMood` et
`PlantStage`.

Les types enregistrés sont sérialisables et se lisent et s'écrivent avec `SaimeJson` : champs inconnus
ignorés, champs manquants à leur valeur par défaut. Tout champ ajouté à `Settings` ou `PlayerState` doit donc
avoir une valeur par défaut.

### Sport

`PlayerState.sportCycleOn(date, today, settings)` (`engine.sport`) donne le cycle et la position d'aujourd'hui ou d'hier, et
`SportDay.of(…)` ce qu'un écran en montre : étape due, chemin du cycle, prochaine étape, séances du jour.

Le cycle se change avec `SportActions.editCycle(CycleEdit)` : ajouter, retirer, déplacer une étape, ou reprendre à l'une
d'elles. Il est dans `Settings` et sa position dans `PlayerState` : ne pas modifier l'un sans l'autre, sinon l'étape due
change. `DayClosure.stepsNow` suit chaque étape du cycle d'hier à travers ces changements : une séance notée après coup pour
hier avance ainsi dans le cycle d'aujourd'hui. `SportCycleEngine.preview(…)` donne les étapes des deux prochaines semaines.

### Horloge

```kotlin
interface Clock {
    fun now(): Instant
    fun zone(): ZoneId
    fun today(): LocalDate = now().atZone(zone()).toLocalDate()
}
```

Aucun code n'appelle `Instant.now()`, `LocalDate.now()` ou `System.currentTimeMillis()` directement :
tout passe par `Clock`, que les outils de debug peuvent décaler. `SystemClock` est la seule exception.

Dans `:app`, l'horloge injectée est `SystemClock`, sauf si un module Hilt fournit un `@ClockOverride Clock`
(paquet `time`) : le source set `debug` s'en sert pour la remplacer sans toucher au code principal.

### Nuit

`bedtimeToMinutes(LocalTime)` et `minutesToBedtime(Int)` convertissent l'heure de coucher.
`nightDateOf(start, end, zone)` donne le jour auquel compte une session de sommeil : celui du réveil si elle
commence entre midi la veille et midi ce jour-là, `null` sinon (sieste). Les morceaux d'une nuit coupée
doivent être fusionnés avant l'appel. La durée compte pour ce jour, le coucher pour la veille.

`NightDay.of(entries, zone)` (`engine.sleep`) donne la nuit d'une journée à afficher : coucher, réveil, durée, origine.
`NightInput(bedtime, wake).check(date, now, zone)` donne la durée d'une nuit saisie, ou la raison de la refuser.
Ces dates sont des jours de réveil : `goal.wakeDateFor(day)` donne celui de la nuit qu'un objectif compte pour une journée, le
lendemain pour le coucher.

## 3. Moteurs

Les moteurs sont des fonctions pures : mêmes entrées, mêmes sorties, pas d'accès disque ni d'horloge
cachée. Ils reçoivent l'heure en paramètre.

| Moteur | Entrées → sorties |
|---|---|
| `DayEvaluator` | réglages + entrées de la journée (`entriesFor`) + étape de sport due + journée clôturée ou non + coucher encore attendu ou non → `DayEvaluation` : `List<GoalProgress>`, `metCount`, seuil, journée validée / parfaite |
| `ScreenTimeEngine` | événements d'usage + applications suivies + jours → minutes par jour et par application ; un jour passé que le journal ne couvre plus est absent, pas à 0. `ForegroundState` : application à l'écran |
| `LiveWatchEngine` | réglages + application à l'écran → application à surveiller ; temps utilisé + dernière alerte → alerte due ; premier déverrouillage du jour. `LiveWatchTexts` : résumé du jour, compte à rebours, alertes |
| `SleepEngine` | sessions de sommeil de la montre → nuit principale de chaque jour : coucher, réveil, temps endormi ; siestes écartées |
| `SportCycleEngine` | cycle + position + séances du jour → étape due, objectif atteint, nouvelle position à la clôture ; aperçu des jours à venir |
| `SuggestionEngine` | séances de la montre + jours encore modifiables → suggestions ; moins de 10 min écartées |
| `StreakEngine` | journées clôturées (ordre chronologique) + journée en cours → résultat de chaque journée, série en cours, record, gels en stock, gels gagnés / consommés, réparation, séries par objectif. `pendingDay` : veille dont le coucher décidera, la série est suspendue avant elle |
| `XpEngine` | journée + contexte (retour gagnant) → XP du jour ; XP total → niveau, stade, XP restant |
| `ChestEngine` | journée clôturée → coffre gagné ; date + stock de gels plein ou non → contenu du coffre |
| `BadgeEngine` | journées clôturées + journée en cours + toutes les lectures + état du joueur → badges obtenus, nouveaux badges, progression vers les autres |
| `MascotEngine` | journée + heure + état de la série + niveau, réglages, coffres → humeur, stade, situation, valeurs à citer (`LineValues`) |
| `MascotSpeech` | état de la mascotte + répliques déjà dites (`SpokenLines`) → `next` : réplique suivante ; `update` : réplique à l'écran après une mise à jour. Catalogue : `MascotLines` |
| `NotificationPlanner` | `PlannerInput` (état du jour, série, heure, journal des notifications, réglages) → `plan` : notification à envoyer maintenant (ou aucune), prochaine échéance ; `compose` : texte et boutons d'un type donné ; `isRelevant` : faux si une notification affichée est à retirer ; `typicalDay` : créneaux d'une journée type |
| `WeeklyRecapEngine` | date + journées de sa semaine et de la précédente → comparaison par objectif, objectif le plus faible et ses trois plans, meilleur progrès, tendance et phrase de synthèse. `phase` : semaine à venir, en cours ou finie. `DayCount` : `elapsed` est la base affichée (« 1 sur 7 »), `counted` celle des comparaisons. `awaitsBedtime` : le coucher du dimanche manque encore |
| `WeeklyPlanEngine` | bilan + plans choisis + date → `choice` : plans à proposer, plan retenu, choix encore ouvert ou non ; plans choisis + journée → `reminder` : plan à rappeler le lundi |
| `CelebrationEngine` | célébrations en attente → étapes à montrer, dans l'ordre : objectifs atteints regroupés, ceux d'aujourd'hui à part de ceux d'hier, badge annoncé avec son événement, dernier événement d'un type après une absence |
| `GoalHistoryEngine` | objectif + journées + premier jour suivi + date → 30 derniers jours (réussi, raté, en cours ou en attente, en pause, sans donnée), cible et échelle de la courbe, heures rondes de l'axe du coucher |
| `FocusEngine` | minuteur + réglages + instant → `settle` : fins de segment passées, minuteur à jour, focus à noter ; `apply` : effet d'un geste ; `status` : ce qu'un écran montre |
| `JourneyEngine` | historique des journées + série → mois du calendrier (statut de chaque jour, dont `AWAITING_NIGHT` : hier attend son coucher), journées avant le prochain gel, avancement de l'engagement, bilans des semaines terminées |

## 4. Dépôts et persistance

Interfaces dans `:domain` (`repo`), implémentations Room / DataStore dans `:app`.

| Dépôt | Rôle |
|---|---|
| `EntryRepository` | Ajouter, remplacer (par clé), supprimer, lire par jour ou par période ; flux observable |
| `SettingsRepository` | `Flow<Settings>`, mise à jour atomique |
| `DayRepository` | Journées calculées (`DaySummary`) : écrire, lire par période, flux du jour |
| `PlayerRepository` | `PlayerState` : gels, bonus, badges, coffres, position du cycle, célébrations en attente |
| `SuggestionRepository` | Suggestions de séance venues de la montre : en attente, acceptée, écartée |
| `NotificationLogRepository` | Journal des notifications envoyées, ouvertes, suivies d'action |
| `FocusRepository` | Minuteur Pomodoro en cours, journal des focus |

Les signatures et leurs garanties (tri, bornes incluses, atomicité) sont dans la KDoc de chaque interface.
Deux règles à connaître : `EntryRepository.put` remplace l'entrée de même `(goal, date, source, key)` ; la file
de célébrations ne se modifie que par `enqueueCelebrations` et `markCelebrationSeen`, et une clé déjà vue
n'y revient jamais (la table `celebrations` garde donc les célébrations vues).

Les `testFixtures` de `:domain` fournissent `FixedClock` et une version en mémoire de chaque dépôt
(`InMemoryEntryRepository`…), utilisables aussi par les tests de `:app`.

Tables Room : `entries`, `day_goal_results`, `day_summaries`, `player_events` (gels, bonus d'XP, coffres, badges, avec
un type et une date), `suggestions`, `notification_log`, `celebrations`, `focus_sessions`. Les réglages, et dans
`PlayerState` la position du cycle, le nombre de cycles terminés, la dernière ouverture, la dernière clôture, les
plans choisis dans les bilans et `bedtimeShiftedOn`, sont dans DataStore, en JSON. Les répliques déjà dites par la
mascotte ont leur fichier (`mascot.json`), hors de l'export : les perdre ne fait que recommencer le tour. Le minuteur
en cours aussi (`focus.json`) : hors de l'export, et un import ne l'arrête pas.

Une valeur JSON illisible (énumération inconnue…) est ignorée seule, sans perdre le reste ; un fichier de
réglages corrompu est remplacé par les valeurs par défaut. Les instants sont stockés en nanosecondes et les
jours en `epochDay`.

Les données du téléphone ne s'effacent plus. Toute modification de table impose d'augmenter `version` dans `SaimeDatabase`
**et** de fournir la migration, sinon la base refuse de s'ouvrir, sans rien effacer. Les schémas exportés sont dans
`app/schemas` ; celui d'une version livrée ne change plus.

| Schéma | Livré avec | Changement |
|---|---|---|
| 1 | 0.1.0, 0.2.0 | |
| 2 | 0.3.0 | table `focus_sessions` (`AutoMigration`) |

`MigrationTest` ouvre une base remplie, créée à partir du schéma 1 exporté, et compare chaque ligne. Un build au schéma plus
ancien ne s'ouvre pas sur une base plus récente : sur l'émulateur partagé, effacer la base avant d'y revenir.

### Export et import

`Backups` (`data.backup`) exporte et importe tout ce que l'application enregistre, dans un fichier JSON (`Backup`, paquet
`backup` de `:domain`) : réglages, entrées, journées, état du joueur, célébrations déjà vues, suggestions, journal des
notifications.

- Une donnée enregistrée ailleurs que dans ces dépôts doit être ajoutée à `AppData`, sinon l'export la perd. Un champ
  ajouté à `Settings`, `PlayerState` ou `Entry` suit tout seul.
- Augmenter `BackupFormat.VERSION` dès qu'une application plus ancienne lirait mal le fichier : nouvelle valeur
  d'énumération, champ renommé, nouveau champ dont la perte compte. Les versions précédentes doivent rester lisibles :
  `BackupFormat.upgraded` complète un ancien fichier avec ce qui lui manque, avant la lecture stricte. Version 1 : 0.1.0 et
  0.2.0. Version 2 : minuteur (`focusSessions`, vide pour un fichier en version 1), `bedtimeShiftedOn` et raisons `RULE_CHANGE`.
- `ReleasedExports` (`testFixtures`) garde un vrai export de chaque version publiée, dont les tests vérifient l'import. En ajouter
  un à chaque release qui change le format.
- La lecture est stricte, contrairement à celle du stockage : une valeur inconnue ou une partie manquante fait refuser le
  fichier entier.
- L'import est tout ou rien, et passe par `RefreshDay.withoutRefresh` : un rafraîchissement déjà commencé réécrirait sinon
  les anciennes données.

## 5. Rafraîchissement de la journée

`RefreshDay` (cas d'usage) est le cœur de l'application. Il est appelé à l'ouverture de l'application,
après chaque action, par chaque widget, par le travail périodique, par chaque alarme et par le service
de veille.

1. Demander à chaque `AutoSource` de mettre à jour hier et aujourd'hui, ainsi que les journées restées ouvertes
   après une absence (entrées remplacées par clé). Une source a 10 secondes pour répondre.
2. Clôturer les journées passées non clôturées (avancer le cycle de sport, figer les résultats), et rejouer la
   clôture d'hier.
3. Évaluer aujourd'hui (`DayEvaluator`), rejouer la série (`StreakEngine`), l'XP, les badges.
4. Enregistrer les journées recalculées ; mettre en file les célébrations nouvelles.
5. Prévenir les abonnés : widgets, notification permanente, planificateur de notifications.

`refreshDay()` renvoie un `RefreshResult` : journée, série, XP et niveau, badges, mascotte, état du joueur,
célébrations ajoutées, résultat de chaque source. À savoir :

- `yesterday` est la veille, `null` le premier jour. `lastBedtime` en tire le coucher à montrer comme celui d'hier ; celui de
  `today` est toujours à venir.
- Une seule instance dans l'application (`@Singleton`) : c'est elle qui met les appels simultanés à la suite. Une
  source ou un abonné n'appelle donc jamais `RefreshDay` : il s'attendrait lui-même.
- Hier se rejoue avec les réglages de sa clôture, gardés dans `PlayerState.lastClosure`. Sans cette trace (journées
  écrites directement en base), les mesures d'hier ne sont pas relues.
- La clôture d'hier attend son coucher : `DaySettlement` la relit à chaque rafraîchissement, et la tranche au plus tard à la
  clôture du lendemain. Une journée plus ancienne trouvée dans cet état ne voit que son coucher réglé.
- Données d'avant cette règle (`bedtimeShiftedOn` nul, anciens exports compris) : `RefreshDay` rejuge une fois toutes les journées
  avec le coucher de la nuit suivante. `BedtimeShift` compense ce que ce rejeu ferait perdre en XP et en gels ; badges
  et coffres sont gardés.
- L'historique commence à `Settings.startDate`, ou à la première journée enregistrée si elle est nulle.
- Une célébration en attente qu'une donnée tardive dément (gel rendu, série finalement sauvée) est retirée de la
  file, pour les journées clôturées seulement.

```kotlin
interface AutoSource {
    val id: String
    /** Vrai si l'autorisation est accordée et la source utilisable. */
    suspend fun isAvailable(): Boolean
    /** Écrit dans EntryRepository les entrées des jours demandés. Ne lève pas : renvoie l'échec. */
    suspend fun refresh(days: List<LocalDate>): SourceResult
}

sealed interface SourceResult {
    data class Success(val written: Int) : SourceResult      // 0 : aucune donnée pour ces jours
    data object Unavailable : SourceResult
    data class Failure(val message: String, val cause: Throwable? = null) : SourceResult
}
```

Les sources et les abonnés s'enregistrent par **multibinding Hilt** (`@IntoSet`) : ajouter une source ou
un abonné ne modifie aucun fichier existant.

```kotlin
/** Appelé après chaque rafraîchissement. */
fun interface DayListener { suspend fun onDayRefreshed(today: DaySummary, player: PlayerState) }
```

### Temps d'écran

Paquet `data.usage`, injectable :

- `UsageAccess` : `isGranted()`, et `settingsIntent()` pour ouvrir l'écran où l'accorder. À relire au retour.
- `InstalledApps` : `launchable()` (nom et paquet, triés) et `icon(paquet)`, à part car chaque icône est longue à charger.
- `ForegroundAppProbe.foregroundPackage()` : l'application à l'écran, `null` si l'écran est éteint ou verrouillé, ou si
  l'accès manque. Fait pour un appel par seconde.

`AppScreenTime.of(apps, entries)` (`engine.screentime`) donne le temps du jour de chaque application suivie, la plus proche de
sa limite d'abord ; `LostScreenTime.of(day)` dit ce que devient la journée une fois la limite dépassée. `TrackedAppActions`
(`track`, `untrack`) change la liste et recalcule la journée ; `AppLimit` porte les limites permises. Les minutes s'affichent
arrondies vers le bas, alors qu'une limite de 15 min est dépassée dès 15 min et 1 s.

### Health Connect

Une source lit par `HealthConnect` (`data.health`) : `canRead(permission)` pour `isAvailable`, `read { client -> … }` pour
`refresh`, et `watchOrigins` comme filtre d'origine de toute requête (sans lui, les mesures du téléphone s'ajoutent).
Un écran lit `access()` et demande les autorisations avec le contrat `RequestHealthPermissions` ;
`healthConnectSettings()` ouvre Santé Connect quand la demande ne s'affiche plus.

`StepsSource` n'écrit rien pour un jour sans mesure : `STEPS` reste `UNKNOWN`. `lastDataAt` est la fin de la dernière
tranche de pas, ou son heure de réception si elle a été reçue avant de finir. Sans autorisation, la dernière mesure
reçue est gardée.

`SleepSource` écrit la durée et le coucher au jour du réveil ; `:domain` compte le coucher pour la veille.
`SleepEngine` réunit les sessions séparées d'une heure au plus, retire les phases d'éveil et les intervalles du temps
endormi, puis garde la nuit où l'on a le plus dormi. Sont des siestes : un sommeil commencé après midi et fini avant
minuit, ou commencé entre 6 h et midi et de moins de 3 h. `replaceMeasures` enregistre les mesures d'une source Health
Connect et retire celles qui en ont été effacées.

`ExerciseSource` n'écrit aucune entrée : elle propose les séances d'hier et d'aujourd'hui par `SuggestionRepository.addIfNew`,
qui ne recrée jamais une séance déjà connue, acceptée ou écartée comprise. `exerciseKind` classe chaque type de Health
Connect en cardio ou renfo et lui donne son nom (`strings_exercise.xml`). « Autre » est proposé en renfo, sans nom : Mi
Fitness y range surtout des exercices de salle. La respiration guidée n'est pas du sport.

### État des autorisations et des sources

Page `settings/sources` : `PhoneCheck.read()` lit le téléphone et rend des `CheckFacts`, `Checkup.of(facts, now)` en tire l'état
de chaque élément et la raison d'un mauvais état. Ce que l'application ne peut pas lire est `UNVERIFIABLE`, jamais `OK`. Une montre
silencieuse depuis plus de 2 h est `LATE`, sans compter parmi les points à corriger. `PhoneScreens` ouvre les écrans de réglage
de HyperOS, avec la fiche système de l'application en secours ; `MiFitnessGuideSheet` est le guide Mi Fitness.

`Checkup.unfedGoals(items, settings)` donne les objectifs actifs qu'un accès manquant laisse vides. Hors de cette page et de
l'accueil, le signal vient du dernier rafraîchissement : `RefreshResult.goalsWithoutAccess` (paquet `sync`) donne les objectifs
qui attendent une mesure que leur source n'a plus le droit de lire. Les cartes d'Aujourd'hui, les pages de détail et le widget
Aujourd'hui y affichent « Accès à rétablir ».

### État du jour

`TodayStateHolder.state` (`:app`, paquet `sync`) porte le dernier `RefreshResult`, quel que soit celui qui a demandé
le rafraîchissement : source unique des écrans, des widgets et des notifications. Il est déjà à jour quand un
`DayListener` est appelé. Il vaut `null` dans un processus neuf : un widget ou une alarme appelle d'abord
`refreshDay()`.

L'application se rafraîchit à l'ouverture, à chaque retour au premier plan et par un travail WorkManager toutes les
15 minutes. Déroulement dans logcat, tag `SaimeSync`.

`TodayStateHolder.upToDate` dit si cet état tient compte de l'ouverture en cours de l'application. Avant, il peut dater de
la nuit : à attendre avant d'annoncer quelque chose qu'une synchro tardive démentirait.

### Célébrations

`CelebrationHost` (`ui.celebration`), au-dessus de tous les écrans, vide seul la file quand l'application est visible : un
écran n'a rien à afficher ni à marquer. Une célébration est vue dès qu'elle s'affiche. Un coffre ouvert ailleurs n'est
plus annoncé ; remis à plus tard, il reste à ouvrir depuis sa carte.

### Actions de l'utilisateur

Écrans, widgets et boutons de notification passent par les mêmes classes, injectables : `WaterActions`,
`ReadingActions`, `SportActions`, `NightActions`, `TrackedAppActions`, `RewardActions` (coffres, célébrations),
`RecapActions` (plan de la semaine), `NotificationSettingsActions`, `GoalSettingsActions` et `OnboardingActions`. Chaque
action note l'interaction (`lastOpenedAt`), enregistre, appelle `RefreshDay`, et va au bout même si son appelant est
annulé. Trois gestes enregistrent seulement : `GoalSettingsActions.edit`, dont `apply` prend la suite, et `goTo` et `commit`
d'`OnboardingActions`.

| `ActionResult` | Sens |
|---|---|
| `Applied(refresh)` | Enregistré ; `refresh` en tient compte |
| `Unchanged(refresh)` | Rien à faire : aucun verre à annuler, coffre déjà ouvert, suggestion déjà traitée… |
| `Refused(reason)` | Interdit : journée d'avant-hier ou plus ancienne, journée future, coffre pas encore disponible |

- `SportActions.completeDueSession()` est le bouton « Séance faite », pour aujourd'hui ou hier : un double appui ne crée
  pas deux séances.
- `SportActions.acceptSuggestion(id, type)` remplace la séance du même type déjà notée à la main ce jour-là, au lieu d'en
  ajouter une ; `type` corrige celui que la montre propose.
- `UserGesture.noteInteraction()` note une interaction sans autre effet, par exemple une notification ouverte.
- Un nouveau geste passe par `UserGesture.perform`, ou `performOn` s'il modifie la saisie d'une journée.

### Réglages des objectifs

- Un écran change les objectifs, le rythme ou la pause avec `GoalsEditor.edit(GoalsEdit)` (`ui.settings.goals`) : le
  réglage s'enregistre à l'appui, la journée se recalcule une seule fois 0,4 s après le dernier. Une valeur refusée ne
  change rien.
- `NumberSetting` et `TimeSetting` (`engine.settings`) portent les bornes ; `above`, `below` et `accepts` disent quel
  bouton éteindre. `StepperRow`, `EditRow`, `SwitchRow`, `GoalSettingCard` et `TimeSheet` les affichent.
- `Settings.activeGoals` donne les objectifs qui comptent, et `Settings.pauseOn(date)` la pause en cours. Une pause
  terminée reste enregistrée, avec une date de fin passée.
- Si aucun rafraîchissement n'a eu lieu depuis minuit, la veille se clôture avant le changement, avec ses réglages.
- `SavedTextField` (`ui.components`) est un champ d'une ligne qui s'enregistre seul en perdant le focus.

### Minuteur Pomodoro

Aucun compteur ne tourne : `FocusTimer` (`Idle`, `Waiting`, `Running`, `Paused`) porte l'heure de fin, et tout le reste s'en
déduit à l'instant donné. Règles : conception §10.

- **Dans `:app`, tout passe par `FocusCenter`** (`focus`), jamais par `FocusActions` : sinon l'alarme et les notifications
  ne suivent pas.
  - `status` : ce qu'un écran montre, réémis chaque seconde tant qu'on l'observe. Il enregistre lui-même les fins de segment.
  - `perform(FocusAction.START)` et `edit { … }` pour les réglages. `FocusNumber` porte leurs bornes (`above`, `below`, `set`).
  - `sync()` : enregistre les fins passées, repose l'alarme, met les notifications à jour et annonce la dernière fin.
    L'alarme, le démarrage du téléphone, la mise à jour et le changement d'heure l'appellent (`FocusWakeUpReceiver`), et tout
    rafraîchissement de la journée aussi, en filet (`DayListener`).
- `FocusChange.ended` donne chaque fin à un seul appelant ; `endToAnnounce` en tire celle qui mérite de sonner.
- `observeDay(date)` et `completedCount` donnent « 3 focus aujourd'hui ».
- Aucun service : la notification en cours a le chronomètre du système, et l'alarme exacte réveille l'application à la fin.
- Écrans : `ui.focus` (page, vue de focus, bouton `FocusEntry` d'Aujourd'hui) et `ui.settings.focus`. `FocusEntry` observe le
  minuteur à part : Aujourd'hui ne se redessine pas chaque seconde. Les effets sur la fenêtre (barres masquées, écran allumé)
  sont dans `FocusWindow.kt`, posés et retirés avec l'état et avec le premier plan.
- Le journal s'écrit avant le minuteur, et un focus y est identifié par son départ : un processus tué entre les deux ne
  perd ni ne double rien.

### Widgets

Un widget hérite de `SaimeWidget` (paquet `widget`) : il reçoit le dernier `RefreshResult` et les réglages, et n'a que
son contenu à écrire. Il se déclare avec `@Binds @IntoSet`, plus son récepteur dans le manifeste et sa description dans
`res/xml`, avec `previewImage` pour le sélecteur.

- `WidgetRefresher` redessine tous les widgets posés après chaque rafraîchissement. Changer un réglage qu'ils affichent
  demande donc d'appeler `refreshDay()`.
- À minuit, une alarme sans réveil (`MidnightAlarm`) rafraîchit la journée ; exacte si l'application en a
  l'autorisation, sinon à 10 minutes près.
- Un bouton lance un `ActionCallback`, qui prend ses dépendances par `EntryPointAccessors`. Du tap à l'affichage :
  0,3 s, ou 0,9 s si le processus était mort.
- Couleurs : `WidgetColors`, qui suit le thème du téléphone sans redessin. `WidgetCard`, `WidgetButton` et `WidgetGauge`
  sont les composants communs. Pas de Nunito ici : un widget n'a que les polices du système.
- Un widget à plusieurs hauteurs prend `SizeMode.Exact` et choisit sa mise en page selon `LocalSize` (`TodayLayout`),
  jamais `Responsive` ([plateforme.md](plateforme.md) §7).
- Ce que Glance ne dessine pas est une image blanche, teintée par le lanceur (`WidgetShapes`) : les arcs du cercle, et le
  niveau d'une tuile ou d'une barre, une ligne de pixels étirée (`ContentScale.FillBounds`) qui remplit une part de la largeur
  sans la connaître. `WidgetColors.blend` donne un fond teinté dans les deux thèmes.
- Le widget Aujourd'hui (`widget.today`) : `DayPanel` (série, cercle, jours passés), `GoalTile` (boutons), `Measure`. Ses
  règles sont dans `:domain` : `DayNotice` et `DaySummary.circle` (`engine.day`), `StreakResult.recentDays` et `DayMark`
  (`engine.streak`). Sa référence visuelle est `prototypes/widget-aujourdhui/index.html`, entrée « Le cercle » : garder les
  deux d'accord.
- Une description pour lecteur d'écran se pose sur un texte ou une image, jamais sur un conteneur
  ([plateforme.md](plateforme.md) §7).
- L'aperçu du sélecteur est dessiné à part (`widget_<nom>_preview.xml`) : à refaire si le widget change.
- `SaimeWidgets.requestPin("water")` propose d'ajouter un widget, `anyPlaced()` dit s'il y en a un.

## 6. Travail en parallèle : qui touche quoi

Règles suivies pour que plusieurs tickets avancent en même temps sans conflit :

- **Un ticket = ses paquets.** Le ticket dit lesquels. On n'édite pas les fichiers d'un autre paquet.
- **Injection** : chaque fonctionnalité a son propre module Hilt dans son paquet. Pas de fichier
  d'injection central.
- **Navigation** : toutes les routes sont dans `ui.nav.Route`, et chaque écran dans le paquet de sa fonctionnalité
  (`ui/journey/JourneyScreen.kt`…). Il reçoit un `AppNavigator` : `open(Route.Goal(WATER))`, `back()`.
- **Onglets** : chaque onglet garde sa pile et son état ; le retour à la racine d'un onglet quitte
  l'application. La barre reste affichée partout, sauf pendant l'accueil, sur la page du minuteur et au-dessus du clavier.
  `PageScaffold` donne la barre de titre avec retour.
- **Transitions entre pages** : la règle est la fonction pure `pageTransition` (`ui.nav.PageTransition`), les mouvements
  sont dans `PageMotion`. Un écran n'a rien à déclarer.
  - Ouvrir une page : elle arrive par la droite au-dessus de l'ancienne, qui recule d'un quart de la largeur et s'estompe.
    La fermer : le chemin inverse, en 350 ms aussi, que ce soit par la flèche, la touche ou le geste. Pendant le geste, le
    mouvement est linéaire pour que la page reste sous le doigt.
  - Changer d'onglet, suivre un lien depuis un autre onglet, finir l'accueil : un fondu de 120 ms, jamais de glissement,
    même pour retrouver une sous-page restée ouverte.
  - Animations réduites : plus rien ne glisse, et la page reste en place jusqu'à la fin du geste.
  - `NavHost` a des transitions à part pour le geste (`predictivePop…`). Ne pas les laisser par défaut : la page
    rétrécirait au centre. Une nouvelle racine de pile s'ajoute à `RootRoutes`.
- **Accueil** : seul `Settings.onboardingDone` décide. Le passer à vrai mène à Aujourd'hui, le repasser à
  faux ramène à l'accueil ; l'écran d'accueil ne navigue pas lui-même. `OnboardingActions` porte ses gestes :
  `goTo(step)` (étape enregistrée, où l'accueil reprend), `commit(jours)`, `finish()` (20 XP une seule fois, premier jour
  suivi). Une étape de plus est une valeur d'`OnboardingStep` et sa page dans `ui.onboarding`.
- **Liens internes** : `AppLinks.intent(context, AppLinks.goal(GoalId.WATER))` pour ouvrir un écran depuis
  une notification ou un widget (`saime://today`, `saime://goal/WATER`, `saime://recap/2026-12-21`, `saime://focus`). Le
  retour ramène à Aujourd'hui. Un lien invalide, ou reçu pendant l'accueil, n'ouvre rien de plus.
- **Détail des objectifs** : chaque objectif fournit son `GoalDetailScreen` par multibinding
  (`@IntoMap @GoalKey(GoalId.WATER)`), sans toucher à l'écran Aujourd'hui ; exemple dans la KDoc. Un objectif sans écran
  fait échouer `GoalDetailRegistryTest`.
- **Gabarit de détail** (`ui.goal.common`) : `GoalDetailScaffold(goalId, onBack, load = { state -> … }, input = { state, loaded -> … }, extra = { state -> … })`
  fournit barre de titre, choix Aujourd'hui / Hier, anneau, statistiques et courbe. Un objectif n'écrit que sa saisie et
  passe `state.date` aux actions. `load` lit ce que montre la saisie et rend `null` en attendant : la page s'affiche d'un
  seul coup quand il est prêt. Rien de ce qui change la hauteur de la saisie ne se lit donc ailleurs, ni après. `state.sourceLost` dit que l'accès à la mesure manque ; la puce d'état l'affiche seule,
  `NoticeCard` l'explique. `Resources.goalValue(goal, value)` écrit une valeur avec son unité (« 1,25 L »).
- **Textes** : un fichier de ressources par fonctionnalité (`res/values/strings_water.xml`,
  `strings_journey.xml`…). `strings.xml` ne contient que le nom de l'application.
- **Dépendances Gradle** : toutes déclarées dans `gradle/libs.versions.toml`. En ajouter une nouvelle est
  permis si nécessaire : une ligne, signalée dans le compte rendu.
- **Schéma de base** : voir section 4.

## 7. Notifications et arrière-plan

- Canaux : `reminders` (rappels), `streak` (série en danger, importance haute), `recap`, `screen_live`
  (alertes de temps d'écran, haute), `watch` (notification permanente, basse et silencieuse), `focus` (minuteur, haute).
  Android fige le son et la vibration d'un canal : `focus_sound` et `focus_vibration` se créent le jour où l'un des deux est
  coupé dans les réglages du minuteur. Les deux coupés, la notification part muette dans `focus`.
- Les créneaux horaires sont posés en alarmes exactes ; chaque alarme lance `RefreshDay` puis
  `NotificationPlanner`, qui décide s'il y a quelque chose à envoyer, puis pose l'alarme suivante.
- Un travail périodique WorkManager (15 min) sert de filet : synchro et passage du planificateur.
- Les alarmes sont reposées au démarrage du téléphone, à la mise à jour de l'application et au changement d'heure ou de
  fuseau.
- Le service de veille (`screentime`) tourne en premier plan ; il ne sonde l'application au premier
  plan que lorsque l'écran est allumé. Il déclenche aussi le brief du matin au premier déverrouillage.
- Les boutons de notification et de widget passent par les mêmes cas d'usage que l'application.

Paquet `notif` :

- `NotificationCenter` est un `DayListener`, seul point d'entrée : après chaque rafraîchissement, il met à jour ou retire
  les notifications affichées, envoie celle qui est due et pose l'alarme suivante. Alarme, démarrage du téléphone et
  boutons ne font donc que rafraîchir la journée.
- Une seule notification affichée par type ; sa mise à jour est silencieuse. Celles d'une journée terminée sont retirées,
  sauf le bilan (`NotificationFollowUp`, dans `:domain`).
- Journal : `actedAt` se remplit avec un bouton, ou avec le geste attendu fait n'importe où dans les 2 heures.
- `NotificationAccess` dit ce qui est autorisé, canaux coupés un par un compris (`blockedChannels()`) ;
  `rememberNotificationPermission()` demande l'autorisation de notifier depuis un écran. Les alarmes exactes sont accordées
  d'office (`USE_EXACT_ALARM`) : rien à demander.
- Réglages : passer par `NotificationSettingsActions` (`usecase`), qui rafraîchit la journée pour que l'alarme suive.
  `QuietHours.check` dit si un début de silence est accepté : de 18 h à 3 h, et jamais l'heure de lever. L'adieu est le
  seul type qui ne se coupe pas (`CONFIGURABLE_KINDS`).
- `NotificationCenter.typicalDay(état)` donne l'aperçu de la journée type, avec les réglages du moment.
- `SaimeChannel` liste les canaux, créés au lancement sauf les deux `onDemand` du minuteur.
- Le service de veille fournit l'heure du premier déverrouillage avec un `@Binds` vers `FirstUnlockSource`, puis
  rafraîchit la journée. Sans lui, le brief part 45 min après l'heure de lever.

Paquet `screentime` :

- `WatchStarter` est un `DayListener` : tout rafraîchissement lance `WatchService` s'il ne tourne pas. Une alarme de garde,
  chaque minute et sans réveiller le téléphone, relance un service tué.
- `LiveWatcher` sonde l'application à l'écran toutes les 2 s, écran allumé seulement, et tient la notification permanente :
  résumé du jour, ou compte à rebours dans une application suivie.
- Les relances comptent les minutes passées dans l'application au-delà de la limite. Quitter l'application retire l'alerte.
- Le service s'arrête seul quand `liveWatch` passe à faux. Après l'avoir remis à vrai, rafraîchir la journée pour le
  relancer ; `LiveWatchCard`, la carte de réglage, fait les deux.
- La veille n'est fiable qu'avec « Pas de restriction » pour la batterie ([hyperos.md](hyperos.md)). Sans lui, HyperOS gèle
  souvent Saime à l'ouverture d'une autre application, et la page Autorisations et sources met le service « À corriger ».
- `WatchStats` compte ce que fait la veille, et le processeur consommé écran éteint (`DUMP`, clé `watch.process`).

## 8. Outils de debug (builds debug uniquement)

Pilotables en ADB, pour valider sur le téléphone sans attendre des jours ni dépendre de la montre :

```sh
adb shell am broadcast -n fr.saime.app/.debug.DebugReceiver -a fr.saime.app.debug.<ACTION> [extras]
```

`am broadcast` attend la fin de l'action et affiche son résultat : `result=-1, data="…"` si elle a réussi, `result=1` et
la raison sinon. L'application n'a pas besoin d'être ouverte. Le récepteur exige la permission `DUMP`, que seul le shell
d'ADB possède : aucune application ne peut s'en servir. Tout est aussi dans logcat, tag `SaimeDebug`.

| Action | Effet |
|---|---|
| `RESET` | Efface tout et revient à l'heure réelle, accueil terminé ; à l'accueil avec `--ez onboarding true` |
| `SEED --es scenario streak6` | Remplace toutes les données par un état connu (tableau ci-dessous) |
| `SET_TIME --es at 2026-12-25T21:00` | Décale l'horloge de l'application, qui continue d'avancer (`--es at now` pour revenir). À faire suivre de `REFRESH` |
| `REFRESH` | Lance `RefreshDay`, qui prévient ses abonnés, planificateur de notifications compris |
| `FAKE --es goal STEPS --ef value 8200` | Force un objectif automatique (source `DEBUG`), puis rafraîchit |
| `SUGGEST --es type CARDIO --ei minutes 32 --es activity course` | Propose une séance, comme si la montre l'avait vue ; `--es date …` pour hier |
| `GLASS_SIZE --ei ml 500` | Change la taille du verre, comme dans les réglages |
| `NOTIFY --es kind STREAK_SAVER` | Envoie tout de suite une notification de ce type, sans regarder l'heure ni le budget ; elle compte au journal comme les autres |
| `HEALTH_STEPS --es at 2026-12-25T09:00 --ei minutes 30 --ei count 1200` | Écrit des pas de test dans Health Connect, à faire suivre de `REFRESH` ; `--ez clear true` les efface tous |
| `HEALTH_SLEEP --es start 2026-12-24T23:10 --es end 2026-12-25T07:00` | Écrit une session de sommeil de test dans Health Connect, à faire suivre de `REFRESH` ; `--es awake 2026-12-25T03:00 --ei awakeMinutes 20` y ajoute un éveil, `--ez clear true` les efface toutes |
| `HEALTH_EXERCISE --ei type 56 --es at 2026-12-25T18:00 --ei minutes 32` | Écrit une séance de test dans Health Connect, à faire suivre de `REFRESH` ; `type` : 56 course, 79 marche, 70 renforcement, 83 yoga, 0 autre ; `--ez clear true` les efface toutes |
| `DUMP` | Écrit l'état du jour (objectifs d'aujourd'hui et d'hier, série, veille en attente de sa nuit `streak.pendingDay`, XP, mascotte, coffres, célébrations, statistiques par objectif) en JSON |
| `PIN_WIDGET --es which water` | Demande au lanceur d'ajouter un widget, application ouverte ; à confirmer sur le téléphone ([plateforme.md](plateforme.md) §7) |
| `USAGE` | Relit le temps d'écran : accès, application au premier plan, minutes d'aujourd'hui et d'hier par application suivie, durée des lectures |
| `RECAP` | Ouvre le bilan de la semaine en cours, à l'heure de l'application ; elle doit être à l'écran |
| `APP_LIMIT --ei minutes 2` | Change la limite d'Instagram, ou d'une autre application suivie avec `--es package …` ; remettre 15 ensuite |
| `FOCUS --es do start` | Agit sur le minuteur Pomodoro : `start`, `pause`, `resume`, `skip`, `stop`, ou `sync` pour enregistrer les fins de segment passées. `--ei seconds 20` fait ensuite durer 20 s le segment en cours |
| `EXPORT --es path avant.json` | Écrit toutes les données dans ce fichier. Un simple nom va dans `/sdcard/Android/data/fr.saime.app/files/`, lisible par `adb shell cat` et `adb pull` |
| `IMPORT --es path avant.json` | Remplace toutes les données par celles du fichier, sans aperçu ni confirmation, puis rafraîchit |
| `CELEBRATE --es kind day_validated` | Montre cette célébration, sans toucher à la file (un `kind` inconnu affiche la liste). Options : `--ei streak`, `--ei level`, `--ei count`, `--es badge READER`, `--es goal WATER`. `chest_available` ajoute un vrai coffre, avec `--es reward xp` ou `freeze` |

Pour lire le JSON : `… -a fr.saime.app.debug.DUMP | sed -n 's/.*data="\(.*\)"$/\1/p' | jq .streak`. Dans logcat, un JSON
de plus de 3 000 caractères s'étale sur plusieurs lignes, à recoller.

`FAKE` accepte `STEPS`, `SLEEP_DURATION` (minutes), `BEDTIME` (`--es value 23:10`) et `SCREEN_TIME` (minutes, avec
`--es package …` ; par défaut la première application suivie). `--es date 2026-12-24` vise un autre jour, à partir
d'hier. `BEDTIME` vise hier par défaut : c'est le coucher de la dernière nuit, rangé au jour du réveil. Une valeur
forcée l'emporte sur les vraies sources **et sur une saisie manuelle** : `--ez clear true` à la place de `value`
l'enlève. Lecture, eau et sport ne se forcent pas, ils additionnent toutes les sources.

`HEALTH_STEPS` passe par la vraie lecture, contrairement à `FAKE`. Une application n'écrit dans Health Connect qu'en son
nom : le build de debug accepte donc l'origine `fr.saime.app` en plus de Mi Fitness. Il faut `WRITE_STEPS`, accordée
**par l'interface** de Santé Connect (sa fiche Saime) et non par `pm grant`, sinon les agrégats ignorent ces pas. Finir
par `--ez clear true`. La clé `healthConnect` de `DUMP` donne l'accès, les autorisations manquantes et la réponse de la
source. `HEALTH_SLEEP` suit le même principe avec `WRITE_SLEEP`, que `pm grant` suffit à accorder : le sommeil n'est pas lu
par agrégat. De même pour `HEALTH_EXERCISE` avec `WRITE_EXERCISE`. La clé `suggestions` de `DUMP` liste les séances en attente
d'une réponse.
La clé `steps` de `DUMP` liste les mesures de pas d'hier et d'aujourd'hui, avec l'heure de leur dernière donnée.

| Scénario | État |
|---|---|
| `fresh` | Accueil terminé aujourd'hui, aucune donnée |
| `streak6` | 6 jours validés, 4/7 : la prochaine validation donne un gel |
| `streak29` | 29 jours validés, 4/7 : la prochaine validation atteint le palier de 30 |
| `broken` | Série de 12 perdue hier, sans gel ni réparation possible, 2/7 |
| `repairable` | Série de 5 perdue hier, rétablie si la journée atteint 6/7 ; 4/7 |
| `perfect_yesterday` | Journée parfaite hier, coffre à ouvrir, 2/7 |
| `month` | 30 jours variés, avec tous les résultats de journée ; 4/7 |
| `evening_danger` | 21 h (l'horloge est décalée), 3 objectifs sur les 5 requis, série de 10 en danger |

- `SEED` compte les jours depuis la date de l'application : `SET_TIME` avant lui choisit le jour de la semaine. Seuls
  `RESET` et `--es at now` ramènent à l'heure réelle : finir une recette par l'un des deux.
- Le coucher d'aujourd'hui est à venir dans tous les scénarios ; celui d'hier est connu.
- Les célébrations d'un scénario sont déjà vues, sauf le coffre à ouvrir et la série perdue. Ses mesures automatiques
  sont des valeurs forcées, ses gestes (eau, lecture, sport) des saisies normales, qui s'annulent dans l'application.
- Avancer l'horloge puis revenir laisse les badges et les célébrations gagnés entre-temps : recharger un scénario.
- `SEED` et `REFRESH` envoient les notifications dues à l'heure de l'application, comme en vrai. Pour un volet vide, se placer
  d'abord dans les heures de silence (`SET_TIME` à 23 h).
- `DUMP`, clé `notifications` : prochaine alarme à l'heure de l'application (`nextAlarm`) et du téléphone
  (`nextAlarmSystemTime`, celle de `dumpsys alarm`), notifications affichées, fin du journal. L'alarme ne suit pas un
  `SET_TIME` tant que `REFRESH` n'est pas passé.
- `DUMP`, clé `watch` : service actif, premier déverrouillage, dernière alerte par application. Sous `process`, depuis le
  lancement du processus : âge, processeur total et écran éteint (`screenOffCpuMillis`), nombre et heure des sondes (`PROBE`),
  des alarmes de garde (`GUARD`) et des rafraîchissements (`REFRESH`). Le journal du service a le tag `SaimeWatch` ;
  `adb shell setprop log.tag.SaimeWatch DEBUG` y ajoute chaque sonde.
- `DUMP`, clé `focus` : segment, temps restant, focus du jour au journal. `endsNotSaved` compte les fins passées que personne
  n'a encore enregistrées : 0 dès que `sync` est passé. Une alarme à moins de 5 s est repoussée par Android : sous cette durée,
  la fin hors de l'application arrive en retard. `SET_TIME` après la fin d'un segment le fait défiler sans attendre.
- Une alerte de temps d'écran ne part qu'une fois par jour et par limite : changer de limite pour la revoir.
- Le système ignore ce décalage : une alarme se pose à l'heure réelle plus `échéance - clock.now()`, jamais à
  l'échéance elle-même.
- Le temps d'écran suit lui aussi l'heure réelle, celle des événements d'usage : décaler l'horloge n'allonge pas une
  session en cours.
- **Ajouter une action** ne modifie aucun fichier existant : un module Hilt du source set `debug`, dans le paquet de la
  fonctionnalité, avec `@Binds @IntoMap @StringKey("NOTIFY")` vers un `DebugAction`. De même, un `DumpSection` ajoute
  une clé à `DUMP`.

## 9. Tests et vérification

- `:domain` : tests unitaires obligatoires pour chaque règle de la conception (JUnit, `kotlin.test`).
- `:app` : tests unitaires là où ils ont du sens (dépôts Room avec Robolectric, correspondances de
  données). Les écrans sont vérifiés sur le téléphone, captures à l'appui.
- L'agent de MockK se charge au lancement de la JVM de test (`MockKAgent`, `app/build.gradle.kts`) : l'attacher en cours de
  route échouait par moments et faisait tomber une cinquantaine de tests.
- Un test ne doit rien laisser tourner : un travail WorkManager encore actif échoue dans le test suivant, sa base fermée
  (`WaterWidgetTest.place`).
- Commandes : `./gradlew :domain:test`, `./gradlew :app:testDebugUnitTest`,
  `./gradlew :app:assembleDebug`, `./gradlew :app:lintDebug`, `./gradlew :app:installDebug`.

## 10. Système de design

- `SaimeTheme { … }` enveloppe chaque écran. Les couleurs et les animations se lisent dans
  `SaimeTheme.colors` et `SaimeTheme.motion`, la typographie et les formes dans `MaterialTheme`, les
  espacements et tailles dans `Spacing`, `Dimens` et `RingSize`. Pas de couleur ni de taille en dur.
- `SaimeFocusTheme { … }` : la palette de la vue de focus, sombre dans les deux thèmes. Rien d'autre ne s'en sert.
- Un texte posé sur une couleur vive (vert, corail, soleil) prend `colors.onAccent`, jamais du blanc :
  il serait illisible. Les couleurs d'objectif (`goal.visuals.color`) ne servent pas au texte.
- Un élément qui a une tranche s'appuie ; un élément sans tranche ne s'appuie pas, sauf les puces et le
  bouton discret.
- `SaimeTheme.motion` supprime les animations quand le système le demande : toute animation passe par lui.
- Composants (`ui.components`) : `SaimeButton`, `SaimeCard`, `SaimeChip`, `SectionHeader`, `ProgressRing`,
  `ProgressBar`, `DayGauge`, `XpBar`, `StreakBadge`, `GoalIcon`, `BadgeMedal`. Un nouveau composant public a son
  aperçu dans la galerie, sinon un test échoue.
- Un badge a son symbole et sa couleur dans `ui.theme` (`BadgeId.icon`, `BadgeId.color`), son nom et sa condition dans
  `:domain` (`BadgeId.definition`). Page `Badges` de la galerie : les 18 obtenus.
- Mascotte (`ui.mascot`) : `Mascot(stage, mood, modifier)` dans un écran, à qui l'on donne une taille ;
  `MascotBubble(text)` à sa droite ; `MascotBitmapRenderer.render(stage, mood, sizePx)` pour un widget ou une
  notification, avec `mood.description` comme texte alternatif. Un stade est un `PlantShape`, dont le `PlantHeart` est une
  feuille, une fleur ou un feuillage ; une humeur est une `MascotPose`. `prototypes/widget-aujourdhui/index.html` recopie
  ce dessin en SVG (partie « 2. Mascotte ») : le changer aux deux endroits. Ses couleurs sont les mêmes dans les deux
  thèmes (`MascotPalette`) : une image convient donc à tous les fonds. `MascotVoice` garde la réplique affichée : seul
  `TodayViewModel` la fait parler, à chaque passage sur l'écran. `DUMP` la donne (`mascot.line`), `null` si l'écran n'a pas
  encore été montré ; `RESET` ne remet pas son tour à zéro.
- Icône et lancement : le logo (`ic_launcher_foreground`, le même dessin que `docs/logo.svg`) sert à l'icône et à
  l'écran de lancement. Une activité a `Theme.Saime`, dont le fond de fenêtre suit le thème du système ; seule
  `MainActivity` a `Theme.Saime.Launch`, qui garde le logo affiché jusqu'à la lecture des réglages.
- Galerie : `adb shell am start -S -n fr.saime.app/.debug.GalleryActivity --es page Boutons`. Une nouvelle
  page est une ligne dans `galleryPages`, avec son contenu dans son propre fichier. `--ez dark false` impose un thème sans
  toucher au réglage du téléphone. Page `Détail` : le gabarit de détail sur les vraies données, `--es goal STEPS` au choix.
