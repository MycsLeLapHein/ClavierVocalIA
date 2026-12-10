# ClavierVocalIA

Clavier vocal secondaire natif Android (Kotlin) au thème sombre Gboard, avec capture audio silencieuse **maintenir pour parler**, **glisser pour annuler**, mise en forme automatique des SMS en français via **Gemini 3.5 Flash Lite**, **dictionnaire personnel privé**, commande vocale d'émojis et **mises à jour automatiques** via GitHub Releases.

## Fonctionnalités (v1.0.9)

- **Clavier léger (`InputMethodService`)** : aucun service actif en arrière-plan lorsque le clavier est fermé.
- **Thème sombre Gboard** (`#1E1F20` pour le fond, `#2D2E30` pour les touches, `#A8C7FA` pour l'accentuation).
- **4 commandes essentielles** :
  - **Grand bouton Micro central (capture audio directe silencieuse)** :
    - Maintenez appuyé pour enregistrer en continu en AAC sans aucun bip « ding/dong » ni coupure pendant vos pauses.
    - **Chronomètre en direct + anneau visuel réactif à la voix** : confirme d'un coup d'œil que le micro capte bien votre voix.
    - **Glisser vers la gauche pour annuler** : le bouton passe en rouge avec une vibration ; relâchez pour annuler net sans rien envoyer ni écrire.
    - Relâchez normalement pour envoyer l'audio directement à Gemini (marge de 200 ms pour ne pas couper la dernière syllabe) ; un appui court (< 350 ms) active aussi le mode mains libres.
  - **Effacer (`⌫`)** : suppression caractère par caractère avec répétition sur appui long.
  - **Retour à la ligne (`↵`)** : insertion directe d'un saut de ligne.
  - **Bascule vers Gboard (`⌨️`)** : retour direct en 1 clic vers le clavier précédent sans fenêtre de choix.
- **Transcription & mise en forme IA (Gemini 3.5 Flash Lite)** :
  - Transcrit directement l'audio en français, corrige l'orthographe et la grammaire, ajoute toute la ponctuation et aère les SMS par paragraphes (`\n`) à chaque changement d'idée.
  - **Dictionnaire personnel privé** : ajoutez vos prénoms, surnoms ou noms de lieux directement dans l'application (stockés uniquement dans la mémoire de votre téléphone, jamais sur GitHub) pour que Gemini les orthographie exactement.
  - Bascule automatiquement sur `gemini-3.1-flash-lite` ou `gemini-2.5-flash-lite` en cas d'erreur 404.
  - **Repli hors ligne** : sans connexion Internet ou sans clé API, bascule automatiquement sur la reconnaissance vocale locale Android (`SpeechRecognizer`) avec majuscule initiale.
- **Commande vocale d'émojis** :
  - Dites explicitement **« ajoute émoji ... »** (ou *« ajouter émoji »*, *« ajoute un/des émoji(s) »*) suivi de n'importe quelles descriptions (ex. *« ajoute émoji cœur violet, reine, bague »* → `💜👑💍`).
  - Si vous prononcez simplement le mot *émoji* dans une phrase normale (ex. *« j'ai bien aimé ton émoji »*), aucun émoji n'est inséré.
- **Mises à jour automatiques sans désinstallation** :
  - APK **release** signé avec une clé privée stockée uniquement dans les **Secrets GitHub** (`CLAVIER_KEYSTORE_BASE64`, `CLAVIER_KEYSTORE_PASSWORD`), jamais dans le dépôt.
  - Vérification, téléchargement avec barre de progression et lancement de l'installation directement à l'ouverture de l'application depuis les **GitHub Releases** (votre clé API et votre dictionnaire personnel sont conservés).

## Architecture du projet Android (`ClavierVocalIA/`)

- `ClavierVocalIA/app/src/main/java/com/claviervocalia/app/VoiceImeService.kt` — Service clavier léger, capture audio AAC silencieuse (`MediaRecorder`), anneau visuel réactif à l'amplitude, geste glisser-pour-annuler, repli `SpeechRecognizer` hors ligne et bascule Gboard en 1 clic.
- `ClavierVocalIA/app/src/main/java/com/claviervocalia/app/GeminiFormatter.kt` — Client HTTP OkHttp vers `gemini-3.5-flash-lite` (audio multimodal `audio/aac` + texte), prompt SMS + commande émojis + injection du dictionnaire personnel et test de clé API.
- `ClavierVocalIA/app/src/main/java/com/claviervocalia/app/AppUpdater.kt` — Vérification automatique des GitHub Releases, téléchargement de l'APK avec progression et installation via `FileProvider`.
- `ClavierVocalIA/app/src/main/java/com/claviervocalia/app/MainActivity.kt` — Écran de configuration en français (mises à jour auto, permission micro, clé API Gemini, activation clavier, dictionnaire personnel privé, zone de test).
- `ClavierVocalIA/app/src/main/java/com/claviervocalia/app/PrefsManager.kt` — Persistance strictement locale sur l'appareil (`SharedPreferences`) pour la clé API, le dictionnaire personnel et les options GitHub.
- `.github/workflows/build-apk.yml` — Workflow GitHub Actions (Ubuntu, Java 17, Gradle 8.7) compilant `ClavierVocalIA.apk` (release signé) et publiant automatiquement la Release et l'Artifact à chaque push sur `main`.

## Installation rapide sur Android

1. Téléchargez **`ClavierVocalIA.apk`** depuis l'onglet **Releases** de ce dépôt et installez-le sur votre téléphone Android (min. Android 8.0 / API 26).
2. Créez gratuitement une clé API sur [aistudio.google.com/apikey](https://aistudio.google.com/apikey) et copiez-la.
3. Ouvrez **ClavierVocalIA** :
   - **1. Microphone** : autorisez l'accès au microphone.
   - **2. Clé API** : appuyez sur **Coller / Enregistrer**, puis **Tester la clé**.
   - **3. Clavier Android** : appuyez sur **Ouvrir les réglages clavier Android** et activez **ClavierVocalIA** tout en gardant **Gboard** comme clavier principal.
   - **4. Dictionnaire personnel (optionnel)** : saisissez vos prénoms ou mots particuliers séparés par des virgules et enregistrez.
4. Lors des prochaines versions, ouvrez simplement **ClavierVocalIA** pour télécharger et installer la mise à jour automatiquement par-dessus l'existant.
