# Synchro Mi Fitness → Health Connect

Comment les pas, le sommeil et les séances de la montre arrivent dans Health Connect, où Saime les lit.
Relevé le 25 décembre 2026 sur le Xiaomi 15 Ultra, avec Mi Fitness 3.60.0i et une Xiaomi Smart Band 9 Pro.

Niveaux de preuve, comme dans [plateforme.md](plateforme.md) : **[T]** constaté sur le téléphone,
**[A]** lu dans le code de l'application Mi Fitness 3.60.0i (peut changer à une mise à jour),
**[?]** non vérifié.

Les captures citées sont dans `.recette/SAIME-19/` du dépôt principal (hors git).

## État

- Synchro activée le 25 décembre 2026 à 9 h 16, sans compte à créer ni conditions à accepter [T].
- `WRITE_STEPS`, `WRITE_SLEEP` et `WRITE_EXERCISE` sont accordées à Mi Fitness. Les autres types
  (distance, calories, dénivelé, vitesse, parcours, constantes) sont volontairement refusés : Saime n'en
  a pas besoin [T].
- **Aucune mesure n'est encore arrivée dans Health Connect** (25 décembre, 9 h 56) : la montre était sur son
  chargeur, il n'y avait donc rien de nouveau à envoyer. L'arrivée de vrais pas reste à constater.

## Chemin suivi

| Étape | Geste | Capture |
|---|---|---|
| 1 | Ouvrir Mi Fitness, onglet **Santé** | `01-mi-fitness-accueil.png` |
| 2 | Onglet **Profil** → **Données de tiers** | `02-profil.png` |
| 3 | Sous « Comptes et autorisation » → **Health Connect** | `03-donnees-de-tiers.png` |
| 4 | **Connecter** | `04-health-connect-mi-fitness.png` |
| 5 | L'écran d'autorisation de Santé Connect s'ouvre, tout est décoché | `05-apres-connecter.png` |
| 6 | Cocher **Exercice** et **Pas** (groupe Activité), puis **Sommeil** | `06-types-coches.png`, `07-types-coches-bas.png` |
| 7 | **Autoriser** : retour à « Données de tiers » | `08-apres-autoriser.png` |
| 8 | Rouvrir **Health Connect** : Sommeil, Cadence (les pas) et Résumé d'entraînement sont listés, le bouton est devenu **Déconnecter** | `10-health-connect-connecte.png` |

Contrôle côté Santé Connect (`adb shell am start -a android.health.connect.action.HEALTH_HOME_SETTINGS`) :

- Mi Fitness est dans « Vos applis de santé » sans la mention « Non connectée » (`11-hc-accueil.png`) ;
- sa fiche affiche Activité 2 sur 7, Sommeil 1 sur 1 (`12-hc-mi-fitness.png`) ;
- les mesures reçues s'affichent dans « Données et accès » (`13-hc-donnees-avant-synchro.png` : encore vide).

## Comment la synchro fonctionne

1. La montre envoie ses mesures à Mi Fitness à l'ouverture de l'application, sur l'onglet Santé [T].
2. Chaque nouvelle mesure est mise en file pour Health Connect, si sa date est postérieure à l'activation
   de la synchro [A].
3. À la fin de chaque synchro de la montre, le processus de fond de Mi Fitness vide cette file dans Health
   Connect. Ce passage démarre dans la même seconde que la fin de la synchro [T].

Conséquences pour Saime :

- **Pas de rattrapage.** Les mesures antérieures à l'activation ne sont pas envoyées : les 2 213 pas déjà
  affichés par Mi Fitness le 25 décembre ne sont pas arrivés dans Health Connect [T]. Ce jour-là, le total
  de Health Connect restera donc inférieur à celui de Mi Fitness. La même chose est à prévoir après une
  déconnexion suivie d'une reconnexion [A].
- **Pas regroupés par tranches de 30 minutes** (9 h 00 – 9 h 29, 9 h 30 – 9 h 59…) [A]. La tranche en
  cours peut donc se terminer dans le futur. Pour le total du jour, agréger jusqu'à la fin de la journée
  et non jusqu'à maintenant, sinon Health Connect risque de ne compter qu'une partie de la tranche [?].
- **Séances : identifiant stable.** Mi Fitness dérive le `clientRecordId` d'une séance de son début et de sa fin [A], et
  Health Connect garde le même identifiant quand on réécrit une séance de même `clientRecordId` [T] : la renvoyer n'en
  crée pas une seconde.
- **Séances : types regroupés** [A]. La corde à sauter arrive en « entraînement fractionné ». Beaucoup d'exercices n'ont
  pas d'équivalent et arrivent en « autre » : entraînement libre, haltères, barre, abdominaux, fonctionnel,
  étirements, mais aussi aérobic et vélo de salle collectif.
- **Ne pas compter sur la synchro de fond.** En 32 min sans ouvrir Mi Fitness, aucune synchro des mesures
  n'a eu lieu, alors que la montre était connectée [T]. L'application contient une tâche prévue pour cela
  (`FitnessAutoSyncService`, toutes les 15 min), soumise à un réglage piloté par Xiaomi [A], mais elle
  n'est pas programmée sur ce téléphone [T]. La tâche `SyncJobService`, visible dans `dumpsys jobscheduler`,
  ne transmet que la météo et l'agenda [T]. Saime doit donc prévoir des pas en retard, et une invitation
  à ouvrir Mi Fitness quand les données datent.

## Délais mesurés

| Mesure | Résultat |
|---|---|
| Ouverture de Mi Fitness → fin de la synchro de la montre | moins d'une seconde (demande à 9 h 56 min 31,9 s, fin à 32,2 s) [T] |
| Fin de la synchro → passage de Mi Fitness vers Health Connect | immédiat (32,25 s), mais file vide [T] |
| Ouverture de Mi Fitness → pas visibles dans Health Connect | **non mesuré** : il faut de nouveaux pas [?] |
| Synchro sans ouvrir Mi Fitness | aucune entre 9 h 24 et 9 h 56 [T] ; à revérifier montre au poignet, sur une journée [?] |

Journaux : `16-journal-synchro.txt` et `18-journal-ouverture.txt`.

Pour finir la mesure : porter la montre, marcher une centaine de pas, ouvrir Mi Fitness sur l'onglet Santé,
attendre que le nombre de pas augmente, puis regarder Santé Connect → Données et accès → Activité → Pas.

## Si la synchro saute

Signe : Mi Fitness affiche des pas récents, mais ils manquent dans Saime.

1. Ouvrir Mi Fitness sur l'onglet **Santé** : c'est ce qui lance la synchro. Dans l'onglet **Appareil**, la
   montre doit être « Connecté ».
2. Toujours rien : Profil → Données de tiers → Health Connect. Si le bouton affiche **Connecter**, refaire
   les étapes 4 à 7 ci-dessus.
3. S'il affiche **Déconnecter**, ouvrir Santé Connect → Mi Fitness et vérifier que **Pas**, **Exercice** et
   **Sommeil** sont cochés.
4. En dernier recours : **Déconnecter**, puis **Connecter** et refaire les étapes 5 à 7. Les mesures faites
   avant la reconnexion ne seront sans doute pas renvoyées : à saisir à la main dans Saime si elles comptent.

À revérifier après une réinstallation de Mi Fitness, un effacement de ses données ou un changement de
téléphone : l'autorisation est alors perdue.

Si Mi Fitness demande autre chose qu'un accord d'autorisation (connexion à un compte, conditions à
accepter), c'est à toi de le faire : aucun agent ne doit le valider à ta place.

## Diagnostic en ADB

```sh
# Autorisations accordées
adb shell dumpsys package com.xiaomi.wearable | grep 'permission.health.WRITE'

# Mi Fitness a-t-il déjà écrit quelque chose ? (« Contributed Data: true »)
adb shell dumpsys healthconnect | grep -A1 '(Mi Fitness)'

# Journal de la synchro : mesures en attente, écritures, erreurs
adb logcat -d -v time | grep -aE 'HealthConnectSyncUtils|HealthConnectDataSynced|SyncBiz'
```

Dans ce journal :

- `data change event!!:fitness.action.SUMMARY_SYNCED` : une synchro de la montre vient de finir ;
- `sync step  unSync size:0` : la synchro marche, mais aucun nouveau pas à envoyer ;
- `insert record size:N` : N enregistrements écrits dans Health Connect ;
- `lack heart record write permission !!` : normal, ce type est refusé volontairement ;
- `insert record exception:` : échec de l'écriture.
