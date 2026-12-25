# Saime — conception de la V1

Saime (« semer » + « s'aimer ») est une application Android personnelle qui suit sept objectifs quotidiens
et pousse son unique utilisateur à les atteindre, à la manière de Duolingo : sobre, joyeuse, joueuse et
insistante. Elle tourne sur un seul appareil, un Xiaomi 15 Ultra (Android 17, HyperOS 4), avec un
Xiaomi Smart Band 9 Pro relié par Mi Fitness.

Ce document est la référence produit. L'architecture et les contrats de code sont dans
[architecture.md](architecture.md), le protocole des agents dans [agents.md](agents.md).

## 1. Décisions prises avec l'utilisateur

| Sujet | Décision |
|---|---|
| Plateforme | Android natif uniquement (Kotlin, Compose, Glance) |
| Données | 100 % locales, sans compte ni serveur ; export / import JSON |
| Périmètre | Les 7 objectifs ci-dessous, chacun activable et réglable ; pas de création d'objectif libre en V1, mais un moteur générique pour en ajouter ensuite |
| Série | Deux niveaux : une série globale (journée validée à partir de 5 objectifs sur 7) et une série par objectif |
| Sport | Cycle séquentiel ; les séances vues par la montre sont proposées, jamais validées en silence |
| Sommeil | Deux objectifs distincts : la durée compte pour le jour du réveil, l'heure d'endormissement pour la journée qui se termine, même passé minuit |
| Temps d'écran | Mode « actif » : bannière et compte à rebours quand une application suivie est ouverte ; pas de blocage |
| Notifications, ludification | Tranchées par l'orchestrateur après recherche (sections 5 et 6) |
| Widgets | « Aujourd'hui » 4×2 et « Verre d'eau » 2×1 |
| Identité | Fond crème, vert pousse, corail, formes rondes, Nunito, thèmes clair et sombre |
| Langue | Français, tutoiement ; la mascotte parle à la première personne |
| Livraison | APK de debug installé en ADB, identifiant `fr.saime.app`, dépôt git local |

## 2. Les sept objectifs

Chaque objectif a un identifiant stable (`GoalId`), une cible réglable, une couleur et une icône.
Un objectif désactivé disparaît de l'écran et ne compte plus dans la journée.

| `GoalId` | Nom affiché | Cible par défaut | Source | Saisie rapide |
|---|---|---|---|---|
| `STEPS` | Pas | 10 000 pas | Health Connect (Mi Fitness) | aucune |
| `SCREEN_TIME` | Temps d'écran | Instagram 15 min au plus ; autres applications au choix | Données d'utilisation Android | aucune |
| `READING` | Lecture | ≥ 1 chapitre | Manuelle | +1 chapitre |
| `SPORT` | Sport | Cycle cardio → renfo → repos | Manuelle, suggestions de la montre | Séance faite |
| `SLEEP_DURATION` | Sommeil | ≥ 7 h 30 | Health Connect, correction manuelle | aucune |
| `BEDTIME` | Coucher | Endormi avant 23 h 00 (tolérance 15 min) | Health Connect, correction manuelle | aucune |
| `WATER` | Hydratation | 2 L, par verres de 25 cL | Manuelle | +1 verre |

### 2.1 États d'un objectif dans la journée

- `PENDING` : pas encore atteint.
- `MET` : atteint.
- `ON_TRACK` : propre au temps d'écran, « sous la limite pour l'instant ». Il compte comme atteint
  pendant la journée et devient `MET` à la clôture (section 3).
- `MISSED` : raté. Immédiat pour le temps d'écran (limite dépassée) et le sommeil (la nuit mesurée est finie, une
  sieste ne la rattrape pas) ; pour les autres, c'est ce que deviennent `PENDING` et `UNKNOWN` à la clôture de la
  journée. Une nuit sous la cible s'affiche « Nuit trop courte » plutôt que « Raté ».
- `UNKNOWN` : donnée automatique pas encore reçue (par exemple la nuit pas encore synchronisée).
  Compte comme non atteint tant que la donnée manque.

Le **coucher** suit son propre calendrier, parce qu'il ne se connaît que le lendemain : `PENDING` toute la journée (« à
venir ce soir »), jamais raté d'avance ; `UNKNOWN` après minuit, tant que la nuit n'est pas reçue, même si la journée est
clôturée ; puis `MET` ou `MISSED` (§3.3).

### 2.2 Règles par objectif

**Pas.** Total du jour lu dans Health Connect. L'écran montre l'heure de la dernière donnée reçue.
Pas de repli sur le capteur du téléphone.

**Temps d'écran.** Une limite en minutes par application suivie (Instagram 15 min par défaut ; l'utilisateur
ajoute d'autres applications installées, de 5 min à 4 h chacune). L'objectif est `ON_TRACK` tant qu'aucune
application n'a dépassé sa limite, `MISSED` dès qu'une seule la dépasse ; 15 min pile sont encore permises.
La valeur affichée est celle de l'application la plus proche de sa limite, en proportion. Sans application
suivie, l'objectif ne compte pas.

**Lecture.** Compteur de chapitres du jour. Un titre de livre en cours, facultatif, est rappelé sur la carte.

**Sport.** Le cycle est une liste ordonnée d'étapes (`CARDIO`, `STRENGTH`, `REST`), modifiable.
- L'étape due est celle à la position courante du cycle.
- Étape `REST` : l'objectif est `MET` d'office. Une séance faite ce jour-là est un bonus, sans effet sur le cycle.
- Étape de séance : l'objectif est `MET` dès qu'une séance est enregistrée ce jour-là, quel que soit son type.
- À la clôture de la journée, la position avance si l'étape était `REST`, ou si une séance du type dû a été
  faite. Sinon elle ne bouge pas : la séance reste due le lendemain. Elle ne bouge pas non plus un jour de pause,
  ou si l'objectif est désactivé.
- Une séance d'au moins 10 min lue dans Health Connect crée une **suggestion** (« Course, 32 min. Valider le
  cardio ? ») que l'utilisateur accepte ou écarte en un tap. Acceptée, elle remplace la séance du même type déjà
  notée à la main ce jour-là.

**Sommeil et coucher.** Une même nuit, du soir de J au matin de J+1, compte pour deux journées :
- sa **durée** compte pour **J+1**, le jour du réveil ;
- son **heure d'endormissement** compte pour **J**, la journée qui se termine, avant comme après minuit.

Exemple : une nuit de 2 h 45 à 8 h 20 le 25 décembre donne 5 h 35 de sommeil au 25, et un coucher à 2 h 45 au 24, raté si
le coucher visé est 23 h.

La durée est le temps endormi de la nuit principale, sans les éveils ; deux sessions séparées d'une heure au plus forment
une même nuit, et les siestes ne comptent pas. Le coucher est l'heure de début de cette nuit ; il est réussi jusqu'à
l'heure cible plus la tolérance. La comparaison porte sur la soirée, de midi à midi, et non sur l'heure d'horloge : 0 h 10
vient après 23 h 15, et 23 h 40 est à l'heure pour une cible de 0 h 30. Une nuit de changement d'heure se juge à l'heure
lue sur l'horloge.

L'utilisateur peut saisir ou corriger l'heure du coucher et celle du réveil : la durée est alors tout l'écart entre les
deux. Une saisie manuelle l'emporte sur la donnée automatique.

Cas limites :
- le premier jour, la nuit d'avant donne sa durée ; son coucher n'a pas de journée et ne compte pas ;
- nuit blanche : sans nuit, le coucher est raté à la clôture du lendemain ;
- plusieurs nuits le même jour : seule la principale compte, pour la durée comme pour le coucher ;
- le coucher se juge avec les réglages de sa journée : le désactiver ou changer l'heure visée le lendemain n'y touche pas ;
- une journée en pause ne compte pas pour la série, mais son coucher à l'heure rapporte son XP.

**Hydratation.** Chaque tap ajoute un verre (25 cL, réglable de 10 à 100 cL). Le dernier verre peut être annulé.

### 2.3 Corrections

Les saisies manuelles d'aujourd'hui et d'hier sont modifiables. Les jours plus anciens sont en lecture seule.
Les données automatiques d'hier sont relues à chaque rafraîchissement (une synchro tardive de la montre
peut encore valider la veille).

Le coucher d'hier est celui de la nuit qui vient de finir : il se corrige aujourd'hui. Corriger la nuit d'avant change
sa durée, qui compte pour hier, mais pas son coucher, qui compte pour avant-hier. De même, une nuit reçue deux jours plus
tard donne encore sa durée, plus son coucher.

## 3. La journée et la série

La journée va de minuit à minuit. Elle se **clôture** au premier rafraîchissement après minuit.

- **Journée validée** : nombre d'objectifs atteints (`MET` ou `ON_TRACK`) ≥ seuil. Seuil par défaut 5,
  réglable, plafonné au nombre d'objectifs actifs. Le dernier objectif actif ne se désactive pas.
- **Journée parfaite** : tous les objectifs actifs atteints.

### 3.1 Série globale

La série est recalculée à partir de l'historique des journées, jamais incrémentée à la main : une donnée
tardive ou une correction rejoue le calcul.

Résultat d'une journée clôturée :

| Résultat | Effet sur la série |
|---|---|
| `PERFECT`, `VALIDATED` | +1 |
| `FROZEN` | un gel a été consommé ; la série est conservée sans avancer |
| `REPAIRED` | journée ratée rattrapée par une réparation ; conservée sans avancer |
| `PAUSED` | mode pause actif ; conservée sans avancer |
| `MISSED` | la série retombe à 0 |

La journée en cours ne casse jamais la série : on affiche la série acquise jusqu'à hier, plus 1 si
aujourd'hui est déjà validée. Tant qu'elle ne l'est pas, et hors pause, une série d'au moins 1 est « en danger ».
Avant minuit, le coucher du soir compte parmi les objectifs encore possibles.
Une journée validée grâce au temps d'écran « sous la limite » peut encore se perdre avant minuit : la série, le gel
gagné et la réparation suivent.

**Gels.** Deux en stock au maximum. Un offert au départ. Un gagné chaque fois que la série atteint un
multiple de 7, s'il reste de la place. Consommé automatiquement sur une journée ratée si la série valait au moins 1.

**Réparation.** Après une rupture sans gel, si l'une des deux journées suivantes (hors pause) atteint le seuil + 1
(6 sur 7 par défaut, ou tous les objectifs actifs si le seuil les demande déjà), la série est rétablie à sa valeur
d'avant et les journées ratées deviennent `REPAIRED`. La journée qui répare avance aussi la série. Une seule
réparation par période de 30 jours.

**Retour gagnant.** Le lendemain d'une journée ratée, l'XP gagné est doublé, même si la journée ratée est ensuite
réparée : réparer ne fait jamais baisser l'XP.

**Mode pause.** Activable dans les réglages (maladie, voyage). Les journées en pause ne comptent pas pour la
série et n'envoient aucun rappel ; ce qui y est atteint rapporte quand même son XP.

### 3.2 Séries par objectif

Nombre de jours consécutifs où l'objectif est atteint. Pas de gel ni de réparation ; un jour en pause ou sans
l'objectif est ignoré, comme un coucher pas encore connu. Elles sont toujours
affichées à côté du record et du taux de réussite sur les 30 jours d'avant aujourd'hui, pour qu'une rupture ne
montre jamais un zéro tout seul. Un objectif déjà raté dans la journée montre son record, plus sa série.

### 3.3 Le coucher de la veille

À minuit, la journée J est clôturée sans son coucher. Son verdict est **provisoire** jusqu'à ce que la nuit soit reçue ou
saisie, et au plus tard jusqu'à la clôture de J+1 : sans nuit, le coucher de J est alors raté.

- **Le coucher peut encore valider J** (il manque exactement un objectif) : le verdict **attend**. J n'est ni validée ni
  ratée, la série reste à sa valeur d'avant J, aucun gel n'est consommé, aucune perte n'est annoncée, et le « retour
  gagnant » de J+1 n'est pas compté. Si J+1 est validée entre-temps, son XP compte tout de suite, mais la série, le gel et
  la célébration de J+1 attendent le verdict de J : ils en dépendent.
- **J est déjà validée** : elle l'est pour de bon, et avance la série dès la veille au soir. Seule la journée parfaite
  attend, sans qu'aucun coffre soit annoncé comme refusé.
- **Il manque deux objectifs ou plus** : le coucher n'y changerait rien. J est ratée, gelée ou perdue dès minuit.

Quand la nuit arrive, le calcul est rejoué : J devient validée, parfaite ou ratée, avec sa série, son XP, son coffre et sa
célébration, une seule fois. L'XP ne peut qu'augmenter pendant l'attente. La journée parfaite ne se confirme donc jamais
avant le lendemain matin quand l'objectif coucher est actif.

**Historique d'avant ce changement.** Jusqu'à la version 0.2.0, le coucher comptait pour le jour du réveil. Au premier
rafraîchissement qui suit la mise à jour (ou l'import d'un ancien export), chaque journée clôturée est rejugée avec le
coucher de la nuit suivante : une journée passée peut devenir validée, parfaite ou ratée, et la série est rejouée. Ce qui
était acquis reste : les badges et les coffres sont gardés, et un bonus d'XP ou un gel compense exactement ce que le rejeu
retirerait. Rien n'est annoncé pour ces journées, sauf un coffre ou un badge gagné.

## 4. XP, niveaux, coffres, badges

**XP d'une journée**, recalculé avec elle :
- 10 XP par objectif atteint ;
- 5 XP pour un objectif raté mais à moitié fait (au moins 50 % de la cible ; pour le temps d'écran,
  moins du double de la limite ; jamais pour le coucher) ;
- +20 XP quand la journée est validée, +30 XP de plus quand elle est parfaite ;
- le tout doublé un jour de « retour gagnant ».

L'XP du temps d'écran et l'XP partiel ne sont comptés qu'à la clôture. Les bonus +20 et +30 attendent aussi la
clôture s'ils ne tiennent que grâce au temps d'écran. L'XP du coucher arrive avec la nuit, le lendemain, et compte pour la
journée qui s'est terminée. L'XP ne baisse jamais par punition.

**Bonus ponctuels** : 20 XP à la fin de l'accueil (« graine plantée », pour ne pas démarrer à zéro),
contenu des coffres.

**Niveaux.** XP nécessaire pour passer du niveau n au niveau n+1 : `arrondi(100 × n^1,5)`.
L'écran montre toujours « plus que X XP ». Le niveau donne le stade de la plante :

| Niveaux | Stade | Son cœur |
|---|---|---|
| 1 | Graine | une feuille |
| 2–3 | Germe | une feuille |
| 4–6 | Pousse | une feuille |
| 7–10 | Plantule | une fleur rose |
| 11–15 | Arbuste | tout le feuillage |
| 16–24 | Jeune arbre | tout le feuillage, porté par un tronc |
| 25 et plus | Arbre fruitier | le feuillage et ses cinq fruits |

**Coffre.** Une journée parfaite donne un coffre, disponible le lendemain (la journée n'est
confirmée parfaite qu'à minuit, ou à la réception de la nuit si l'objectif coucher est actif). Contenu tiré d'un hasard
reproductible (graine = la date) :
70 % 10 à 30 XP, 20 % 31 à 50 XP, 10 % un gel (50 XP si le stock est plein).

**Badges.**

| Badge | Condition |
|---|---|
| Première pousse, Une semaine, Deux semaines, Un mois, Cinquante jours, Cent jours, Un an | Série globale de 3, 7, 14, 30, 50, 100, 365 jours |
| Journée parfaite | Première journée où tous les objectifs actifs sont atteints |
| Semaine en or | 7 journées validées du lundi au dimanche |
| Phénix | Série réparée, ou série de 3 jours reconstruite après une rupture |
| Bien hydraté | Hydratation atteinte 7 jours d'affilée |
| Marcheur | 70 000 pas sur 7 jours glissants |
| Lecteur, Rat de bibliothèque | 10 puis 50 chapitres lus au total |
| Couche-tôt | 5 couchers à l'heure |
| Marmotte | 7 nuits d'au moins 7 h 30, quelle que soit la cible réglée |
| Détox | Temps d'écran respecté 7 jours d'affilée |
| Athlète | 10 cycles de sport terminés ; un cycle sans aucune séance ne compte pas |

Un badge obtenu ne se reprend pas : le temps d'écran du jour n'aide donc à en gagner un qu'à la clôture.

## 5. La mascotte

La mascotte est le logo vivant : une graine d'où sort une pousse dont la feuille a la forme d'un cœur.
Elle grandit avec le niveau (sept stades) et change d'humeur avec la journée. Son cœur grandit avec elle : une feuille,
puis une fleur, puis le feuillage entier et enfin des fruits (§4). Il penche quand elle dort et s'élargit quand elle est
radieuse ; fanée, il s'affaisse, perd ses couleurs et, à partir de la plantule, un pétale, une feuille ou un fruit tombe.
Elle ne meurt jamais et ne rétrécit jamais.

| Humeur | Quand |
|---|---|
| `ASLEEP` | Pendant les heures de silence |
| `NEUTRAL` | Début de journée, peu d'objectifs atteints |
| `HAPPY` | Au moins la moitié du seuil atteinte |
| `RADIANT` | Journée validée ; un halo l'entoure en plus si elle est parfaite |
| `WILTING` | Après 18 h, journée non validée et série en danger ; ou lendemain d'une série perdue, jusqu'au premier objectif atteint |

En mode pause, elle se repose : ses répliques ne réclament rien, elle ne fane pas et n'est jamais radieuse.

Elle parle dans une bulle sur l'écran Aujourd'hui et signe les notifications. Ses répliques suivent [ton.md](ton.md).

- **Situation.** Elle parle de ce qui compte à cet instant : nuit, pause, matin, démarrage lent, mi-chemin, presque
  validée, validée, parfaite, série en danger, série perdue hier, coffre à ouvrir, retour gagnant, seuil hors d'atteinte.
- **Une nouvelle réplique à chaque retour sur l'écran** : ouverture de l'application, retour d'un autre onglet ou d'une
  autre page, geste de rafraîchissement. Pendant qu'on regarde l'écran, elle ne change que si la situation change ; un
  objectif gagné met seulement ses chiffres à jour.
- **Aucune répétition** : toutes les répliques possibles d'une situation passent, dans un ordre mélangé, avant qu'une ne
  revienne, et jamais deux fois la même de suite. Le tour continue d'un jour à l'autre et après une fermeture.
- **Des faits** : elle peut citer l'heure, le jour, les pas, l'objectif le plus avancé ou déjà réussi. Une réplique dont
  la valeur manque n'est pas proposée.

## 6. Notifications

Principes tirés de la recherche : peu de notifications, déclenchées par l'état réel et non par l'horloge
seule, textes variés, jamais de rappel pour un objectif déjà atteint, retrait quand elles sont ignorées.

### 6.1 Budget et silence

- Trois intensités : Douce (2 par jour), Standard (4, par défaut), Intense (6). Un jour où la série est
  en danger, une de plus.
- Silence de 22 h 30 à l'heure de lever (7 h 30 par défaut).
- La notification permanente et les alertes de temps d'écran en direct ne comptent pas dans le budget, et ne
  suivent pas les heures de silence.
- Quand le budget est serré, priorité : série en danger > coucher > bilan du dimanche > brief du matin > rappels
  d'habitude > retard. Une place est gardée pour chaque rappel plus prioritaire encore à venir : en Standard, les
  rappels de retard ne partent donc que si une place se libère.
- 15 min au moins entre deux rappels, sauf pour le coucher.
- Aucun rappel avant la fin de l'accueil, ni en mode pause.

### 6.2 Déclencheurs

| Type | Moment | Condition | Boutons |
|---|---|---|---|
| `MORNING_BRIEF` | Premier déverrouillage après l'heure de lever (au plus tard 45 min après) | Toujours : nuit passée, séance du jour, série, coffre à ouvrir | — |
| `ANCHOR_READING` | 30 min avant l'heure habituelle de lecture (médiane sur 7 jours, 21 h 15 par défaut) | Lecture non atteinte | Chapitre lu |
| `ANCHOR_SPORT` | 30 min avant l'heure habituelle de sport (18 h 00 par défaut) | Séance due et non faite | Séance faite |
| `BEHIND_WATER` | 15 h 00 | Eau < 50 % | +1 verre |
| `BEHIND_STEPS` | 17 h 00 | Pas < 50 % (seulement si `BEHIND_WATER` n'est pas parti) | — |
| `STREAK_SAVER` | 21 h 00 | Journée non validée mais encore validable, ou perdue mais couverte par un gel ; cite le chemin le plus court (« 2 verres d'eau + 1 chapitre, et la journée est validée »), coucher du soir compris (« 1 coucher avant 23 h 15 ») | Jusqu'à 3, selon le chemin |
| `WIND_DOWN` | 45 min avant l'heure de coucher visée | Objectif coucher actif ; il s'agit du coucher de la journée en cours | — |
| `WEEKLY_RECAP` | Dimanche 19 h 00 | Toujours | — |
| `FAREWELL` | 45 min après l'heure de lever | Après 7 jours sans interaction (6.4) | — |
| `FRESH_START` | Lundi 9 h 00 | Après un retrait complet (6.4) | — |

L'eau, les pas, la série, le bilan et le nouveau départ bougent de ±10 min d'un jour à l'autre. L'heure habituelle
demande au moins 3 jours d'historique, sinon c'est celle par défaut. `STREAK_SAVER` et `WIND_DOWN` sont avancés juste
avant le silence s'ils y tombent de peu. Dans le chemin le plus court, le coucher vient après les gestes de 25 min au plus,
qui se notent tout de suite, et avant une séance ; passé l'heure limite, il n'est plus proposé. `FAREWELL` est le seul type qui ne se coupe pas dans les réglages.

### 6.3 Textes

- Écrits selon [ton.md](ton.md) : le titre dit de quoi il s'agit, le texte donne le chiffre et ce qu'il reste à faire.
  Un test (`ToneTest`) refuse les tournures que ce guide interdit.
- Au moins 8 variantes par type, réparties en trois tons : encourageant (matin), insistant (après-midi), et un ton
  qui rappelle la série en jeu, sans reproche (réservé à `STREAK_SAVER`, d'autant plus que la série est longue).
- Choix pondéré : les variantes qui ont fait agir dans les 2 heures montent, une variante récemment
  utilisée descend (demi-vie 15 jours).
- Tutoiement, sur la journée de l'utilisateur et non sur la mascotte : « Série de 6 jours : il manque 1 chapitre avant
  minuit. »

### 6.4 Retrait

- 3 jours sans aucune interaction (application ou notification ouverte, geste sur un widget) : une seule
  notification par jour, `STREAK_SAVER`.
- 7 jours : « J'arrête les rappels. Ils n'ont pas l'air de marcher. », puis silence jusqu'au
  `FRESH_START` du lundi, qui revient chaque semaine tant que l'utilisateur ne revient pas.
- Toute interaction remet le compteur à zéro, la fin d'une pause aussi.

### 6.5 Temps d'écran en direct

Un service de premier plan surveille l'application au premier plan quand l'écran est allumé. Sa
notification permanente, silencieuse, résume la journée : « Aujourd'hui 3/7 » en titre,
« 💧 1,25 L / 2 L · 👟 6 200 » dessous.

Quand une application suivie est ouverte :
- la notification devient un compte à rebours (« Instagram : 6 min restantes ») ;
- alerte aux deux tiers de la limite (« plus que 5 min ») ;
- alerte à la limite (« Limite atteinte. Objectif raté. Tu peux encore valider la journée à 5/7. ») ;
- puis une relance toutes les 5 min passées dans l'application, trois au maximum.

Chaque alerte part une fois par jour et par limite, et disparaît quand on quitte l'application.

## 7. Écrans

Navigation par trois onglets : **Aujourd'hui**, **Parcours**, **Réglages**.

**Aujourd'hui.** En-tête : flamme et série, gels, niveau et barre d'XP. Mascotte et bulle. Jauge de
journée (« 3/5 pour valider »), remplacée par une carte en mode pause. Une carte par objectif actif : anneau de
progression, valeur, cible, série de l'objectif, bouton d'action rapide. Selon le jour, une carte en plus : coffre à
ouvrir, séance vue par la montre, plan de la semaine. Un tap sur une carte ouvre le détail de l'objectif. Sous la bulle, le
bouton du minuteur Pomodoro : son nom au repos, le segment et son temps restant sinon.

La carte *Coucher* parle de ce soir : « Coucher visé : 23 h 00 », puce « Ce soir ». Une ligne en dessous donne le résultat
d'hier, celui de la nuit qui vient de finir : « Hier : 2 h 45, raté », ou « Hier : en attente de la nuit » tant qu'elle n'est
pas reçue. Le coucher ne passe donc jamais dans « Atteints » le jour même.

**Pomodoro.** Le minuteur (§10), ouvert d'un appui depuis Aujourd'hui, sans la barre d'onglets.
- *Avant de démarrer* : durée du focus, focus terminés aujourd'hui, durées du cycle avec un accès aux réglages, bouton
  « Démarrer le focus ».
- *Focus* : plein écran, sombre dans les deux thèmes, écran maintenu allumé. Une tige fait le tour de l'anneau autour du temps
  restant. Rang du focus, heure de fin, *suspendre*, *passer*, *arrêter* ; ces deux derniers se confirment dans la page.
- *Pause courte ou longue* : page ordinaire, où la mascotte dort dans l'anneau. Les barres reviennent et l'écran peut
  s'éteindre.
- *Suivant à démarrer* : la même page dit ce qui vient de finir et propose la suite.

Revenir en arrière n'arrête rien. Les célébrations attendent que l'on quitte la page.

**Détail d'un objectif.** Saisie complète du jour (et d'hier), courbe des 7 et 30 derniers jours, série,
record, taux de réussite sur 30 jours. Particularités : suggestions de la montre et étape due (sport),
saisie manuelle des heures (sommeil, coucher), liste des applications et de leur temps (temps d'écran),
livre en cours (lecture), heure de dernière synchro (pas).

Une ligne dit à quel jour la nuit est comptée. *Sommeil* se lit par jour de réveil. *Coucher* se lit par soirée : on choisit
« Ce soir » ou « Hier soir », la courbe écrit « Jeudi 24 décembre au soir ». La soirée d'aujourd'hui est à venir et ne se
saisit pas ; celle d'hier attend sa nuit, puis se corrige. On saisit toujours une nuit entière, et l'écran nomme les deux
journées : « La durée compte pour vendredi, jour du réveil. Le coucher compte pour jeudi, même après minuit. »

**Parcours.** Niveau, stade de la plante et XP ; calendrier du mois coloré par résultat de journée ;
série en cours, record, gels, engagement ; séries par objectif ; badges ; bilans hebdomadaires. Tant que le coucher d'hier
peut changer le résultat de la journée, elle est « En attente de la nuit », cerclée de jaune, jamais ratée.

**Réglages.** Objectifs (activation, cibles, seuil de validation), cycle de sport, applications suivies,
notifications (intensité, heures de silence), rythme (lever, coucher visé), Pomodoro, mode pause, état des
autorisations et des sources, export / import, à propos.

**Accueil au premier lancement.** Bienvenue et prénom → objectifs et cibles → rythme (lever, coucher) →
engagement (« Je m'engage » sur une série de 7, 14 ou 30 jours, ou « Pas maintenant ») → autorisations
(notifications, Health Connect, accès aux statistiques d'usage ; les alarmes exactes sont accordées d'office) →
réglages HyperOS (batterie sans restriction, puis démarrage automatique) → activation de la synchro Health Connect
dans Mi Fitness → proposition d'ajouter le widget → « C'est prêt », +20 XP.

**Célébrations.** Retour immédiat à chaque action (animation, vibration). Un objectif atteint s'annonce dans un
bandeau. Plein écran pour : journée validée (la flamme prend +1), journée parfaite, coffre, passage de niveau, badge,
palier de série, série réparée, gel gagné, gel consommé, et lendemain d'une série perdue (sans reproche). Ce que la nuit
fait gagner le matin est daté d'hier : objectif, journée et coffre. Il ne se mélange pas à ce qui est atteint aujourd'hui.

**Bilan hebdomadaire.** Dimanche soir : semaine comparée à la précédente pour chaque objectif, objectif
le plus faible, et un plan « si… alors… » à choisir pour la semaine suivante, rappelé le lundi sur Aujourd'hui. Le coucher du
dimanche n'arrive que lundi matin : dimanche soir, il ne compte ni pour ni contre, et le bilan se complète le lendemain. D'ici
là, le bilan dit que ses chiffres peuvent changer.

## 8. Widgets

**Aujourd'hui (4×2).** À gauche, sur un fond qui suit l'humeur de la mascotte : la série, le cercle de la journée et les six
jours passés. À droite : trois boutons, puis les quatre mesures automatiques avec leur barre. Un tap ailleurs ouvre
l'application.

- **Le cercle** entoure la mascotte. Il a un morceau par objectif à atteindre pour valider : jaune pendant la journée, corail
  et fermé quand elle est validée, gris en pause. L'étiquette dit « Encore 2 » (en corail après 18 h s'il y a une série à
  perdre), « Validée », « Parfaite », « Hors de portée » ou « En pause ».
- **Les jours passés** ont leur initiale sur une pastille jaune s'ils sont validés, parfaits ou réparés ; un flocon pour un
  gel, une croix pour un jour raté, deux barres pour une pause ; une pastille éteinte avant le premier jour suivi.
- **Les boutons**, de haut en bas : la séance du jour, les chapitres lus, l'eau, dont la tuile se remplit. Un objectif atteint
  prend toute sa couleur. On peut toujours ajouter un chapitre ou un verre ; la séance faite ou le jour de repos ne
  s'appuient pas.
- **Une mesure** ratée ou pas encore reçue est grise. Celle du coucher montre ce soir : l'heure visée en gris, barre vide. Avec
  cet objectif, l'étiquette dit donc au mieux « Validée » le jour même. « Accès » avec un point d'exclamation : l'autorisation manque.

Sa hauteur se règle de une à trois cases. En 4×1, les mesures et les jours passés disparaissent ; le point d'exclamation d'un
accès manquant passe devant l'étiquette.

**Verre d'eau (2×1).** Jauge du jour et gros bouton « +25 cL ». Sa largeur se règle.

Les deux se mettent à jour après chaque action, chaque synchro et au changement de jour.

## 9. Identité visuelle

| Rôle | Clair | Sombre |
|---|---|---|
| Fond | `#FFF8EC` | `#14201A` |
| Surface | `#FFFFFF` | `#1E2E25` |
| Texte | `#2B3A2E` | `#F1EFE6` |
| Vert pousse (principal) | `#4CAF6A` | `#62C47F` |
| Vert profond (tranche des boutons) | `#2E8B4E` | `#3B9A5B` |
| Corail (cœur, accents, alerte) | `#FF6B5E` | `#FF8377` |
| Soleil (série, XP, pauses du minuteur) | `#FFC53D` | `#FFD166` |
| Contour doux | `#E8E2D5` | `#2F4337` |

Couleur par objectif : Pas `#4CAF6A`, Temps d'écran `#FF6B5E`, Lecture `#F2A541`, Sport `#FF8A3D`,
Sommeil `#7B6CF6`, Coucher `#5567D8`, Hydratation `#4DB6F5`.

S'y ajoutent un texte secondaire (`#5A665B` clair, `#A9B5A8` sombre) et une encre foncée (`#14201A`) pour les textes
posés sur une couleur vive : le blanc y serait illisible.

La vue de focus a sa palette, la même dans les deux thèmes : fond `#060A08`, textes et verts moins lumineux que ceux du thème
sombre. L'écran y reste allumé longtemps : elle éclaire peu, et toute l'image se décale de quelques points chaque minute pour
ne pas marquer un écran OLED.

Typographie Nunito (embarquée) ; les widgets, eux, n'ont que la police du système. Cartes à coins de 20 dp, boutons
de 16 dp avec une tranche de 4 dp qui s'écrase à l'appui, anneaux épais à bouts ronds. Animations à ressort,
courtes ; vibration à chaque validation. Respect du réglage système « réduire les animations ».

## 10. Minuteur Pomodoro

Demandé par l'utilisateur le 25 décembre 2026. Un **focus**, une **pause courte**, et une **pause longue** à la place de la
courte tous les N focus : c'est un cycle.

**Ce n'est pas un objectif.** Il ne rapporte pas d'XP et ne compte ni dans la journée, ni dans la série. Les focus sont
notés dans un journal, pour afficher « 3 focus aujourd'hui » et pouvoir en faire un objectif plus tard.

| Réglage | Défaut | Bornes |
|---|---|---|
| Focus | 25 min | 5 à 90, de 5 en 5 |
| Pause courte | 5 min | 1 à 30, de 1 en 1 |
| Pause longue | 15 min | 5 à 60, de 5 en 5 |
| Pause longue tous les | 4 focus | 2 à 8 |
| Enchaîner la pause après un focus | oui | |
| Enchaîner le focus après une pause | non | |
| Son de fin, vibration de fin | oui | |
| Garder l'écran allumé pendant le focus | oui | |

**Gestes**
- *Démarrer* : commence un cycle, ou le segment qui attend.
- *Suspendre*, *reprendre* : le temps restant est gardé, aussi longtemps qu'il faut. Vaut pour un focus comme pour une pause.
- *Passer* : commence tout de suite le segment suivant, même s'il ne s'enchaîne pas seul. Un focus passé est abandonné, mais
  garde sa place dans le cycle.
- *Arrêter* : abandonne le focus en cours et le cycle. Le prochain départ est un premier focus.

**À la fin d'un segment**, le suivant s'enchaîne ou attend un geste, selon les réglages. Il n'y a pas de délai d'attente.

**Écran allumé** seulement pendant un focus qui tourne, page du minuteur à l'écran. Suspendu, en pause courte ou longue, ou
ailleurs dans le téléphone, il s'éteint comme d'habitude.

**Notifications.** Elles répondent à un geste de l'utilisateur : ni le budget, ni les heures de silence, ni l'intensité des
rappels ne s'y appliquent, et elles n'entrent pas dans leur journal.
- *En cours* : segment, compte à rebours, heure de fin, bouton « Suspendre » ou « Reprendre ». Silencieuse.
- *Fin d'un segment* : ce qui est fini et ce qui suit, avec un bouton pour le démarrer s'il attend. Son et vibration se règlent
  séparément. Une fin vieille de plus de 30 minutes ne s'annonce plus.

**Journal.** Chaque focus y entre quand il finit ou qu'il est abandonné : jour, heure de début, durée prévue, durée faite
(suspensions déduites), terminé ou abandonné. Seuls les focus terminés se comptent. Les pauses n'y sont pas.

**Cas limites**
- Un focus compte pour le jour où il a commencé, dans le fuseau d'alors.
- L'application tuée ou le téléphone éteint n'arrêtent pas le minuteur : les fins passées sont rattrapées, chacune à son
  heure. Tout enchaîné, le rattrapage s'arrête au plus tard à la fin d'un cycle, si le focus suivant serait lui aussi déjà
  fini : une nuit téléphone éteint ne doit pas donner quinze focus que personne n'a faits.
- Un réglage changé s'applique au segment suivant. Celui qui tourne ou qui est suspendu garde sa durée. Un segment qui attend
  n'a pas commencé : il prend le nouveau réglage. Un cycle raccourci finit avec le focus en cours.
- Changer de fuseau ou passer à l'heure d'été ne touche pas au temps restant. Heure du téléphone avancée à la main : le temps
  est considéré comme passé. Reculée : le segment ne dure jamais plus que sa durée prévue à partir de maintenant.

## 11. Hors périmètre de la V1

Blocage des applications, jardin à visiter, accessoires de mascotte, social et ligues, création libre
d'objectifs, repas, poids, humeur, programme sportif détaillé, synchro entre appareils, Play Store.
