# ClavierVocalIA

Clavier vocal secondaire natif Android (Kotlin) avec mise en forme automatique des SMS en français via **Gemini 3.5 Flash Lite**.

## Fonctionnalités

- **InputMethodService léger** : aucun service actif en arrière-plan lorsque le clavier est fermé.
- **Thème sombre Gboard** (`#1E1F20`, touches `#2D2E30`, accent `#A8C7FA`).
- **4 commandes essentielles** : bouton central Micro (`fr-FR`), Effacer (`⌫`), Retour à la ligne (`↵`), et bascule directe en 1 clic vers Gboard (`⌨️`).
- **Correction & mise en paragraphes IA** via `gemini-3.5-flash-lite` avec repli hors connexion automatique (majuscule initiale sur texte brut).
- **Compilation APK automatique** via GitHub Actions (`.github/workflows/build-apk.yml`) sans installer Android Studio.

## Compilation sur GitHub Actions

1. Poussez ce dépôt sur GitHub (privé ou public).
2. Ouvrez l'onglet **Actions** → **Compiler ClavierVocalIA (APK Debug)**.
3. Téléchargez l'artefact **ClavierVocalIA-debug-apk** et installez `app-debug.apk` sur votre téléphone Android.
