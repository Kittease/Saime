# Saime

Application Android personnelle de suivi d'habitudes (Kotlin, Compose, Glance), pour un seul appareil :
Xiaomi 15 Ultra, Android 17, HyperOS 4.

## À lire avant de coder

- `README.md` : construire, installer, ajouter un objectif, dépanner. À tenir à jour quand une de ces étapes change.
- `docs/conception.md` : le produit (objectifs, série, XP, notifications, écrans). Fait foi pour toute règle métier.
- `docs/architecture.md` : modules, contrats de code, règles de travail en parallèle, outils de debug.
- `docs/plateforme.md` : faits vérifiés sur la plateforme (versions, Health Connect, HyperOS, commandes ADB).
- `docs/ton.md` : comment écrire tout texte que l'utilisateur lit (écrans, notifications, mascotte).
- `docs/hyperos.md` : réglages du téléphone sans lesquels les rappels et la veille ne tiennent pas.
- `docs/agents.md` : protocole à suivre quand tu implémentes un ticket OpenBoard.

## Commandes

```sh
./gradlew :domain:test              # tests des moteurs (rapide)
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
./gradlew :app:lintDebug
./gradlew :app:installDebug         # sur l'émulateur : prendre tools/device-lock d'abord
```

`JAVA_HOME` (JDK 21) et `ANDROID_HOME` sont fournis par `.claude/settings.json`. Hors de Claude Code :
`export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home ANDROID_HOME=/opt/homebrew/share/android-commandlinetools`.

## Règles

- Code et identifiants en anglais ; textes affichés, documentation, tickets et commits en français (tutoiement dans l'app).
- Toute règle métier vit dans `:domain`, en fonction pure, avec ses tests. `:app` ne calcule rien.
- Jamais d'accès direct à l'heure système : passer par `Clock`.
- Pas de texte en dur dans les écrans : ressources `strings_<fonctionnalité>.xml`.
- Le backlog est dans OpenBoard, projet `SAIME` (`openboard help`). Les tickets sont la source de vérité du reste à faire.
- Le téléphone porte les vraies données de l'utilisateur : aucune commande `adb` vers lui. Les essais se font sur l'émulateur (`tools/emulator start`, cible par défaut grâce à `ANDROID_SERIAL`), partagé : `tools/device-lock acquire|release SAIME-N` autour de toute commande `adb` qui installe, lance ou manipule l'application.
- Les données de l'utilisateur doivent survivre à chaque mise à jour : migration Room testée, valeurs par défaut pour tout champ ajouté, anciens exports toujours importables.
- Les preuves de recette (captures) vont dans `.recette/SAIME-N/`, hors git.
