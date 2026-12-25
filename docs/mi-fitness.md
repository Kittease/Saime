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
- **Les pas arrivent** : le 25 décembre à 13 h 37, Health Connect en compte 633, soit exactement ce que Mi
  Fitness a compté depuis l'activation (2 846 − 2 213) [T].
- Le sommeil et les séances sont autorisés, mais aucun n'est encore arrivé : à constater après une nuit et un
  entraînement [?].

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
- les mesures reçues s'affichent dans « Données et accès » → **Pas** (`13-hc-donnees-avant-synchro.png` avant la
  marche, `22-hc-pas-du-jour.png` et `26-hc-pas-apres-ouverture.png` après). La page ne se rafraîchit pas seule :
  en sortir et y revenir.

## Comment la synchro fonctionne

1. Mi Fitness reçoit des pas de deux façons :
   - la montre envoie ses mesures à l'ouverture de l'application, sur l'onglet Santé [T] ;
   - le podomètre du téléphone le prévient en arrière-plan, application fermée [T].
2. Chaque nouvelle mesure est mise en file pour Health Connect, si sa date est postérieure à l'activation
   de la synchro [A].
3. À la fin de chaque synchro, le processus de fond de Mi Fitness vide cette file dans Health Connect, dans la
   même seconde [T].

Conséquences pour Saime :

- **Pas de rattrapage.** Les mesures antérieures à l'activation ne sont pas envoyées : les 2 213 pas déjà
  affichés par Mi Fitness le 25 décembre ne sont pas arrivés dans Health Connect [T]. Ce jour-là, le total
  de Health Connect restera donc inférieur à celui de Mi Fitness. La même chose est à prévoir après une
  déconnexion suivie d'une reconnexion [A].
- **Pas regroupés par tranches de 30 minutes** (12 h 00 – 12 h 29, 12 h 30 – 12 h 59…) [T]. La tranche en cours se
  termine dans le futur : pour le total du jour, agréger jusqu'à la fin de la journée et non jusqu'à maintenant.
- **Une tranche est mise à jour, pas dupliquée** : celle de 12 h 30 est passée de 96 à 103 pas, sans second
  enregistrement, alors que Mi Fitness lance chaque écriture deux fois [T].
- **Deux sources de pas.** Santé Connect enregistre aussi les pas du téléphone, sous le nom « Xiaomi 15 Ultra ».
  Ne pas additionner les enregistrements des deux sources : ce sont les mêmes pas. Mi Fitness est premier dans
  « Sources de données et priorité » (`27-hc-priorite-sources.png`), et le total affiché est bien le sien [T].
- **Séances : identifiant stable.** Mi Fitness dérive le `clientRecordId` d'une séance de son début et de sa fin [A], et
  Health Connect garde le même identifiant quand on réécrit une séance de même `clientRecordId` [T] : la renvoyer n'en
  crée pas une seconde.
- **Séances : types regroupés** [A]. La corde à sauter arrive en « entraînement fractionné ». Beaucoup d'exercices n'ont
  pas d'équivalent et arrivent en « autre » : entraînement libre, haltères, barre, abdominaux, fonctionnel,
  étirements, mais aussi aérobic et vélo de salle collectif.
- **La synchro de fond existe, mais elle est incomplète.** Mi Fitness est resté fermé de 11 h 29 à 13 h 36 :
  576 pas sur 633 sont arrivés pendant ce temps, les 57 derniers seulement à l'ouverture [T]. La synchro de fond
  observée était déclenchée par le podomètre du téléphone [T] ; les pas manquants viennent sans doute de la montre
  [?]. Ce qui est marché sans le téléphone risque donc de n'arriver qu'à l'ouverture de Mi Fitness [?]. Saime doit
  prévoir un total un peu bas, et une invitation à ouvrir Mi Fitness quand les données datent.
- Même constat plus tard le 25 décembre : 633 pas dans Saime avant d'ouvrir Mi Fitness, 750 après l'ouverture à 16 h 06,
  soit exactement son compte depuis l'activation (2 963 − 2 213) [T] (`.recette/SAIME-47/`, captures 28 et 29).
- Montre en charge, rien n'est arrivé en 32 min (9 h 24 – 9 h 56) [T]. La tâche
  `FitnessAutoSyncService` (toutes les 15 min), soumise à un réglage piloté par Xiaomi [A], n'est pas programmée
  sur ce téléphone, et `SyncJobService` ne transmet que la météo et l'agenda [T].

## Délais mesurés

| Mesure | Résultat |
|---|---|
| Ouverture de Mi Fitness → pas écrits dans Health Connect | **environ 1,4 s** (ouverture à 13 h 36 min 59,0 s, écriture à 13 h 37 min 00,5 s) [T] |
| Sans ouvrir Mi Fitness : pas comptés par le téléphone → écrits dans Health Connect | **8 s** (12 h 31 min 31 s → 12 h 31 min 39 s) [T] |
| Sans ouvrir Mi Fitness : ce qui manque encore 1 h après la marche | 57 pas sur 633 [T] |

Une seule mesure de chaque. L'heure d'écriture vient du journal de Mi Fitness ; l'affichage dans Santé Connect a été
contrôlé moins d'une minute après.

Journaux : `19-journal-apres-marche.txt` (synchro de fond), `25-journal-ouverture-apres-marche.txt` (ouverture),
`28-ouvertures-mi-fitness.txt` (passages de Mi Fitness au premier plan).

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
