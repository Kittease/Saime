# Garder Saime vivante sur HyperOS

HyperOS suspend ou ferme les applications en arrière-plan. Ce document liste les réglages dont Saime a besoin, comment les
refaire à la main, et ce qui casse sans eux. Mesuré le 25 décembre 2026 sur le Xiaomi 15 Ultra (Android 17, HyperOS 4).

Niveaux de preuve, comme dans [plateforme.md](plateforme.md) : **[T]** constaté sur le téléphone, **[?]** non vérifié.

## À faire après chaque nouvelle installation

Une mise à jour garde ces réglages [T]. `adb shell pm clear fr.saime.app` efface la batterie, le
démarrage automatique et les autorisations accordées, mais garde les statistiques d'usage [T]. Désinstaller Saime les efface
sans doute [?].

1. Dans Saime : **Réglages → Autorisations et sources**.
2. « Batterie sans restriction » → **Ouvrir le réglage** → choisir **Pas de restriction**.
3. « Démarrage automatique » → **Ouvrir le réglage** → allumer l'interrupteur de **Saime**. Elle passe alors en haut de la liste.
4. Revenir dans Saime : « Batterie sans restriction » et « Service de veille » doivent afficher **OK**. Le démarrage
   automatique reste toujours « À vérifier à la main », car HyperOS ne dit pas à une application s'il est accordé.

## Les réglages

| Réglage | Valeur | Le poser | Sans lui |
|---|---|---|---|
| Batterie | **Pas de restriction** (d'origine : « Économiseur de batterie ») | Étape 2, ou `adb shell am start -a android.settings.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS -d package:fr.saime.app` | Saime est gelée quand une autre application s'ouvre : 4 visites sur 5 sans compte à rebours ni alerte [T] |
| Démarrage automatique | **Activé** (d'origine : désactivé) | Étape 3, ou `adb shell am start -a miui.intent.action.OP_AUTO_START` | Service tué : jusqu'à une minute avant son retour, au lieu d'une seconde [T]. Pas de retour seul après une mise à jour par ADB, au lieu d'une seconde [T], ni sans doute après un redémarrage [?] |
| Afficher les notifications | **Activé** | Demande de Saime, ou `adb shell pm grant fr.saime.app android.permission.POST_NOTIFICATIONS` | Aucun rappel |
| Notifications flottantes | **Activé** (d'origine) | Paramètres → Notifications → Saime, ou la commande ci-dessous | Pas de bandeau pour la série en danger et les limites de temps d'écran |
| Notifications de l'écran de verrouillage | **Activé** (d'origine) | Idem | Rappels invisibles tant que le téléphone est verrouillé |
| Notifications permanentes | **Activé** (d'origine) | Idem | Effet non essayé [?]. Même activé, le résumé du jour s'efface d'un geste ; le service continue, et le résumé revient dès que son contenu change [T] |
| Statistiques d'usage | **Autorisé** | Autorisations et sources, ou `adb shell am start -a android.settings.USAGE_ACCESS_SETTINGS` | Ni temps d'écran, ni veille en direct |
| Alarmes exactes | Accordées d'office (`USE_EXACT_ALARM`) | Rien à faire | — |

Page des notifications de Saime :
`adb shell am start -a android.settings.APP_NOTIFICATION_SETTINGS --es android.provider.extra.APP_PACKAGE fr.saime.app`.

**Inutiles** : verrouiller Saime dans les applications récentes (la balayer ne l'arrête pas [T]), la modification d'un
composant du système, un service d'accessibilité. Le bouton qui ferme toutes les applications récentes n'a pas été essayé [?].

## Ce qui a été mesuré

Écran allumé. Sauf mention contraire, l'application suivie est la Calculatrice, avec une limite courte :

| Situation | Saime gelée | Compte à rebours |
|---|---|---|
| Réglages d'origine | 4 visites sur 5 | 1 sur 5 |
| Pas de restriction | 0 sur 5 | 5 sur 5 |
| Pas de restriction et démarrage automatique, processus tué puis relancé seul | 0 sur 3 | 3 sur 3 |
| Les deux réglages, Saime balayée des récentes depuis 20 min, débranchement simulé | 0 sur 5 | 5 sur 5 |
| Les deux réglages, une visite d'Instagram | non | oui, avec les deux alertes |

Deux essais de 20 min, Saime balayée des récentes, débranchement simulé, écran allumé sur l'accueil [T] :

- rappel dû à 15:20:09, publié à 15:20:09 ; au premier essai, alarme due et reçue à 14:54:24, sans rappel à envoyer ;
- travail périodique passé à l'heure, toutes les 15 min (14:35:40, 14:50:40, 15:05:40) ;
- dans chaque essai, même processus du début à la fin, jamais gelé, service toujours au premier plan.

Au repos, écran allumé, la veille prend environ 0,3 % d'un cœur [T].

### Écran éteint

Téléphone verrouillé, les deux réglages posés, débranchement simulé, 45 min (17:12 à 17:57) [T]. L'utilisateur l'a déverrouillé
16 s à 17:24 ; la suite, 32 min sans interruption, contient le rappel et deux des trois passages du travail périodique.

| Mesure | Résultat |
|---|---|
| Rappel de sport dû à 17:30:00 | Publié à 17:30:04 |
| Travail périodique | 17:14:58, 17:29:59, 17:44:59 : toutes les 15 min |
| Processus et service | Le même processus du début à la fin, service au premier plan, jamais gelé |
| Veille profonde d'Android | Atteinte en moins de 5 min, sans effet sur les deux premières lignes |
| Processeur, écran éteint | 1,2 s en 45 min, soit environ 0,8 s pour 30 min ; aucune sonde |

- Les 38 s de processeur en 25 min vues une fois par SAIME-43 ne se sont pas reproduites ; leur cause reste inconnue.
- Limite : le câble USB était branché, et ADB actif. Le débranchement simulé trompe la gestion de batterie, mais le processeur
  du téléphone s'endort sans doute moins que dans une poche [?].
- Pour refaire la mesure, relever `/proc/<pid>/stat`, `dumpsys greezer` et `logcat` : `DUMP` passe par une diffusion, qui
  dégèlerait Saime et masquerait un gel.

## À vérifier par l'utilisateur

Ces points demandent de verrouiller ou de redémarrer le téléphone, qui a un schéma de verrouillage : aucun agent ne peut le
rouvrir.

**Retour après un redémarrage**
1. Redémarrer le téléphone, le déverrouiller, et ne pas ouvrir Saime.
2. Attendre deux minutes, puis baisser le volet : la notification « Aujourd'hui … » doit être là.
3. Avec un ordinateur : `adb shell dumpsys activity services fr.saime.app | grep isForeground` et
   `adb shell dumpsys alarm | grep -A4 fr.saime.app/.notif` montrent le service et la prochaine alarme.
4. Rien ? Vérifier le démarrage automatique, puis ouvrir Saime une fois.

**Brief du matin**
1. Le matin, déverrouiller le téléphone après l'heure de lever réglée dans Saime (7 h 30 par défaut).
2. Le brief doit arriver dans les secondes qui suivent. S'il n'arrive que 45 min après l'heure de lever, le déverrouillage n'a
   pas été vu : noter l'heure et regarder « Service de veille » dans Autorisations et sources.

Le service voit bien le premier déverrouillage et rafraîchit la journée dans la seconde [T], mais l'essai a eu lieu à 17:24, trop
tard pour un brief : son envoi reste à voir.

**Écran verrouillé** : verrouiller le téléphone peu avant un rappel et vérifier qu'il s'affiche. Le rappel est publié à l'heure
écran éteint [T] ; seul son affichage reste à voir.

## Lire les notifications

Dès que Saime en a deux, HyperOS les groupe et les replie. Les boutons (« +1 verre », « Chapitre lu », « Séance faite »)
n'apparaissent qu'une fois la notification dépliée : appuyer sur le groupe, puis sur la flèche.

## Diagnostiquer

| Symptôme | Commande | Lecture |
|---|---|---|
| Pas de compte à rebours | `adb shell dumpsys greezer \| grep Frozen` | Le numéro de `adb shell pidof fr.saime.app` y figure : Saime est gelée, revoir la batterie |
| Quand a-t-elle été gelée ? | `adb shell dumpsys greezer \| grep 10483` | Historique daté ; `LM FZ [uid]` : gel au lancement de cette application. 10483 est l'`uid` de Saime, relisible par `dumpsys package fr.saime.app` |
| Batterie sans restriction ? | `adb shell dumpsys deviceidle whitelist \| grep saime` | Une ligne : oui |
| Démarrage automatique ? | `adb shell appops get fr.saime.app 10008` | `allow` : activé ; `ignore` : désactivé |
| Rien ne se rafraîchit | `adb logcat -d -s SaimeSync SaimeWatch` | Une ligne « travail périodique » toutes les 15 min environ |
| Saime consomme trop | `DUMP`, clé `watch.process` ([architecture.md](architecture.md) §8) | Processeur total et écran éteint, nombre de sondes, d'alarmes de garde et de rafraîchissements |
