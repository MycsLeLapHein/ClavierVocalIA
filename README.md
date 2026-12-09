# ClavierVocalIA

Clavier vocal secondaire natif Android (Kotlin) au thème sombre Gboard, avec dictée continue **maintenir pour parler**, mise en forme automatique des SMS en français via **Gemini 3.5 Flash Lite**, commande vocale d'émojis et **mises à jour automatiques** via GitHub Releases.

## Fonctionnalités (v1.0.9)

- **Clavier léger (`InputMethodService`)** : aucun service actif en arrière-plan lorsque le clavier est fermé.
- **Thème sombre Gboard** (`#1E1F20` pour le fond, `#2D2E30` pour les touches, `#A8C7FA` pour l'accentuation).
- **4 commandes essentielles** :
  - **Grand bouton Micro central (capture audio directe silencieuse)** : maintenez appuyé pour enregistrer en continu sans aucun bruit « ding/dong » ni coupure pendant vos pauses (chronomètre en direct + anneau visuel réactif au volume de votre voix), **glissez vers la gauche pour annuler** net la dictée en cours, ou relâchez pour envoyer l'audio directement à Gemini ; un appui court permet aussi la dictée mains libres.
  - **Effacer (`⌫`)** : suppression caractère par caractère avec répétition sur appui long.
  - **Retour à la ligne (`↵`)** : insertion directe d'un saut de ligne.
  - **Bascule vers Gboard (`⌨️`)** : retour direct en 1 clic vers le clavier précédent sans fenêtre de choix.
- **Mise en forme IA (Gemini 3.5 Flash Lite)** :
  - Corrige l'orthographe et la grammaire, ajoute toute la ponctuation et aère les SMS par paragraphes (`\n`) à chaque changement d'idée.
  - **Dictionnaire personnel privé** : renseignez vos prénoms, surnoms et noms de lieux directement dans l'application (stockés uniquement sur votre téléphone, jamais sur GitHub) pour que Gemini les orthographie exactement.
  - Bascule automatiquement sur `gemini-3.1-flash-lite` ou `gemini-2.5-flash-lite` en cas d'erreur 404.
  - **Repli hors ligne** : si la connexion Internet est coupée, insère immédiatement le texte brut avec une majuscule initiale pour ne jamais bloquer la saisie.
- **Commande vocale d'émojis** :
  - Dites explicitement **« ajoute émoji ... »** (ou *« ajouter émoji »*, *« ajoute un/des émoji(s) »*) suivi de n'importe quelles descriptions (ex. *« ajoute émoji cœur violet, reine, bague »* → `💜👑💍`).
  - Si vous prononcez simplement le mot *émoji* dans une phrase normale (ex. *« j'ai bien aimé ton émoji »*), aucun émoji n'est inséré.
- **Mises à jour automatiques sans désinstallation** :
  - Signature debug stable (`ClavierVocalIA/app/debug.keystore.b64`) garantissant la compatibilité entre toutes les versions compilées sur GitHub Actions.
  - Vérification, téléchargement avec barre de progression et lancement de l'installation directement à l'ouverture de l'application depuis les **GitHub Releases**.

## Architecture du projet Android (`ClavierVocalIA/`)

- `ClavierVocalIA/app/src/main/java/com/claviervocalia/app/VoiceImeService.kt` — Service clavier, dictée vocale `fr-FR` Push-to-Talk et bascule Gboard.
- `ClavierVocalIA/app/src/main/java/com/claviervocalia/app/GeminiFormatter.kt` — Appels HTTP OkHttp vers `gemini-3.5-flash-lite`, prompt SMS + commande émojis, test de clé API et repli hors ligne.
- `ClavierVocalIA/app/src/main/java/com/claviervocalia/app/AppUpdater.kt` — Vérification des GitHub Releases, téléchargement de l'APK et ouverture via `FileProvider`.
- `ClavierVocalIA/app/src/main/java/com/claviervocalia/app/MainActivity.kt` — Écran de configuration en français (mises à jour auto, permission micro, clé API Gemini, activation clavier, zone de test).
- `ClavierVocalIA/app/src/main/java/com/claviervocalia/app/PrefsManager.kt` — Persistance locale (`SharedPreferences`).
- `.github/workflows/build-apk.yml` — Workflow GitHub Actions (Ubuntu, Java 17, Gradle 8.7) compilant `ClavierVocalIA-debug.apk` et publiant automatiquement la Release et l'Artifact à chaque push.

## Installation rapide sur Android

1. Téléchargez **`ClavierVocalIA-debug.apk`** depuis l'onglet **Releases** de ce dépôt et installez-le sur votre téléphone Android (min. Android 8.0 / API 26).
2. Créez gratuitement une clé API sur [aistudio.google.com/apikey](https://aistudio.google.com/apikey) et copiez-la.
3. Ouvrez **ClavierVocalIA** :
   - Autorisez le **microphone**.
   - Appuyez sur **Coller / Enregistrer**, puis **Tester la clé**.
   - Appuyez sur **Ouvrir les réglages clavier Android** et activez **ClavierVocalIA** en gardant **Gboard** comme clavier principal.
4. Lors des prochaines versions, ouvrez simplement l'application pour télécharger et installer la mise à jour automatiquement par-dessus l'existant.
