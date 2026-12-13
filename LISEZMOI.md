# FC Zwift : la fréquence cardiaque de ta Forerunner 735XT dans Zwift, sans rien acheter

## Le principe

```
Forerunner 735XT  --(Bluetooth, via Garmin Connect)-->  OnePlus 15R  --(Bluetooth "ceinture cardio")-->  PC Zwift
  appli "FC Zwift"                                         appli "FC Zwift"                                  Appairage > FC
  (dossier montre-garmin)                                  (dossier android-app)
```

- **Appli montre** : elle lit la FC du capteur poignet chaque seconde et l'envoie au téléphone par la liaison Garmin Connect.
- **Appli Android** : elle reçoit la FC et se présente en Bluetooth comme une ceinture cardio standard (service Heart Rate 0x180D). Zwift la voit comme une vraie ceinture.

Il faut seulement que ton PC ait le Bluetooth (c'est le cas de la plupart des portables).

---

## Étape 1 : préparer les outils (une seule fois, gratuit)

### Pour la montre
1. Installe **Visual Studio Code**.
2. Télécharge le **SDK Connect IQ** sur developer.garmin.com/connect-iq/sdk. Ouvre le **SDK Manager**, connecte-toi avec ton compte Garmin, puis télécharge :
   - la dernière version du SDK ;
   - l'appareil **Forerunner 735XT** (onglet Devices).
3. Dans VS Code, installe l'extension **Monkey C** (éditeur : Garmin).
4. Dans VS Code, ouvre la palette de commandes (Ctrl+Maj+P), lance **« Monkey C: Generate a Developer Key »** et enregistre la clé où tu veux.

### Pour le téléphone
1. Installe **Android Studio**.
2. Sur le OnePlus : ouvre Paramètres > À propos de l'appareil > Version et touche 7 fois « Numéro de build » pour activer les options développeur. Ensuite, dans Paramètres > Système > Options pour les développeurs, active **Débogage USB**.

---

## Étape 2 : installer l'appli sur la montre

1. Dans VS Code, ouvre le dossier **montre-garmin** (Fichier > Ouvrir le dossier).
2. Facultatif, pour tester : lance **« Monkey C: Run »** et choisis Forerunner 735XT. Le simulateur s'ouvre (Data Fields > Heart Rate permet de simuler une FC).
3. Lance **« Monkey C: Build for Device »**, choisis **Forerunner 735XT** et un dossier de sortie. Tu obtiens un fichier `.prg`.
4. Branche la montre au PC en USB. Elle apparaît comme une clé USB : copie le `.prg` dans **GARMIN/APPS**.
5. Débranche la montre. Appuie sur le bouton Start/Stop : l'appli **FC Zwift** apparaît dans la liste des activités et applis (en bas de la liste).

## Étape 3 : installer l'appli sur le téléphone

1. Dans Android Studio : File > Open, puis choisis le dossier **android-app**. Laisse la synchronisation Gradle se terminer (premier lancement : quelques minutes, il télécharge les dépendances, dont le SDK Garmin).
   - Si Android Studio propose de mettre à jour le « Android Gradle Plugin », accepte.
2. Branche le OnePlus en USB et accepte l'autorisation de débogage sur le téléphone.
3. Clique sur ▶ **Run**. L'appli **FC Zwift** s'installe et s'ouvre.
4. **Important sur OnePlus**, car le système coupe les applis en arrière-plan : va dans Paramètres > Applis > FC Zwift > Utilisation de la batterie > **Autoriser l'activité en arrière-plan / Non restreint**. Fais de même pour **Garmin Connect**.

---

## Étape 4 : à chaque séance

1. Sur le téléphone, vérifie que **Garmin Connect** est installé et que la montre y est bien connectée.
2. Sur la montre : bouton Start/Stop, puis **FC Zwift**. Ta FC s'affiche en rouge et le bas de l'écran indique « Envoi OK ».
3. Sur le téléphone : ouvre **FC Zwift**, appuie sur **Démarrer** et accepte les autorisations (Appareils à proximité, Notifications).
4. Sur le PC : dans l'écran d'appairage de Zwift, choisis **Fréquence cardiaque** puis l'appareil Bluetooth qui porte le nom de ton téléphone (ex. « OnePlus 15R »).
   - N'appaire pas le téléphone dans les paramètres Bluetooth de Windows : c'est Zwift qui s'y connecte directement.
5. Roule. Tu peux éteindre l'écran du téléphone : une notification « FC Zwift actif » reste affichée, avec un bouton **Arrêter**.
6. À la fin : appuie sur **Retour** sur la montre pour quitter l'appli, puis sur Arrêter côté téléphone.

---

## En cas de problème

| Ce que tu vois | Cause probable et solution |
|---|---|
| Montre : « Tel. non joint » | Garmin Connect est fermé, ou la montre n'est pas connectée au téléphone. Ouvre Garmin Connect et vérifie la connexion. |
| Appli téléphone : « Garmin Connect indisponible » | Installe ou ouvre Garmin Connect, puis Arrêter > Démarrer. |
| Appli téléphone : « En attente de la montre » | L'appli FC Zwift n'est pas lancée sur la montre, ou les identifiants ne correspondent pas (voir plus bas). |
| Zwift ne voit pas l'appareil | Bluetooth du PC désactivé, téléphone trop loin, ou annonce Bluetooth échouée (regarde le journal). Fais Arrêter > Démarrer et relance la recherche dans Zwift. |
| La FC décroche en plein effort | C'est la limite du capteur au poignet : serre le bracelet et place la montre deux doigts au-dessus de l'os du poignet. |
| Le PC n'a pas de Bluetooth | Zwift ne pourra pas recevoir la FC sans clé Bluetooth (ou clé ANT+, qui rendrait tout ce montage inutile). |

**Identifiant commun** : l'appli montre et l'appli téléphone se reconnaissent grâce à l'identifiant `7c3b72e36d5c4bb6a1a316eb1eb6ac37`. Il figure dans `montre-garmin/manifest.xml` et dans `BridgeService.kt` (`WATCH_APP_ID`). Si tu le changes, change-le aux deux endroits.

**Décalage** : environ 1 à 2 secondes entre la montre et Zwift, ce qui ne gêne pas pour suivre tes zones.

---

## Contenu des dossiers

```
montre-garmin/
  manifest.xml               identité de l'appli, cible fr735xt, permissions
  monkey.jungle              fichier projet Connect IQ
  source/HrBridgeApp.mc      lecture FC + envoi au téléphone
  source/HrBridgeView.mc     affichage sur la montre
  resources/                 nom et icône
android-app/
  app/src/main/java/fr/maison/fczwift/
    MainActivity.kt          écran : FC, état, Démarrer/Arrêter, journal
    BridgeService.kt         réception Garmin + boucle d'envoi, tourne écran éteint
    BleHeartRateServer.kt    la « ceinture cardio » Bluetooth vue par Zwift
    BridgeState.kt           état partagé + journal
```
