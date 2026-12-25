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
| Sommeil | Deux objectifs distincts (durée, heure de coucher) ; la nuit compte pour le jour du réveil |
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
| `SCREEN_TIME` | Temps d'écran | Instagram < 15 min ; autres applications au choix | Statistiques d'usage Android | aucune |
| `READING` | Lecture | ≥ 1 chapitre | Manuelle | +1 chapitre |
| `SPORT` | Sport | Cycle cardio → renfo → repos | Manuelle, suggestions de la montre | Séance faite |
| `SLEEP_DURATION` | Sommeil | ≥ 7 h 30 | Health Connect, correction manuelle | aucune |
| `BEDTIME` | Coucher | Endormi avant 23 h 00 (tolérance 15 min) | Health Connect, correction manuelle | aucune |
| `WATER` | Hydratation | 2 L, par verres de 25 cL | Manuelle | +1 verre |

### 2.1 États d'un objectif dans la journée

- `PENDING` : pas encore atteint.
- `MET` : atteint.
- `ON_TRACK` : propre au temps d'écran, « sous la limite pour l'instant ». Il compte comme atteint
  pendant la journée et devient `MET` à minuit.
- `MISSED` : raté. Immédiat pour le temps d'écran (limite dépassée), le coucher et le sommeil (la nuit
  mesurée est finie, une sieste ne la rattrape pas) ; pour les autres, c'est ce que devient `PENDING` à la
  clôture de la journée. Une nuit sous la cible s'affiche « Nuit trop courte » plutôt que « Raté ».
- `UNKNOWN` : donnée automatique pas encore reçue (par exemple la nuit pas encore synchronisée).
  Compte comme non atteint tant que la donnée manque.

### 2.2 Règles par objectif

**Pas.** Total du jour lu dans Health Connect. L'écran montre l'heure de la dernière donnée reçue.
Pas de repli sur le capteur du téléphone.

**Temps d'écran.** Une limite en minutes par application suivie (Instagram 15 min par défaut ; l'utilisateur
ajoute d'autres applications installées). L'objectif est `ON_TRACK` tant que toutes les applications
sont sous leur limite, `MISSED` dès qu'une seule la dépasse. La valeur affichée est celle de
l'application la plus proche de sa limite.

**Lecture.** Compteur de chapitres du jour. Un titre de livre en cours, facultatif, est rappelé sur la carte.

**Sport.** Le cycle est une liste ordonnée d'étapes (`CARDIO`, `STRENGTH`, `REST`), modifiable.
- L'étape due est celle à la position courante du cycle.
- Étape `REST` : l'objectif est `MET` d'office. Une séance faite ce jour-là est un bonus, sans effet sur le cycle.
- Étape de séance : l'objectif est `MET` dès qu'une séance est enregistrée ce jour-là, quel que soit son type.
- À la clôture de la journée, la position avance si l'étape était `REST`, ou si une séance du type dû a été
  faite. Sinon elle ne bouge pas : la séance reste due le lendemain.
- Une séance d'exercice lue dans Health Connect crée une **suggestion** (« 32 min de course détectées,
  je valide ton cardio ? ») que l'utilisateur accepte ou écarte en un tap.

**Sommeil et coucher.** La nuit qui se termine le matin du jour J compte pour J. La durée est le temps
endormi total de la session principale. Le coucher est l'heure de début de la session ; il est réussi
jusqu'à l'heure cible plus la tolérance. L'utilisateur peut saisir ou corriger les deux valeurs ; une
saisie manuelle l'emporte sur la donnée automatique.

**Hydratation.** Chaque tap ajoute un verre (25 cL, taille réglable). Le dernier verre peut être annulé.

### 2.3 Corrections

Les saisies manuelles d'aujourd'hui et d'hier sont modifiables. Les jours plus anciens sont en lecture seule.
Les données automatiques d'hier sont relues à chaque rafraîchissement (une synchro tardive de la montre
peut encore valider la veille).

## 3. La journée et la série

La journée va de minuit à minuit. Elle se **clôture** au premier rafraîchissement après minuit.

- **Journée validée** : nombre d'objectifs atteints (`MET` ou `ON_TRACK`) ≥ seuil. Seuil par défaut 5,
  réglable, plafonné au nombre d'objectifs actifs.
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
aujourd'hui est déjà validée. Tant qu'elle ne l'est pas, la série est « en danger ».

**Gels.** Deux en stock au maximum. Un offert au départ. Un gagné chaque fois que la série atteint un
multiple de 7. Consommé automatiquement sur une journée ratée si la série valait au moins 1.

**Réparation.** Après une rupture sans gel, si l'une des deux journées suivantes atteint le seuil + 1
(6 sur 7 par défaut), la série est rétablie à sa valeur d'avant et les journées ratées deviennent
`REPAIRED`. Une seule réparation par période de 30 jours.

**Retour gagnant.** Le lendemain d'une journée ratée, l'XP gagné est doublé.

**Mode pause.** Activable dans les réglages (maladie, voyage). Les journées en pause ne comptent pas.

### 3.2 Séries par objectif

Nombre de jours consécutifs où l'objectif est atteint. Pas de gel ni de réparation. Elles sont toujours
affichées à côté du record et du taux de réussite sur 30 jours, pour qu'une rupture ne montre jamais
un zéro tout seul. Un objectif déjà raté dans la journée montre son record, plus sa série.

## 4. XP, niveaux, coffres, badges

**XP d'une journée**, recalculé avec elle :
- 10 XP par objectif atteint ;
- 5 XP pour un objectif raté mais à moitié fait (au moins 50 % de la cible ; pour le temps d'écran,
  moins du double de la limite) ;
- +20 XP quand la journée est validée, +30 XP de plus quand elle est parfaite ;
- le tout doublé un jour de « retour gagnant ».

L'XP du temps d'écran et l'XP partiel ne sont comptés qu'à la clôture. L'XP ne baisse jamais par punition.

**Bonus ponctuels** : 20 XP à la fin de l'accueil (« graine plantée », pour ne pas démarrer à zéro),
contenu des coffres.

**Niveaux.** XP nécessaire pour passer du niveau n au niveau n+1 : `arrondi(100 × n^1,5)`.
L'écran montre toujours « plus que X XP ». Le niveau donne le stade de la plante :

| Niveaux | Stade |
|---|---|
| 1 | Graine |
| 2–3 | Germe |
| 4–6 | Pousse |
| 7–10 | Plantule |
| 11–15 | Arbuste |
| 16–24 | Jeune arbre |
| 25 et plus | Arbre en fleurs |

**Coffre.** Une journée parfaite donne un coffre, disponible le lendemain matin (la journée n'est
confirmée parfaite qu'à minuit). Contenu tiré d'un hasard reproductible (graine = la date) :
70 % 10 à 30 XP, 20 % 31 à 50 XP, 10 % un gel (50 XP si le stock est plein).

**Badges.**

| Badge | Condition |
|---|---|
| Première pousse, Une semaine, Deux semaines, Un mois, Cinquante, Centenaire, Un an | Série globale de 3, 7, 14, 30, 50, 100, 365 jours |
| Journée parfaite | Première journée 7/7 |
| Semaine en or | 7 journées validées du lundi au dimanche |
| Phénix | Série réparée, ou série de 3 jours reconstruite après une rupture |
| Bien hydraté | Hydratation atteinte 7 jours d'affilée |
| Marcheur | 70 000 pas sur 7 jours glissants |
| Lecteur, Rat de bibliothèque | 10 puis 50 chapitres lus au total |
| Couche-tôt | 5 couchers à l'heure |
| Marmotte | 7 nuits d'au moins 7 h 30 |
| Détox | Temps d'écran respecté 7 jours d'affilée |
| Athlète | 10 cycles de sport terminés |

## 5. La mascotte

La mascotte est le logo vivant : une graine d'où sort une pousse dont la feuille a la forme d'un cœur.
Elle grandit avec le niveau (sept stades) et change d'humeur avec la journée. Elle ne meurt jamais et ne
rétrécit jamais.

| Humeur | Quand |
|---|---|
| `ASLEEP` | Pendant les heures de silence |
| `NEUTRAL` | Début de journée, peu d'objectifs atteints |
| `HAPPY` | Au moins la moitié du seuil atteinte |
| `RADIANT` | Journée validée (encore plus démonstrative si parfaite) |
| `WILTING` | Après 18 h, journée non validée et série en danger ; ou lendemain d'une série perdue |

En mode pause, elle se repose : ses répliques ne réclament rien, elle ne fane pas et n'est jamais radieuse.

Elle parle dans une bulle sur l'écran Aujourd'hui et signe les notifications.

## 6. Notifications

Principes tirés de la recherche : peu de notifications, déclenchées par l'état réel et non par l'horloge
seule, textes variés, jamais de rappel pour un objectif déjà atteint, retrait quand elles sont ignorées.

### 6.1 Budget et silence

- Trois intensités : Douce (2 par jour), Standard (4, par défaut), Intense (6). Un jour où la série est
  en danger, une de plus.
- Silence de 22 h 30 à l'heure de lever (7 h 30 par défaut).
- La notification permanente et les alertes de temps d'écran en direct ne comptent pas dans le budget.
- Quand le budget est serré, priorité : série en danger > coucher > brief du matin > rappels d'habitude >
  retard.

### 6.2 Déclencheurs

| Type | Moment | Condition | Boutons |
|---|---|---|---|
| `MORNING_BRIEF` | Premier déverrouillage après l'heure de lever (au plus tard 45 min après) | Toujours : nuit passée, séance du jour, série, coffre à ouvrir | — |
| `ANCHOR_READING` | 30 min avant l'heure habituelle de lecture (médiane sur 7 jours, 21 h 15 par défaut) | Lecture non atteinte | Chapitre lu |
| `ANCHOR_SPORT` | 30 min avant l'heure habituelle de sport (18 h 00 par défaut) | Séance due et non faite | Séance faite |
| `BEHIND_WATER` | 15 h 00 | Eau < 50 % | +1 verre |
| `BEHIND_STEPS` | 17 h 00 | Pas < 50 % (seulement si `BEHIND_WATER` n'est pas parti) | — |
| `STREAK_SAVER` | 21 h 00 | Journée non validée mais encore validable ; cite le chemin le plus court (« 2 verres + 1 chapitre = série sauvée ») | Jusqu'à 3, selon le chemin |
| `WIND_DOWN` | 45 min avant l'heure de coucher visée | Objectif coucher actif | — |
| `WEEKLY_RECAP` | Dimanche 19 h 00 | Toujours | — |
| `FRESH_START` | Lundi 9 h 00 | Après un retrait complet (6.4) | — |

Les créneaux à heure fixe, sauf `WIND_DOWN`, bougent de ±10 min d'un jour à l'autre.

### 6.3 Textes

- Au moins 8 variantes par type, réparties en trois tons : encourageant (matin), insistant (après-midi),
  culpabilisant (réservé à `STREAK_SAVER`, et d'autant plus que la série est longue).
- Choix pondéré : les variantes qui ont fait agir dans les 2 heures montent, une variante récemment
  utilisée descend (demi-vie 15 jours).
- Première personne : « C'est Saime. Il me manque 2 verres pour finir la journée… »

### 6.4 Retrait

- 3 jours sans aucune interaction (ni notification ouverte, ni application ouverte) : une seule
  notification par jour, `STREAK_SAVER`.
- 7 jours : « Ces rappels n'ont pas l'air de marcher, j'arrête pour l'instant », puis silence jusqu'au
  `FRESH_START` du lundi.
- Toute ouverture de l'application remet le compteur à zéro.

### 6.5 Temps d'écran en direct

Un service de premier plan surveille l'application au premier plan quand l'écran est allumé. Sa
notification permanente, silencieuse, résume la journée : « Aujourd'hui 3/7 · 💧 5/8 · 👟 6 200 ».

Quand une application suivie est ouverte :
- la notification devient un compte à rebours (« Instagram : 6 min restantes ») ;
- alerte aux deux tiers de la limite (« plus que 5 min ») ;
- alerte à la limite (« Limite atteinte. L'objectif est perdu, mais la journée reste gagnable à 5/7 ») ;
- puis une relance toutes les 5 min tant que l'application reste ouverte, trois au maximum.

## 7. Écrans

Navigation par trois onglets : **Aujourd'hui**, **Parcours**, **Réglages**.

**Aujourd'hui.** En-tête : flamme et série, gels, niveau et barre d'XP. Mascotte et bulle. Jauge de
journée (« 3/5 pour valider »), remplacée par une carte en mode pause. Sept cartes d'objectif : anneau de progression, valeur, cible, série de
l'objectif, bouton d'action rapide. Un tap sur une carte ouvre le détail de l'objectif.

**Détail d'un objectif.** Saisie complète du jour (et d'hier), courbe des 7 et 30 derniers jours, série,
record, taux de réussite sur 30 jours. Particularités : suggestions de la montre et étape due (sport),
saisie manuelle des heures (sommeil, coucher), liste des applications et de leur temps (temps d'écran),
livre en cours (lecture), heure de dernière synchro (pas).

**Parcours.** Niveau, stade de la plante et XP ; calendrier du mois coloré par résultat de journée ;
série en cours, record, gels ; séries par objectif ; badges ; bilans hebdomadaires.

**Réglages.** Objectifs (activation, cibles, seuil de validation), cycle de sport, applications suivies,
notifications (intensité, heures de silence), rythme (lever, coucher visé), mode pause, état des
autorisations et des sources, export / import, à propos.

**Accueil au premier lancement.** Bienvenue et prénom → objectifs et cibles → rythme (lever, coucher) →
engagement (« Je m'engage » sur une série de 7, 14 ou 30 jours) → autorisations (notifications,
Health Connect, accès aux statistiques d'usage, alarmes exactes) → réglages HyperOS (démarrage
automatique, batterie sans restriction) → activation de la synchro Health Connect dans Mi Fitness →
proposition d'ajouter le widget → « graine plantée », +20 XP.

**Célébrations.** Retour immédiat à chaque action (animation, vibration). Plein écran pour : journée
validée (la flamme prend +1), journée parfaite, coffre, passage de niveau, badge, palier de série,
série réparée.

**Bilan hebdomadaire.** Dimanche soir : semaine comparée à la précédente pour chaque objectif, objectif
le plus faible, et un plan « si… alors… » à choisir pour la semaine suivante.

## 8. Widgets

**Aujourd'hui (4×2).** Mascotte (humeur du moment), série, « n/7 », un anneau par objectif, et trois
boutons : +1 verre, +1 chapitre, séance faite. Un tap ailleurs ouvre l'application. En mode pause, « En pause »
remplace le compte.

**Verre d'eau (2×1).** Jauge du jour et gros bouton « +25 cL ».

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
| Soleil (série, XP) | `#FFC53D` | `#FFD166` |
| Contour doux | `#E8E2D5` | `#2F4337` |

Couleur par objectif : Pas `#4CAF6A`, Temps d'écran `#FF6B5E`, Lecture `#F2A541`, Sport `#FF8A3D`,
Sommeil `#7B6CF6`, Coucher `#5567D8`, Hydratation `#4DB6F5`.

Typographie Nunito (embarquée). Cartes à coins de 20 dp, boutons de 16 dp avec une tranche de 4 dp qui
s'écrase à l'appui, anneaux épais à bouts ronds. Animations à ressort, courtes ; vibration à chaque
validation. Respect du réglage système « réduire les animations ».

## 10. Hors périmètre de la V1

Blocage des applications, jardin à visiter, accessoires de mascotte, social et ligues, création libre
d'objectifs, repas, poids, humeur, programme sportif détaillé, synchro entre appareils, Play Store.
