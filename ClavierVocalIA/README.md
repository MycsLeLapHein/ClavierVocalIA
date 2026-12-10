# ClavierVocalIA

Clavier vocal secondaire natif Android (Kotlin) au thème sombre Gboard, avec capture audio silencieuse **maintenir pour parler**, **glisser pour annuler**, mise en forme automatique des SMS en français via **Gemini 3.5 Flash Lite**, **dictionnaire personnel privé**, commande vocale d'émojis et **mises à jour automatiques** via GitHub Releases.

## Fonctionnalités (v1.0.9)

- **InputMethodService léger** : aucun service actif en arrière-plan lorsque le clavier est fermé.
- **Thème sombre Gboard** (`#1E1F20`, touches `#2D2E30`, accent `#A8C7FA`).
- **4 commandes essentielles** :
  - **Bouton Micro central (capture audio directe silencieuse)** : maintenez appuyé pour enregistrer en continu en AAC sans aucun bip « ding/dong » ni coupure pendant vos pauses (chronomètre en direct + anneau visuel réactif à la voix), **glissez vers la gauche pour annuler** sans rien envoyer, ou relâchez pour envoyer l'audio directement à Gemini ; un appui court permet aussi la dictée mains libres.
  - **Effacer (`⌫`)** avec répétition sur appui long.
  - **Retour à la ligne (`↵`)** via `KeyEvent.KEYCODE_ENTER`.
  - **Bascule directe vers Gboard (`⌨️`)** en 1 clic via `switchToPreviousInputMethod()`.
- **Transcription, correction & mise en paragraphes IA** via `gemini-3.5-flash-lite` (repli 404 automatique sur `gemini-3.1-flash-lite` / `gemini-2.5-flash-lite`), **dictionnaire personnel privé** (stocké localement dans l'app) et repli hors ligne via `SpeechRecognizer` local.
- **Commande vocale d'émojis** : dites **« ajoute émoji ... »** suivi de n'importe quel(s) émoji(s) (ex. *« ajoute émoji cœur violet, reine, bague »* → `💜👑💍`) ; les mentions ordinaires du mot *émoji* ne sont pas modifiées.
- **Mises à jour automatiques dans l'app** : APK release signé avec une clé privée gardée dans les Secrets GitHub (jamais dans le dépôt), publication automatique en **GitHub Releases** et mise à jour directe à l'ouverture de l'application sans désinstallation.

## Compilation & Releases sur GitHub Actions

1. Poussez ce dépôt sur GitHub (`.github/workflows/build-apk.yml`).
2. GitHub Actions compile automatiquement `ClavierVocalIA.apk` (release signé) (Ubuntu, Java 17, Gradle 8.7) et le publie à la fois dans **Releases** (pour la mise à jour auto dans l'app) et dans **Actions → Artifacts**.
3. Installez `ClavierVocalIA.apk` une première fois sur Android (API 26+), collez votre clé API Google AI Studio, ajoutez vos éventuels mots personnalisés et activez le clavier dans les paramètres système.
