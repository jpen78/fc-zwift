# FC Zwift : contexte pour Claude Code

Objectif : envoyer la fréquence cardiaque du capteur poignet d'une Garmin Forerunner 735XT
vers Zwift sur PC Windows, sans matériel supplémentaire.

Circuit : montre (appli Connect IQ) → Garmin Connect sur un téléphone Android OnePlus 15R
→ appli Android qui se présente comme une ceinture cardio Bluetooth (service 0x180D) → Zwift sur le PC.

## Projets
- `montre-garmin/` : appli Connect IQ en Monkey C, cible `fr735xt`, minApiLevel 2.1.0.
  Envoie `{ "hr" => bpm }` au téléphone avec `Communications.transmit`.
- `android-app/` : appli Kotlin (minSdk 29, targetSdk 34, AGP 8.6.0, Gradle 8.7, Kotlin 1.9.24),
  SDK `com.garmin.connectiq:ciq-companion-app-sdk:2.4.0`. Aucune dépendance AndroidX.
- L'identifiant d'appli `7c3b72e36d5c4bb6a1a316eb1eb6ac37` doit rester identique dans
  `montre-garmin/manifest.xml` et `BridgeService.WATCH_APP_ID`.

## Commandes
- APK de debug : `cd android-app && ./gradlew assembleDebug` (Windows : `gradlew.bat assembleDebug`)
  → `android-app/app/build/outputs/apk/debug/app-debug.apk`
- Installer sur le téléphone branché : `adb install -r android-app/app/build/outputs/apk/debug/app-debug.apk`
- Appli montre : `monkeyc -f montre-garmin/monkey.jungle -d fr735xt -o FCZwift.prg -y <clé_développeur.der>`
  puis copier le `.prg` dans `GARMIN/APPS` de la montre branchée en USB.

## État
- Appli Android : compile sans erreur sur GitHub Actions (`.github/workflows/build-apk.yml`), l'APK est publié en Release à chaque push sur main. Pas encore testée sur le téléphone.
- Appli montre : jamais compilée, la première compilation peut demander des corrections mineures.
Guide utilisateur complet : `LISEZMOI.md`.
