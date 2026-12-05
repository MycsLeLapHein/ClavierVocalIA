# ClavierVocalIA

Clavier vocal secondaire natif Android (Kotlin) au thème sombre Gboard, avec dictée continue **maintenir pour parler**, mise en forme automatique des SMS en français via **Gemini 3.5 Flash Lite**, commande vocale d'émojis et **mises à jour automatiques** via GitHub Releases.

## Fonctionnalités (v1.0.7)

- **InputMethodService léger** : aucun service actif en arrière-plan lorsque le clavier est fermé.
- **Thème sombre Gboard** (`#1E1F20`, touches `#2D2E30`, accent `#A8C7FA`).
- **4 commandes essentielles** :
  - **Bouton Micro central** : maintenez appuyé pour parler sans coupure pendant vos pauses puis relâchez pour valider (marge audio 220 ms + retour haptique), ou appui court pour dicter mains libres.
  - **Effacer (`⌫`)** avec répétition sur appui long.
  - **Retour à la ligne (`↵`)** via `KeyEvent.KEYCODE_ENTER`.
  - **Bascule directe vers Gboard (`⌨️`)** en 1 clic via `switchToPreviousInputMethod()`.
- **Correction & mise en paragraphes IA** via `gemini-3.5-flash-lite` (repli 404 automatique sur `gemini-3.1-flash-lite` / `gemini-2.5-flash-lite`) et repli hors ligne instantané (majuscule initiale sur texte brut).
- **Commande vocale d'émojis** : dites **« ajoute émoji ... »** suivi de n'importe quel(s) émoji(s) (ex. *« ajoute émoji cœur violet, reine, bague »* → `💜👑💍`) ; les mentions ordinaires du mot *émoji* ne sont pas modifiées.
- **Mises à jour automatiques dans l'app** : signature debug stable (`app/debug.keystore.b64`), publication automatique en **GitHub Releases** et mise à jour directe à l'ouverture de l'application sans désinstallation.

## Compilation & Releases sur GitHub Actions

1. Poussez ce dépôt sur GitHub (`.github/workflows/build-apk.yml`).
2. GitHub Actions compile automatiquement `ClavierVocalIA-debug.apk` (Ubuntu, Java 17, Gradle 8.7) et le publie à la fois dans **Releases** (pour la mise à jour auto dans l'app) et dans **Actions → Artifacts**.
3. Installez `ClavierVocalIA-debug.apk` une première fois sur Android (API 26+), collez votre clé API Google AI Studio et activez le clavier dans les paramètres système.
