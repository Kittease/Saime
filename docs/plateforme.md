# Saime — faits de plateforme

Résultat de la recherche technique du 25 décembre 2026. Chaque fait porte son niveau de preuve :
**[T]** lu sur le téléphone ou la machine, **[O]** documentation officielle, **[C]** source
communautaire, **[?]** non vérifié — à confirmer par le premier ticket qui s'en sert, qui met alors ce
document à jour.

## 1. Environnement

- Téléphone : Xiaomi 15 Ultra (25010PN30G), Android 17, SDK 37.0, HyperOS OS4.0.8.0, 1440×3200 à 600 dpi [T].
- « Débogage USB (paramètres de sécurité) » et « Installer via USB » sont activés [T]. L'écran reste allumé
  tant que le téléphone est branché [T].
- **Installation par USB** : HyperOS demande « Installer cette application via USB ? » et refuse seul
  après 10 secondes (`INSTALL_FAILED_USER_RESTRICTED`). Le choix est mémorisé par application quand la
  case « Se souvenir de mon choix » est cochée. L'utilisateur a autorisé `fr.saime.app` : les
  installations passent désormais sans question [T]. Un refus mémorisé par erreur se défait dans
  l'application Sécurité, écran « Installation via USB » ; désactiver puis réactiver « Installer via USB »
  dans les options pour les développeurs ne suffit pas [T].
- Mac : le `java` du PATH est OpenJDK 27. Le JDK 21 à utiliser est
  `/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home` [T].
- SDK Android : `/opt/homebrew/share/android-commandlinetools`, avec `platforms/android-37.0`,
  `build-tools/37.0.0` et `platform-tools` installés [T]. Pas d'Android Studio, pas de Gradle système.
- `sdkmanager` est une surcouche dépréciée du nouvel outil `android` (`android sdk install …`) [T].

## 2. Versions à utiliser

Dernières versions stables relevées dans les métadonnées Maven, sauf le BOM Compose (voir plus bas).

| Composant | Version |
|---|---|
| Android Gradle Plugin | 9.5.3 |
| Gradle | 9.8.2 |
| Kotlin, plugin Compose (`org.jetbrains.kotlin.plugin.compose`) | 2.5.0 |
| KSP | 2.3.16 |
| Compose BOM | 2026.09.00 (Compose 1.12.1, Material 3 1.4.0) |
| Glance (`glance-appwidget`, `glance-material3`) | 1.2.0 |
| Health Connect (`connect-client`) | 1.1.0 |
| Room | 2.8.5 |
| Hilt / androidx.hilt | 2.61 / 1.4.0 |
| WorkManager | 2.12.0 |
| Navigation Compose | 2.10.2 |
| DataStore | 1.3.0 |
| kotlinx-serialization / coroutines | 1.13.0 / 1.11.0 |
| core-splashscreen, core-ktx, activity-compose, lifecycle | 1.2.0, 1.20.0, 1.13.1, 2.11.1 |
| JUnit 4 / Jupiter, Turbine, Robolectric, MockK | 4.13.2 / 6.1.3, 1.2.1, 4.18.1, 1.14.13 |

- `compileSdk = 37`, `targetSdk = 37`, `minSdk = 34`.
- AGP 9.5 demande Gradle ≥ 9.6 et un JDK ≥ 17. Le Kotlin Android est intégré à AGP 9 : ne pas appliquer
  `org.jetbrains.kotlin.android`. kapt est incompatible : KSP uniquement [O].
- Kotlin 2.5.0 est officiellement testé jusqu'à AGP 9.4.1, mais la compilation, les tests et lint passent
  avec 9.5.3 [T]. Solution de repli entièrement dans la matrice testée : **AGP 9.4.1**.
- **BOM Compose bloqué à 2026.09.00** : à partir de 2026.11.01, Compose 1.13 exige `compileSdk` 37.1, or
  seule la plateforme `android-37.0` est installée [T].
- **Hilt 2.61 et Kotlin 2.5** : Hilt embarque `kotlin-metadata-jvm` 2.4.0, qui refuse les métadonnées de
  Kotlin 2.5. `:app` ajoute donc `ksp(libs.kotlin.metadata.jvm)`, aligné sur la version de Kotlin [T].
- Dates et heures : `java.time` suffit (`minSdk 34`), pas besoin de kotlinx-datetime.

### Construire sans Android Studio

```sh
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
export ANDROID_HOME=/opt/homebrew/share/android-commandlinetools
```

Amorcer le wrapper : télécharger `https://services.gradle.org/distributions/gradle-9.8.2-bin.zip` dans un
dossier temporaire et lancer `<dossier>/bin/gradle wrapper --gradle-version 9.8.2`. L'outil `android`
propose aussi `android create empty-activity` (gabarit AGP 9) : en vérifier et fixer les versions [?].

## 3. Health Connect

Manifeste :

```xml
<uses-permission android:name="android.permission.health.READ_STEPS"/>
<uses-permission android:name="android.permission.health.READ_SLEEP"/>
<uses-permission android:name="android.permission.health.READ_EXERCISE"/>
<uses-permission android:name="android.permission.health.READ_HEALTH_DATA_IN_BACKGROUND"/>
<uses-permission android:name="android.permission.health.READ_HEALTH_DATA_HISTORY"/>

<activity-alias android:name="ViewPermissionUsageActivity" android:exported="true"
    android:targetActivity=".PermissionsRationaleActivity"
    android:permission="android.permission.START_VIEW_PERMISSION_USAGE">
  <intent-filter>
    <action android:name="android.intent.action.VIEW_PERMISSION_USAGE"/>
    <category android:name="android.intent.category.HEALTH_PERMISSIONS"/>
  </intent-filter>
</activity-alias>
```

- **Pas** : `aggregate(AggregateRequest(setOf(StepsRecord.COUNT_TOTAL), TimeRangeFilter.between(début, fin)))`
  avec des `LocalDateTime`. L'agrégation dédoublonne entre applications ; `readRecords` non [O].
- **Attention au double comptage** : dès qu'une application détient `READ_STEPS`, Health Connect
  enregistre aussi les pas du téléphone lui-même. Pour ne compter que la montre, filtrer sur l'origine
  Mi Fitness : `dataOriginFilter = setOf(DataOrigin("com.xiaomi.wearable"))` [O].
- **Sommeil et exercices** : `readRecords(SleepSessionRecord)` (avec `.stages`),
  `readRecords(ExerciseSessionRecord)` (avec le type d'exercice). Pagination par `pageToken`.
- **Historique** : 30 jours avant le premier accord, sauf avec `READ_HEALTH_DATA_HISTORY` [O].
- **Lecture en arrière-plan** : `READ_HEALTH_DATA_IN_BACKGROUND` et vérification de la fonctionnalité
  `FEATURE_READ_HEALTH_DATA_IN_BACKGROUND` [O].
- **Limites** relevées pour Saime dans `dumpsys healthconnect` : en arrière-plan, 1 000 lectures par quart d'heure et
  8 000 par jour ; 80 000 au premier plan [T].
- **Accord en ADB** : ces autorisations sont de niveau `dangerous` ici, donc
  `adb shell pm grant fr.saime.app android.permission.health.READ_STEPS` fonctionne, écriture et arrière-plan
  compris [T].
  L'alias d'activité ci-dessus doit exister pour qu'un accord soit possible [O].
- **Un agrégat n'additionne que les applications de la liste « Sources de données et priorité »** de Santé Connect,
  même avec un filtre d'origine ; `readRecords` les voit toutes. L'accord d'écriture par l'interface y inscrit
  l'application, `pm grant` non. Mi Fitness y est en premier, le téléphone (« Xiaomi 15 Ultra ») en second [T].
- Un agrégat jusqu'à minuit accepte une tranche qui finit dans le futur et la compte en entier [T].
- Application fermée sans `READ_HEALTH_DATA_IN_BACKGROUND`, toute lecture lève une `SecurityException` [T].
- Une lecture prend de 1 à 45 ms [T].
- `android.health.connect.action.MANAGE_HEALTH_PERMISSIONS` est réservé au système (`SecurityException`). Une application
  ouvre l'accueil de Santé Connect avec `HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS` [T].
- État de Health Connect : `adb shell dumpsys healthconnect`.

## 4. Mi Fitness → Health Connect

Chemin complet, mesures et dépannage : [mi-fitness.md](mi-fitness.md).

- **Synchro activée le 25 décembre 2026** : Mi Fitness 3.60.0i a l'écriture des pas, du sommeil et des
  exercices. Les pas arrivent [T] ; sommeil et séances restent à constater [?].
- **Pas de rattrapage** : seules les mesures postérieures à l'activation sont envoyées [T].
- **Délai** : environ 1,4 s après l'ouverture de Mi Fitness. Application fermée, les pas comptés par le téléphone
  arrivent aussi (8 s mesurées), mais il manquait 57 pas sur 633 une heure après la marche [T].
- **Pas regroupés par tranches de 30 min**, mises à jour sans doublon : agréger jusqu'à la fin de la journée, pas
  jusqu'à maintenant [T].
- **Deux sources** : Santé Connect enregistre aussi les pas du téléphone (« Xiaomi 15 Ultra »). Filtrer sur Mi
  Fitness, ne jamais additionner les deux [T].

## 5. Temps d'écran

- HyperOS journalise bien `ACTIVITY_RESUMED` / `PAUSED` / `STOPPED` pour Instagram [T].
- Utiliser `queryEvents(UsageEventsQuery.Builder(début, fin).setPackageNames(…).setEventTypes(…).build())`.
  Ne pas utiliser `queryUsageStats` pour « aujourd'hui » : sa plage s'élargit à des tranches entières [O].
- Calcul : partir de minuit moins une marge ; apparier chaque `RESUMED` à son `PAUSED` ou `STOPPED` par
  classe d'activité ; couper à minuit ; fermer un intervalle ouvert à `SCREEN_NON_INTERACTIVE`,
  `KEYGUARD_SHOWN` ou `DEVICE_SHUTDOWN`, sinon à l'instant présent.
- L'API publique ne donne pas l'instance d'activité, visible dans `dumpsys usagestats`. Un `STOPPED` qui suit de
  quelques secondes la pause de la même classe concerne l'exemplaire précédent : l'ignorer. Sans pause récente,
  l'application a été tuée. Sur 24 h, le résultat est le même que par instance pour Instagram [T].
- Au réveil, `RESUMED` arrive avant `SCREEN_INTERACTIVE` et `KEYGUARD_HIDDEN` : ne pas attendre ces deux-là [T].
- Les événements du téléphone portent le paquet `android`, à ajouter à `setPackageNames` [T].
- Sans l'accès, `queryEvents` renvoie une liste vide et non une erreur : vérifier l'accès, sinon on lit un faux 0 [?].
- Accès : `adb shell appops set fr.saime.app GET_USAGE_STATS allow` ; écran de réglage
  `Settings.ACTION_USAGE_ACCESS_SETTINGS`, qui mène droit à l'interrupteur de Saime avec `package:fr.saime.app` [T].
- Écart constaté avec le Bien-être numérique : moins d'une minute, car il arrondit vers le bas (30,7 min mesurées,
  « 30 minutes » affichées). Lire trois jours d'événements d'une application prend une vingtaine de millisecondes [T].
- **Détection en direct sans service d'accessibilité** : service de premier plan de type `specialUse`
  (autorisation `FOREGROUND_SERVICE_SPECIAL_USE` et propriété
  `android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE`), qui interroge les événements toutes les 1 à 2 s,
  seulement quand l'écran est actif. Pas de limite de 6 heures pour ce type [O].
- Démarrage du service autorisé depuis une activité visible, un récepteur `BOOT_COMPLETED`, une alarme
  exacte, un tap sur une notification ou un widget [O].
- Compte à rebours sans mise à jour chaque seconde : notification permanente avec
  `setUsesChronometer(true)`, `setChronometerCountDown(true)` et `setWhen(échéance)`. HyperOS l'affiche à droite du titre [T].
- Le service `specialUse` tourne, et survit à un balayage de l'application des récentes [T].

## 6. Rappels fiables sur HyperOS

Réglages à poser et comment les refaire à la main : [hyperos.md](hyperos.md).

- **Alarmes exactes** : `USE_EXACT_ALARM` est de niveau `normal`, accordée d'office, et convient à une
  application installée hors Play Store [T]. Utiliser `setExactAndAllowWhileIdle` (ou `setAlarmClock`
  pour un rappel qui ne doit pas manquer).
- Les alarmes disparaissent au redémarrage : les reposer sur `BOOT_COMPLETED`, `MY_PACKAGE_REPLACED`,
  `TIME_SET` et `TIMEZONE_CHANGED` [O].
- Notifications : `adb shell pm grant fr.saime.app android.permission.POST_NOTIFICATIONS`.
- Processus tué en arrière-plan (`am kill`), écran allumé et téléphone branché : l'alarme exacte le relance et la
  notification part en moins d'une seconde [T]. Processus vivant, écran éteint et veille profonde : 4 s de retard [T].
  Processus tué écran éteint, ou téléphone redémarré : non vérifié [?].
- Dans le volet, HyperOS montre l'icône de l'application à la place de la petite icône, visible seulement dans la barre
  d'état. Il replie les notifications et, dès deux, les groupe par application : les boutons n'apparaissent qu'une fois
  la notification dépliée [T].
- Une grande icône ou l'heure prennent la place du titre, coupé au bout d'une dizaine de lettres : s'en passer quand le titre
  compte [T].
- **Service tué** : sans démarrage automatique, HyperOS refuse la relance `START_STICKY` (« Reject RestartService »), et
  parfois un service lancé directement par une alarme (« not found »). Une alarme qui passe par une diffusion le relance.
  Avec le démarrage automatique, le système le relance en 1 s [T].
- Sans démarrage automatique, Saime ne revient pas seule après une mise à jour par ADB : l'ouvrir. Avec, elle revient en 1 s [T].
- **Gel** (« GreezeManager ») : au lancement d'une application, HyperOS gèle un lot de processus d'arrière-plan (« LM FZ »),
  service de premier plan compris, puis le dégèle 3 s plus tard (« LM timeout THAW »). Saime est dans le premier lot mais
  pas dans le second : elle reste gelée jusqu'à une diffusion, ou jusqu'à ce qu'on l'ouvre. Ses alarmes, même
  `setExactAndAllowWhileIdle` avec réveil, attendent aussi (« cached alarm! ») [T].
- **« Pas de restriction » supprime ce gel** : 4 visites gelées sur 5 avant, aucune sur 14 après [T]. Diagnostic :
  `adb shell dumpsys greezer`, ligne « Frozen processes », puis l'historique daté des gels par `uid`, avec leur raison.
- WorkManager : période minimale de 15 min, inexacte. Pour la synchro, pas pour les rappels.
- **Démarrage automatique** (opération MIUI 10008) :
  - écran général : `adb shell am start -a miui.intent.action.OP_AUTO_START` [T] ;
  - fiche de l'application : `adb shell am start -a miui.intent.action.APP_PERM_EDITOR --es extra_pkgname fr.saime.app` [T] ;
  - `adb shell appops get fr.saime.app 10008` lit l'état : `allow` une fois l'interrupteur allumé [T]. Le poser par
    `appops set` fonctionnerait [C], non essayé [?].
- **Mise en veille** : `adb shell dumpsys deviceidle whitelist +fr.saime.app`.
- **Batterie → « Pas de restriction »** : depuis l'application, `ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` ouvre la page
  de batterie HyperOS de Saime (`PowerDetailActivity`), sans `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` au manifeste. Choisir
  « Pas de restriction » inscrit Saime dans la liste blanche d'Android, donc `isIgnoringBatteryOptimizations` lit ce
  réglage ; revenir à « Économiseur de batterie » l'en retire [T].
- **Démarrage automatique depuis l'application** : `OP_AUTO_START` s'ouvre sans autorisation [T]. Aucune API publique ne lit
  son état : l'afficher « à vérifier à la main ».
- **Verrouillage dans les applications récentes** : par l'interface uniquement [T].
- Notifications flottantes, sur l'écran de verrouillage et permanentes : autorisées d'office pour une application installée par
  ADB [T]. À relire avec
  `adb shell am start -a android.settings.APP_NOTIFICATION_SETTINGS --es android.provider.extra.APP_PACKAGE fr.saime.app`.
- `dumpsys battery unplug` annule « rester allumé en charge » : l'écran s'éteindrait après son délai, et le téléphone se
  verrouillerait. `adb shell input keyevent 0` toutes les 10 s le garde allumé [T]. `dumpsys battery reset` rallume un
  instant l'écran verrouillé, comme un vrai branchement [T].
- **Icône en cache** : le tiroir d'applications garde l'ancienne icône après une mise à jour par ADB, même si
  `versionCode`, `versionName` ou le nom de la ressource change, ou si le paquet est désactivé puis réactivé.
  La fiche système de l'application montre, elle, la bonne icône [T]. Un redémarrage du téléphone devrait
  suffire [?].

## 7. Widgets Glance 1.2

- Actions : les lambdas (`onClick = { … }`) sont stables mais ne peuvent pas ouvrir d'activité ; sinon
  `actionRunCallback<T>(actionParametersOf(…))` avec un `ActionCallback` sans argument, ou
  `actionStartActivity` [O].
- Mise à jour : `MonWidget().updateAll(context)` depuis l'application ou un travail.
  `updateAppWidgetState` seul ne redessine pas [O].
- Tailles : `SizeMode.Exact` (préféré par la documentation) ou `Responsive`. Avec `Responsive`, le lanceur HyperOS passe
  seul d'une taille à l'autre au redimensionnement et perd du contenu (widget vide jusqu'à la mise à jour suivante) :
  prendre `Exact` [T].
- Aperçus : le sélecteur de HyperOS ignore ceux de `setWidgetPreviews` et montre `previewImage`, ou l'icône de
  l'application à défaut [T].
- Après une installation par ADB, le sélecteur peut montrer le nom et l'icône de l'application à la place de ceux du
  widget, alors que l'APK est bon [T]. Il garde sans doute les anciennes ressources tant que son processus vit [?].
- Épinglage : `GlanceAppWidgetManager(context).requestPinGlanceAppWidget(…)`. Le lanceur HyperOS
  (`com.miui.home`) le gère, avec une boîte de confirmation [T].
- **La première demande d'épinglage** ouvre « Ajouter des raccourcis sur l'Écran d'accueil » (application Sécurité,
  opération MIUI 10017), qui refuse seule après quelques secondes. Le refus est mémorisé : les demandes suivantes
  n'affichent plus rien, alors que `requestPinAppWidget` renvoie toujours vrai [T].
- Pour les lecteurs d'écran, le lanceur HyperOS répète la description d'un `Box` (« Ajouter un verre de 25 cL », deux
  fois), mais pas celle d'un texte ou d'une image : `described`, à poser sur le contenu du bouton [T].
- Un widget 2×1 mesure 144 × 77 dp à l'écran ; un 4×1, 4×2 ou 4×3, 324 × 77, 168 ou 260 dp. `LocalSize` annonce un peu
  plus : 332 × 79, 172 ou 266 dp [T].
- Installer un build qui ne déclare pas un widget supprime ceux qui sont posés ; le lanceur en garde une image inerte, à
  retirer à la main [T].
- Poser un widget à la main : appui long sur l'écran d'accueil → **Widgets** → onglet **Plus de widgets** → **Saime**. Le
  champ de recherche du sélecteur ne trouve pas Saime [T].
- **Aucun moyen de poser un widget en ADB** [T]. Pour la recette : une action de debug qui demande
  l'épinglage, puis `uiautomator dump` et `input tap` sur la confirmation, puis
  `adb shell dumpsys appwidget | grep fr.saime.app`.
- Android 17 : une image de widget ne doit pas dépasser 6 × largeur × hauteur octets, sous peine
  d'`IllegalArgumentException` [O]. Garder les images de mascotte petites.
- Un tap sur un widget relance un processus mort sans le démarrage automatique, même après avoir balayé l'application
  des récentes [T].
- Après `am force-stop`, le premier tap ouvre l'application sans lancer l'action du bouton ; les suivants marchent. Le
  système annule les actions d'une application arrêtée de force : elle ne peut rien y faire [T].

## 8. Commandes utiles pour la recette

```sh
adb install -r -g app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n fr.saime.app/.MainActivity
adb exec-out screencap -p > capture.png
adb shell uiautomator dump /sdcard/ui.xml && adb pull /sdcard/ui.xml
adb shell input keyevent 0 && adb shell input tap X Y   # écran atténué : sans la touche 0, le premier appui est perdu [T]
adb shell cmd notification list
adb shell dumpsys notification
adb shell dumpsys alarm | grep -A4 fr.saime.app
adb shell dumpsys jobscheduler | grep -A3 fr.saime.app
adb shell cmd jobscheduler run -f -n androidx.work.systemjobscheduler fr.saime.app <id>   # sans effet avant l'échéance
adb shell dumpsys appwidget | grep fr.saime.app
adb shell dumpsys usagestats
adb shell dumpsys healthconnect
adb shell appops get fr.saime.app
adb shell cmd uimode night yes|no
```
