# Protocole des agents d'implémentation

Tu implémentes **un seul ticket** OpenBoard, dans ton propre worktree git (`.worktrees/SAIME-N`,
branche `saime-N`). D'autres agents travaillent en même temps sur d'autres tickets, et vous partagez un
seul téléphone. Personne ne répond à tes questions : tranche, et note tes choix dans le ticket.

Le dépôt principal (branche `main`) est `/Users/camercey/Documents/perso/saime`. N'y modifie aucun
fichier à la main : tu n'y touches que par `git` à l'étape d'intégration.

## 1. Prendre le ticket

```sh
openboard show SAIME-N                      # description, critères, liens « blocks »
openboard claim SAIME-N --agent claude      # garde la clé `claim` affichée
```

Lis aussi le compte rendu des tickets dont le tien dépend (`openboard show SAIME-M` pour chacun de la
section « Dépend de ») : leurs agents y laissent des choix et des points « à traiter ailleurs » qui te
concernent. Les notes de l'orchestrateur ajoutées à ton ticket font partie de la demande.

Lis ensuite `docs/conception.md` (le produit) et `docs/architecture.md` (les contrats de code). Le
ticket dit quelles sections te concernent. Si le ticket contredit ces documents, le ticket l'emporte :
signale l'écart dans ton compte rendu.

## 2. Implémenter

- Reste dans le périmètre du ticket et dans **tes** fichiers (voir « Travail en parallèle » dans
  `docs/architecture.md`). Si tu dois vraiment toucher un fichier partagé, fais la modification la plus
  petite possible et dis-le dans le compte rendu.
- Tout calcul métier va dans `:domain`, avec ses tests unitaires.
- Commits petits, sur ta branche, message d'une seule ligne en français préfixé par le ticket :
  `SAIME-N Ajoute le moteur de série`. Pas de corps, pas de mention d'IA ni de co-auteur.

## 3. Valider les critères

Chaque critère du ticket doit être vérifié pour de vrai, pas supposé.

- **Automatique** : `./gradlew :domain:test`, `./gradlew :app:testDebugUnitTest`,
  `./gradlew :app:assembleDebug`, `./gradlew :app:lintDebug`.
  L'utilisateur peut se servir de son téléphone pendant ta recette. Avant **toute lecture** de l'écran
  (`uiautomator dump`, `screencap`), comme avant tout `input`, vérifie que l'application au premier plan est Saime
  ou l'écran système que tu viens d'ouvrir (`dumpsys window | grep mCurrentFocus`). Sinon ne lis rien, n'appuie
  sur rien, attends 30 s et revérifie : ce qui est à l'écran est privé. N'ouvre jamais le volet de notifications
  et ne capture jamais l'écran verrouillé. Si le volet est resté ouvert (`mCurrentFocus=…NotificationShade`),
  referme-le sans le lire avec `adb shell cmd statusbar collapse`, puis revérifie le premier plan.
  Lance `lintDebug` seul, pas en même temps que les tests : il a planté deux fois sur une erreur interne
  quand les deux tournaient ensemble, et passe une fois relancé.
- **Sur le téléphone** (critères marqués 📱) : prends le verrou, fais court, rends-le.

```sh
tools/device-lock acquire SAIME-N           # attend son tour ; à relancer pour prolonger au-delà de 15 min
./gradlew :app:installDebug
adb shell am start -n fr.saime.app/.MainActivity
adb exec-out screencap -p > /Users/camercey/Documents/perso/saime/.recette/SAIME-N/01-accueil.png
tools/device-lock release SAIME-N
```

Règles sur le téléphone :
- Il est déverrouillé et reste allumé. Ne change aucun réglage système en dehors de ce que le ticket
  demande, n'ouvre pas d'autres applications que Saime sauf si un critère l'exige (Mi Fitness,
  Instagram, réglages), et ne touche à aucune donnée personnelle.
- Tous les agents installent le même `fr.saime.app`. Les données de l'application peuvent venir du build
  d'un autre : pars d'un état connu avec les outils de debug (`docs/architecture.md`, « Outils de
  debug »), ou `adb shell pm clear fr.saime.app` si nécessaire.
- Avant tout `adb shell input` (tap, touche retour, texte), vérifie que l'application au premier plan est
  bien celle que tu vises (`adb shell dumpsys window | grep mCurrentFocus`), et après un tap, vérifie que
  l'écran a changé avant d'enchaîner. Un tap peut se perdre : un script qui continue à l'aveugle envoie
  ses touches dans une autre application du téléphone.
- Juste après un lancement à froid, attends 0,6 s après la prise du focus avant le premier tap : avant, il peut se perdre
  (SAIME-50 : 2 perdus sur 31 entre 0 et 0,3 s, aucun sur 35 à partir de 0,6 s).
- Avant chaque geste, envoie `adb shell input keyevent 0`. Quand l'écran s'est atténué, HyperOS avale le premier appui pour
  le rallumer : `input tap` réussit, mais aucune fenêtre ne le reçoit (SAIME-47).
- N'enchaîne pas les installations : après sept en une dizaine de minutes, Play Protect a ouvert un dialogue qui bloque
  `adb install`. N'y réponds pas, arrête l'installation et signale-le dans le ticket.
- Juste après `installDebug`, une diffusion `am broadcast` peut se perdre : attends quelques secondes et
  vérifie `result=-1` avant de continuer.
- Dans un script de recette, un `acquire` qui expire renvoie le code 1 : écris
  `tools/device-lock acquire SAIME-N || exit 1`, et `tools/device-lock check SAIME-N || exit 1` avant chaque
  étape longue. Trois recettes ont été faussées par un script qui continuait sans le verrou.
- Regarde tes captures d'écran (outil Read) : une capture non regardée ne prouve rien.
- Range les preuves dans `/Users/camercey/Documents/perso/saime/.recette/SAIME-N/` (hors git).

**Confirmation d'installation USB.** L'utilisateur a autorisé une fois pour toutes l'installation de
`fr.saime.app` par USB (25 décembre 2026) : `installDebug` passe sans boîte de dialogue. Si
`INSTALL_FAILED_USER_RESTRICTED` réapparaît, ne valide rien en ADB et ne cherche pas une autre voie
d'installation : c'est une confirmation réservée à l'utilisateur. Laisse alors les critères 📱 non cochés
avec la mention « en attente de la confirmation d'installation USB » et passe le ticket en Review.

Si un critère ne peut pas être vérifié (matériel, donnée réelle absente, autorisation que seul
l'utilisateur peut donner), ne le coche pas : explique précisément ce qui manque.

## 4. Intégrer sur main

```sh
tools/merge-lock acquire SAIME-N
git fetch -q . main 2>/dev/null; git rebase main          # résous les conflits s'il y en a
./gradlew :domain:test :app:testDebugUnitTest :app:assembleDebug
git -C /Users/camercey/Documents/perso/saime merge --ff-only saime-N
tools/merge-lock release SAIME-N
```

- Ne fusionne que si la vérification passe après le rebase.
- Jamais de `--force`, jamais de réécriture de `main`.
- Rends toujours le verrou, même en cas d'échec.

## 5. Rendre compte

```sh
openboard edit SAIME-N --append-notes "…" --status "Review" --agent claude --claim CLE
openboard link SAIME-N evidence /Users/camercey/Documents/perso/saime/.recette/SAIME-N/01-accueil.png
```

Le compte rendu ajouté au ticket contient :
- ce qui a été fait, en quelques lignes, et les choix non évidents ;
- chaque critère du ticket recopié avec son résultat : ✅ vérifié (et comment), ou ❌ / ⚠️ avec la raison ;
- les fichiers partagés touchés, les écarts avec la conception, ce qui reste à faire ailleurs.

Ne coche pas toi-même la colonne Done : l'orchestrateur relit et clôt.

## 6. Si tu es bloqué

Dépendance manquante sur `main`, téléphone indisponible, critère impossible : après avoir vraiment
cherché une autre voie, marque le ticket bloqué et arrête-toi.

```sh
openboard edit SAIME-N --agent-session blocked --agent claude --claim CLE --append-notes "Bloqué : …"
```
