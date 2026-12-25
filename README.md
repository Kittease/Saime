# Saime

Application Android personnelle de suivi d'habitudes. Sept objectifs par jour (pas, temps d'écran, lecture, sport, sommeil,
coucher, eau), une série à tenir, et une pousse qui grandit avec toi. Elle est écrite en Kotlin (Compose, Glance) pour un seul
appareil : Xiaomi 15 Ultra, Android 17, HyperOS 4. Les données restent sur le téléphone.

1. [Premier lancement](#premier-lancement)
2. [Ce qu'il faut savoir](#ce-quil-faut-savoir)
3. [Construire et installer](#construire-et-installer)
4. [Lancer les tests](#lancer-les-tests)
5. [Publier une version](#publier-une-version)
6. [Outils de debug](#outils-de-debug)
7. [Organisation du code](#organisation-du-code)
8. [Ajouter un objectif](#ajouter-un-objectif)
9. [Si ça ne marche plus](#si-ça-ne-marche-plus)
10. [Documents](#documents)

## Premier lancement

Saime est livrée installée et vide, le 25 décembre 2026. Il te reste l'accueil à faire. Sont déjà en place : les
autorisations de lecture de Santé Connect, les notifications, l'accès aux statistiques d'usage, la batterie « Pas de
restriction », le démarrage automatique et les deux widgets.

Ces points n'ont pas pu être vérifiés sans toi, car ils demandent de déverrouiller le téléphone, de le redémarrer ou d'attendre.

**Tout de suite**

- [ ] Déverrouille le téléphone, ouvre Saime et fais l'accueil. À la fin, la notification « Aujourd'hui … » doit apparaître :
      la veille ne démarre qu'à ce moment-là.
- [ ] Ajoute un verre dans Saime : les deux widgets doivent suivre.
- [ ] Verrouille le téléphone peu avant un rappel. L'envoi écran éteint est prouvé, pas l'affichage sur l'écran verrouillé.

**Demain matin**

- [ ] Le brief doit arriver au premier déverrouillage après ton heure de lever (7 h 30 par défaut).
- [ ] Après une nuit avec la montre : ta durée de sommeil et ton heure de coucher sont dans Saime.

**Après un redémarrage du téléphone**

- [ ] Sans ouvrir Saime, attends deux minutes : la notification « Aujourd'hui … » doit être revenue. Sinon, voir
      [docs/hyperos.md](docs/hyperos.md).
- [ ] L'icône du tiroir d'applications est une graine à la feuille en cœur. Avant le redémarrage, le téléphone peut encore
      montrer l'ancienne, une pousse à deux feuilles.
- [ ] Le sélecteur de widgets montre le bon nom et le bon aperçu pour « Aujourd'hui ».

**Dans les jours qui suivent**

- [ ] Après une séance avec la montre, Saime te propose de la valider.
- [ ] Sur un jour complet, le total de pas est celui de Mi Fitness. Le 25 décembre ne compte pas : les pas d'avant 9 h 16,
      heure où la synchro a été activée, ne sont jamais envoyés.
- [ ] La notification permanente s'efface d'un geste et revient quand son contenu change : c'est normal.

**À décider : l'intensité des rappels** (Réglages → Notifications). En Standard, Saime envoie au plus 4 rappels par jour, et
ceux de l'eau et des pas passent après la série, le coucher, la lecture et le sport. Le rappel d'eau de 15 h ne part donc pas
quand ces quatre-là sont encore à venir. « Intense » (6 par jour) le fait partir ; « Douce » se limite à 2.

Le widget Aujourd'hui en 4×1, en 4×3 et en thème clair n'a été vu que sur l'émulateur. Le thème clair de l'application n'a été vu
que dans la galerie de composants.

## Ce qu'il faut savoir

**Deux réglages de HyperOS sont indispensables** aux rappels et à la veille du temps d'écran. Ils se posent depuis Saime →
Réglages → Autorisations et sources :

| Réglage | Chemin | Sans lui |
|---|---|---|
| Batterie sans restriction | Ouvrir le réglage → **Pas de restriction** | HyperOS gèle Saime à l'ouverture d'une autre application : 4 visites sur 5 sans compte à rebours ni alerte |
| Démarrage automatique | Ouvrir le réglage → allumer **Saime** | Tuée, la veille met jusqu'à une minute à revenir. Après un redémarrage, elle ne revient sans doute pas seule |

Avec les deux, écran éteint pendant 45 min, un rappel dû à 17:30:00 est parti à 17:30:04, le travail de fond est passé toutes
les 15 min et Saime a pris 1,2 s de processeur. Limites de cette mesure : le câble USB était branché, et le téléphone a été
déverrouillé 16 s. Détails dans [docs/hyperos.md](docs/hyperos.md).

**Tes données**

- Réinstaller par-dessus garde tout : série, XP, badges, mesures, widgets, autorisations et réglages HyperOS.
- **Désinstaller Saime ou effacer ses données supprime tout.** Exporte d'abord : Réglages → Export et import → Exporter mes
  données.

**L'application installée est un build de debug**

- Dans Santé Connect, la fiche de Saime propose d'écrire des pas, du sommeil et de l'exercice. Laisse ces accès refusés :
  Saime ne les demande jamais, ils ne servent qu'aux données de test (`HEALTH_STEPS`, `HEALTH_SLEEP`, `HEALTH_EXERCISE`).
- Les outils de debug ADB sont présents. La permission `DUMP` les réserve à ADB : aucune application ne peut s'en servir.

**Comportements qui surprennent**

- « Xiaomi 15 Ultra » figure parmi les sources de pas de Santé Connect depuis que Saime a le droit de les lire. C'est sans
  effet : Saime ne lit que Mi Fitness.
- L'accès aux statistiques d'usage a été accordé par ADB. Si tu le refais à la main, HyperOS affichera un avertissement que tu
  n'as pas encore vu.
- Après un arrêt forcé (« Forcer l'arrêt »), le premier tap sur un widget ouvre l'application au lieu de compter le verre.
  C'est une limite d'Android.
- Les widgets utilisent la police du système, pas celle de l'application.
- Pour que Saime ajoute elle-même un widget, HyperOS demande l'autorisation « raccourcis sur l'écran d'accueil » (application
  Sécurité → autorisations de Saime). À la main : appui long sur l'accueil → Widgets → Plus de widgets → Saime. La recherche
  ne la trouve pas.

## Construire et installer

Il faut un Mac avec :

| Outil | Version | Emplacement sur ce Mac |
|---|---|---|
| JDK | 21 | `/opt/homebrew/opt/openjdk@21` |
| SDK Android | `platforms/android-37.0`, `build-tools/37.0.0`, `platform-tools` | `/opt/homebrew/share/android-commandlinetools` |

Gradle n'est pas à installer : `./gradlew` télécharge la bonne version. Depuis la racine du dépôt, dans chaque nouveau
terminal :

```sh
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
export ANDROID_HOME=/opt/homebrew/share/android-commandlinetools
```

Construire. L'APK arrive dans `app/build/outputs/apk/debug/app-debug.apk` :

```sh
./gradlew :app:assembleDebug
```

Installer, téléphone branché et déverrouillé, débogage USB et « Installer via USB » activés (options pour les développeurs) :

```sh
adb devices                  # le téléphone doit être listé, suivi de « device »
./gradlew :app:installDebug
```

- Si HyperOS demande « Installer cette application via USB ? », accepte dans les 10 secondes : passé ce délai, il refuse seul.
- Construis toujours sur le même Mac. La signature vient de `~/.android/debug.keystore` : avec une autre clé, Android refuse la
  mise à jour, et il faudrait désinstaller, donc tout perdre. Garde une copie de ce fichier. Les releases GitHub suivent la
  même règle : voir [Publier une version](#publier-une-version).
- Après une **première** installation, ou une désinstallation, refais les deux réglages HyperOS ci-dessus.

## Lancer les tests

```sh
./gradlew :domain:test              # règles du produit, rapide
./gradlew :app:testDebugUnitTest    # base, écrans, widgets, notifications (sans téléphone)
./gradlew :app:lintDebug            # à lancer seul
```

Les rapports sont dans `domain/build/reports/tests/test/index.html`, `app/build/reports/tests/testDebugUnitTest/index.html` et
`app/build/reports/lint-results-debug.html`.

## Publier une version

Le dépôt est sur GitHub : <https://github.com/Kittease/saime>. Le workflow `.github/workflows/ci.yml` y lance, à chaque envoi
sur `main`, les tests, la construction et le lint ; l'APK obtenu est téléchargeable depuis la page de l'exécution (onglet
Actions, artefact `saime-apk`, gardé 90 jours).

Pour publier une version dans l'onglet Releases, pousse un tag `vX.Y.Z` :

```sh
git tag v0.2.0
git push origin v0.2.0
```

Le workflow construit alors `saime-0.2.0.apk`, dont la page « À propos » affiche 0.2.0, et crée la release avec ce fichier.
Repousser le même tag, ou relancer l'exécution, remplace le fichier de la release.

**Signature.** Android n'installe une mise à jour que si elle est signée avec la même clé que la version en place.

| Secret `DEBUG_KEYSTORE_BASE64` du dépôt | Clé utilisée par le CI | Conséquence |
|---|---|---|
| Présent | Celle du secret, la même à chaque fois | Une release s'installe par-dessus la précédente, données conservées |
| Absent | Une clé neuve à chaque exécution | Il faut désinstaller Saime avant chaque installation, donc perdre ses données |

Le secret est en place depuis le 25 décembre 2026 : il contient `~/.android/debug.keystore` de ce Mac, encodé en base64. Les
releases s'installent donc les unes par-dessus les autres, et par-dessus les constructions faites sur ce Mac. Empreinte SHA-256
du certificat attendu : `19d2bf259e972e91cd33b41ef0acff88c48ef8ca664ccd7b2ba2a6742d880933`. Pour le reposer (autre dépôt, clé remplacée) :

```sh
base64 -i ~/.android/debug.keystore | gh secret set DEBUG_KEYSTORE_BASE64 --repo Kittease/saime
```

**Exception : la release 0.1.0** a été signée avec une clé jetable, avant la pose du secret. Aucune version ne peut la
remplacer sur place. Pour passer de la 0.1.0 à une version suivante sans rien perdre : dans Saime, Réglages → Export et
import → exporter ; désinstaller Saime ; installer la nouvelle release ; refaire l'accueil, puis Réglages → Export et import →
importer le fichier. C'est à faire une seule fois.

**Numéro de version.** Le tag fixe la version de la release. La valeur par défaut, pour une construction sur ce Mac, est dans
`app/build.gradle.kts` (`saimeVersion`) : monte-la en même temps que tu poses le tag. Android refuse d'installer une version
plus ancienne que celle en place.

Chaque release indique dans sa description quelle clé a servi, avec l'empreinte du certificat.

**Paramètres restreints.** Une application installée en ouvrant un fichier APK sur le téléphone (téléchargement, gestionnaire
de fichiers) est classée par Android en « paramètres restreints ». L'interrupteur des statistiques d'usage, dont dépend le
temps d'écran, répond alors « L'accès a été refusé à cette appli ». Deux façons d'en sortir :

- sur le téléphone, après avoir vu ce refus une fois : Paramètres → Applications → Saime → menu ⋮ → « Autoriser les
  paramètres restreints », puis recommencer depuis Saime ;
- ou installer par câble, ce qui n'a pas cette restriction : `adb install -r saime-X.Y.Z.apk`.

Constaté le 25 décembre 2026 avec la release 0.1.0 ; le chemin exact du menu sur HyperOS 4 reste à confirmer.

## Outils de debug

Une même commande lance toutes les actions, téléphone branché. Celle-ci affiche l'état du jour, sans rien changer de ta
journée :

```sh
adb shell am broadcast -n fr.saime.app/.debug.DebugReceiver -a fr.saime.app.debug.DUMP
```

Les autres actions servent à préparer un état de test : charger un scénario, décaler l'horloge, simuler une mesure, envoyer
une notification. La liste est dans [docs/architecture.md](docs/architecture.md), §8.

> [!WARNING]
> `RESET`, `SEED` et `IMPORT` **remplacent toutes tes données**, sans confirmation. Exporte avant de t'en servir.

Le journal de l'application se lit sans rien modifier :

```sh
adb logcat -d -s SaimeSync SaimeWatch SaimeDebug
```

`SaimeSync` suit les synchros, `SaimeWatch` la veille du temps d'écran, `SaimeDebug` les actions ci-dessus.

## Organisation du code

| Dossier | Contenu |
|---|---|
| `domain/` | Toutes les règles du produit, en Kotlin pur, sans Android : objectifs, série, XP, badges, textes et horaires des notifications |
| `app/` | L'application : base de données, Santé Connect, statistiques d'usage, notifications, veille, widgets, écrans |
| `app/src/debug/` | Outils de debug et galerie de composants |
| `app/schemas/` | Schémas de la base, à garder pour écrire les migrations |
| `docs/` | Documents de référence |
| `tools/` | Verrous qui évitent à deux agents de prendre le téléphone ou `main` en même temps |

Tout passe par `RefreshDay` (`domain/src/main/kotlin/fr/saime/domain/usecase/RefreshDay.kt`) : il lit les sources, clôt les
journées passées, évalue la journée en cours, puis prévient les widgets et les notifications.

Règles à tenir :

- Une règle du produit va dans `domain/`, avec son test. `app/` ne calcule rien.
- L'heure vient toujours de `Clock`, jamais du système directement.
- Un champ ajouté à `Settings` ou à `PlayerState` a une valeur par défaut.
- Changer une table de la base impose d'augmenter `version` dans `SaimeDatabase` et d'écrire la migration. Sans elle,
  l'application refuse d'ouvrir la base ; elle n'efface rien.

## Ajouter un objectif

Cette marche à suivre vaut pour le poids, l'humeur ou les repas. Elle vient d'un essai réel avec un objectif `MOOD`, jusqu'à la
compilation. Les chemins courts partent de `domain/src/main/kotlin/fr/saime/domain/` et `app/src/main/kotlin/fr/saime/app/`.

**1. Décider la règle.** Écris dans `docs/conception.md` §2 ce qui est mesuré, la cible, et quand l'objectif est atteint. Une
mesure s'enregistre dans `Entry` : un nombre (`value`), et des détails au besoin (`meta`). La base ne change donc pas, et il
n'y a pas de migration à écrire.

**2. Ajouter la valeur à `GoalId`** (`model/Entry.kt`), à la fin de la liste. Compile avec `./gradlew :app:assembleDebug` :
chaque erreur montre un endroit à compléter.

| Fichier de `:domain` | À écrire |
|---|---|
| `engine/day/DayEvaluator.kt` | La règle : atteint, en cours, raté |
| `engine/day/Measured.kt` | Quand la journée a une vraie mesure |
| `engine/day/TodayBoard.kt` | Le bouton rapide (`QuickAction`), ou aucun |
| `engine/history/GoalHistory.kt` | Si une saisie manuelle existe |
| `engine/mascot/MascotLines.kt` | La phrase de la mascotte |
| `engine/notif/RescuePath.kt` | L'effort restant pour sauver la série, ou aucun |
| `engine/recap/WeeklyPlans.kt` | Trois plans « si… alors… » |

| Fichier de `:app` | À écrire |
|---|---|
| `ui/theme/GoalVisuals.kt` | Couleur, icône (`ic_goal_….xml`) et nom (`strings_goals.xml`) |
| `ui/goal/common/GoalText.kt` | La valeur avec son unité |
| `ui/today/GoalTexts.kt` | Le texte de la carte d'Aujourd'hui |
| `ui/settings/goals/GoalSettingCard.kt` | Le réglage de la cible |

**3. Faire ce que le compilateur ne signale pas.**

- **Cible réglable** : un champ dans `GoalTargets` (`model/Settings.kt`) et une valeur de `NumberSetting`
  (`engine/settings/NumberSetting.kt`), qui porte les bornes.
- **Saisie** : une classe d'actions sur le modèle de `WaterActions` (`usecase/WaterActions.kt`), fournie à Hilt.
- **Écran de détail** : un module sur le modèle de `ui/goal/water/WaterDetailModule.kt`, et un écran bâti sur
  `GoalDetailScaffold`. S'il manque, le test `GoalDetailRegistryTest` échoue.
- **Mesure automatique**, par exemple le poids depuis Santé Connect : une `AutoSource` sur le modèle de `SleepSource` et
  `SleepModule` (`data/health/`), son autorisation dans `HealthReadPermission` et dans `AndroidManifest.xml`.
- **Bouton rapide** : `quickActionLabel` (`ui/today/GoalTexts.kt`), `TileOrder` (`widget/today/GoalTile.kt`) et
  `RunQuickAction` (`widget/today/TodayWidget.kt`). Pour une mesure automatique : `MeasuredGoals`
  (`widget/today/Measure.kt`).
- **Rappel** : `NotificationKind`, `NotificationSchedule`, `NotificationComposer` et `NotificationTexts`.
- **Mascotte** : la place de l'objectif dans `QUICKEST_FIRST` (`engine/mascot/MascotEngine.kt`).
- **Export** : augmente `BackupFormat.VERSION`, car une ancienne version ne saurait pas lire ce nouvel objectif.

**4. Mettre à jour les tests.** Une cinquantaine supposent sept objectifs. `RefreshDayTest` ne compile plus tant que sa
fonction `meet` ne connaît pas le nouveau. Ajoute un test pour ta règle.

**5. Installer, puis activer l'objectif** dans Réglages → Objectifs et rythme. Il ne s'active pas seul : la liste des objectifs
actifs est déjà enregistrée sur ton téléphone. À cette occasion :

- décide si la journée se valide toujours à 5 objectifs, maintenant sur 8 ;
- sache qu'une journée parfaite demande un objectif de plus ;
- regarde si un bouton ou une mesure de plus tient dans le widget Aujourd'hui.

## Si ça ne marche plus

Commence toujours par **Réglages → Autorisations et sources → Tout vérifier**. La page montre ce qui manque, avec un bouton pour
le réparer. Seul le démarrage automatique reste « À vérifier à la main » : HyperOS ne dit pas s'il est accordé.

### Les pas ne remontent plus

1. Ouvre Mi Fitness sur l'onglet Santé, puis reviens dans Saime. Souvent, la montre n'envoie ses mesures qu'à ce moment-là.
2. Dans Mi Fitness, onglet Appareil, la montre doit être connectée.
3. Dans Mi Fitness → Profil → Données de tiers → Health Connect, le bouton doit afficher **Déconnecter**. S'il affiche
   « Connecter », appuie dessus et coche Exercice, Pas et Sommeil.
4. Dans Saime, « Pas » et « Lecture en arrière-plan » doivent être OK dans Autorisations et sources.
5. En dernier recours, déconnecte puis reconnecte Health Connect dans Mi Fitness. Les mesures d'avant la reconnexion ne
   seront sans doute pas envoyées.

Le sommeil et les séances suivent le même chemin. Détails dans [docs/mi-fitness.md](docs/mi-fitness.md).

### Les notifications n'arrivent pas

1. Vérifie que c'est anormal. Saime n'envoie rien en mode pause, pendant les heures de silence, avant la fin de l'accueil, ni
   pour un objectif déjà atteint. Le nombre par jour est limité. Après 3 jours sans interaction, il n'en reste qu'une par
   jour ; après 7 jours, Saime s'arrête et ne revient que le lundi.
2. Réglages → Notifications : regarde l'intensité, les types coupés et la « Journée type », qui montre les rappels prévus.
3. Autorisations et sources : « Notifications », « Alarmes exactes » et « Batterie sans restriction » doivent être OK.
   Vérifie aussi le démarrage automatique.
4. Pas de compte à rebours dans une application suivie : c'est presque toujours la batterie. « Veille en direct » doit être
   OK, et « Veille en direct » allumée dans Réglages → Notifications.

Avec le téléphone branché :

```sh
adb shell dumpsys deviceidle whitelist | grep saime    # une ligne : batterie sans restriction
adb shell appops get fr.saime.app 10008                # allow : démarrage automatique activé
adb logcat -d -s SaimeSync SaimeWatch                  # « travail périodique » toutes les 15 min environ
```

### Un widget est figé

1. Ouvre Saime : chaque ouverture met les widgets à jour. S'ils se réveillent, le problème vient de l'arrière-plan : reprends
   les points 3 et 4 ci-dessus.
2. Si l'application a été arrêtée de force, l'ouvrir une fois suffit.
3. Si le widget affiche un point d'exclamation (« Accès »), c'est une autorisation : voir Autorisations et sources.
4. Toujours figé : retire-le de l'accueil et remets-le (appui long sur l'accueil → Widgets → Plus de widgets → Saime). Tes
   données ne sont pas dans le widget, tu ne perds rien.

### L'application ne s'ouvre plus après une modification du code

Ne la désinstalle pas : tes données sont encore là. La cause la plus probable est une table modifiée sans migration. Reviens à
la version précédente du code, réinstalle par-dessus, puis écris la migration (`docs/architecture.md`, §4).

## Documents

| Document | Contenu |
|---|---|
| [docs/conception.md](docs/conception.md) | Le produit : objectifs, série, XP, notifications, écrans. Fait foi pour toute règle |
| [docs/architecture.md](docs/architecture.md) | Le code : modules, contrats, base de données, outils de debug |
| [docs/plateforme.md](docs/plateforme.md) | Faits vérifiés sur Android 17, Santé Connect et HyperOS |
| [docs/hyperos.md](docs/hyperos.md) | Réglages du téléphone, mesures et diagnostic |
| [docs/mi-fitness.md](docs/mi-fitness.md) | Trajet des mesures de la montre jusqu'à Saime |
| [docs/agents.md](docs/agents.md) | Protocole des agents qui prennent un ticket |

Le reste à faire est dans OpenBoard, projet `SAIME` : `openboard tasks SAIME`.
