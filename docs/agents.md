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
  Lance `lintDebug` seul, pas en même temps que les tests : il a planté deux fois sur une erreur interne
  quand les deux tournaient ensemble, et passe une fois relancé.
- **Sur l'émulateur** (critères marqués 📱) : prends le verrou, fais court, rends-le.

**Le téléphone est hors limites.** Depuis le 25 décembre 2026, l'utilisateur se sert de Saime tous les jours : son
téléphone porte ses vraies données. Aucun agent n'y envoie plus de commande `adb`, même s'il est branché. Les recettes se
font sur un émulateur Android 17 de mêmes dimensions (1440 × 3200), en français, thème sombre :

```sh
tools/emulator start                        # le démarre s'il ne tourne pas, répond « prêt »
tools/device-lock acquire SAIME-N           # attend son tour ; à relancer pour prolonger au-delà de 15 min
adb devices                                 # doit lister emulator-5554, et c'est la cible par défaut (ANDROID_SERIAL)
./gradlew :app:installDebug
adb shell am start -n fr.saime.app/.MainActivity
adb exec-out screencap -p > /Users/camercey/Documents/perso/saime/.recette/SAIME-N/01-accueil.png
tools/device-lock release SAIME-N
```

Règles sur l'émulateur :
- `ANDROID_SERIAL=emulator-5554` est fourni par `.claude/settings.json`. Vérifie-le (`echo $ANDROID_SERIAL`) avant ta
  première commande `adb` ; s'il est vide, exporte-le toi-même. N'utilise jamais `adb -s` avec un autre appareil et ne
  retire jamais cette variable : sans elle, une commande pourrait partir vers le téléphone.
- L'émulateur est partagé, comme l'était le téléphone : un seul `fr.saime.app`, donc le verrou autour de toute commande
  qui installe, lance ou manipule l'application. Ne l'éteins pas et ne le redémarre pas : d'autres agents l'attendent.
- Ses données sont jetables : pars d'un état connu avec les outils de debug (`docs/architecture.md`, « Outils de
  debug » : `RESET`, `SEED`, `SET_TIME`, `FAKE`…). Pas de montre, pas de Mi Fitness, pas d'Instagram : les valeurs
  viennent de `FAKE`, `HEALTH_STEPS`, `USAGE`.
- Ce que l'émulateur ne montre pas : HyperOS (gel des applications, lanceur, démarrage automatique, paramètres
  restreints) et les mesures réelles. Un critère qui en dépend reste non coché, avec l'explication.
- Thème clair : `adb shell cmd uimode night no`, puis remets `yes`.
- Pour juger une animation, enregistre-la (`adb shell screenrecord --time-limit 6 /sdcard/a.mp4`, puis `adb pull`) et
  découpe-la en images avec `ffmpeg -i a.mp4 -vf fps=30 img-%03d.png` : regarde les images une à une.
- Avant tout `adb shell input`, vérifie que l'application au premier plan est bien celle que tu vises
  (`adb shell dumpsys window | grep mCurrentFocus`), et après un tap, vérifie que l'écran a changé avant d'enchaîner.
- Juste après un lancement à froid, attends 0,6 s après la prise du focus avant le premier tap.
- Juste après `installDebug`, une diffusion `am broadcast` peut se perdre : attends quelques secondes et
  vérifie `result=-1` avant de continuer.
- Dans un script de recette, un `acquire` qui expire renvoie le code 1 : écris
  `tools/device-lock acquire SAIME-N || exit 1`, et `tools/device-lock check SAIME-N || exit 1` avant chaque
  étape longue.
- Regarde tes captures d'écran (outil Read) : une capture non regardée ne prouve rien.
- Range les preuves dans `/Users/camercey/Documents/perso/saime/.recette/SAIME-N/` (hors git).

**Les données de l'utilisateur doivent survivre à la mise à jour.** Il installe chaque release par-dessus la précédente
(`README.md`, « Publier une version »). Donc :
- tout changement du schéma Room vient avec sa migration et son test ; sans migration, l'application refuse de s'ouvrir ;
- une clé DataStore ou un champ sérialisé ajouté a une valeur par défaut ; rien de ce qui est enregistré n'est renommé ni
  retiré ;
- un export fait avec une version précédente doit toujours s'importer (`BackupFormat`).
Si ton ticket touche à l'un de ces trois points, dis-le en tête du compte rendu.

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
