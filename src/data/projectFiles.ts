import JSZip from 'jszip';

import workflowYml from '../../ClavierVocalIA/.github/workflows/build-apk.yml?raw';
import gitignoreRaw from '../../ClavierVocalIA/.gitignore?raw';
import readmeRaw from '../../ClavierVocalIA/README.md?raw';
import settingsGradle from '../../ClavierVocalIA/settings.gradle.kts?raw';
import rootBuildGradle from '../../ClavierVocalIA/build.gradle.kts?raw';
import gradleProperties from '../../ClavierVocalIA/gradle.properties?raw';
import gradlewRaw from '../../ClavierVocalIA/gradlew?raw';
import gradlewBatRaw from '../../ClavierVocalIA/gradlew.bat?raw';
import gradleWrapperProps from '../../ClavierVocalIA/gradle/wrapper/gradle-wrapper.properties?raw';
import appBuildGradle from '../../ClavierVocalIA/app/build.gradle.kts?raw';
import debugKeystoreB64 from '../../ClavierVocalIA/app/debug.keystore.b64?raw';
import proguardRules from '../../ClavierVocalIA/app/proguard-rules.pro?raw';
import androidManifest from '../../ClavierVocalIA/app/src/main/AndroidManifest.xml?raw';
import prefsManagerKt from '../../ClavierVocalIA/app/src/main/java/com/claviervocalia/app/PrefsManager.kt?raw';
import geminiFormatterKt from '../../ClavierVocalIA/app/src/main/java/com/claviervocalia/app/GeminiFormatter.kt?raw';
import appUpdaterKt from '../../ClavierVocalIA/app/src/main/java/com/claviervocalia/app/AppUpdater.kt?raw';
import mainActivityKt from '../../ClavierVocalIA/app/src/main/java/com/claviervocalia/app/MainActivity.kt?raw';
import voiceImeServiceKt from '../../ClavierVocalIA/app/src/main/java/com/claviervocalia/app/VoiceImeService.kt?raw';
import methodXml from '../../ClavierVocalIA/app/src/main/res/xml/method.xml?raw';
import filePathsXml from '../../ClavierVocalIA/app/src/main/res/xml/file_paths.xml?raw';
import activityMainXml from '../../ClavierVocalIA/app/src/main/res/layout/activity_main.xml?raw';
import keyboardViewXml from '../../ClavierVocalIA/app/src/main/res/layout/keyboard_view.xml?raw';
import colorsXml from '../../ClavierVocalIA/app/src/main/res/values/colors.xml?raw';
import stringsXml from '../../ClavierVocalIA/app/src/main/res/values/strings.xml?raw';
import themesXml from '../../ClavierVocalIA/app/src/main/res/values/themes.xml?raw';
import bgKeyDarkXml from '../../ClavierVocalIA/app/src/main/res/drawable/bg_key_dark.xml?raw';
import bgMicIdleXml from '../../ClavierVocalIA/app/src/main/res/drawable/bg_mic_idle.xml?raw';
import bgMicListeningXml from '../../ClavierVocalIA/app/src/main/res/drawable/bg_mic_listening.xml?raw';
import bgMicProcessingXml from '../../ClavierVocalIA/app/src/main/res/drawable/bg_mic_processing.xml?raw';
import bgMicRingXml from '../../ClavierVocalIA/app/src/main/res/drawable/bg_mic_ring.xml?raw';
import bgMicCancelXml from '../../ClavierVocalIA/app/src/main/res/drawable/bg_mic_cancel.xml?raw';
import bgCardSurfaceXml from '../../ClavierVocalIA/app/src/main/res/drawable/bg_card_surface.xml?raw';
import bgInputFieldXml from '../../ClavierVocalIA/app/src/main/res/drawable/bg_input_field.xml?raw';
import icMicXml from '../../ClavierVocalIA/app/src/main/res/drawable/ic_mic.xml?raw';
import icBackspaceXml from '../../ClavierVocalIA/app/src/main/res/drawable/ic_backspace.xml?raw';
import icEnterXml from '../../ClavierVocalIA/app/src/main/res/drawable/ic_enter.xml?raw';
import icKeyboardSwitchXml from '../../ClavierVocalIA/app/src/main/res/drawable/ic_keyboard_switch.xml?raw';
import icLauncherBgXml from '../../ClavierVocalIA/app/src/main/res/drawable/ic_launcher_background.xml?raw';
import icLauncherFgXml from '../../ClavierVocalIA/app/src/main/res/drawable/ic_launcher_foreground.xml?raw';
import mipmapLauncherXml from '../../ClavierVocalIA/app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml?raw';
import mipmapLauncherRoundXml from '../../ClavierVocalIA/app/src/main/res/mipmap-anydpi-v26/ic_launcher_round.xml?raw';

export type FileCategory =
  | 'actions'
  | 'gradle'
  | 'kotlin'
  | 'manifest'
  | 'resources';

export interface ProjectFile {
  path: string;
  category: FileCategory;
  language: string;
  summary: string;
  content: string;
  executable?: boolean;
}

export const CATEGORY_LABELS: Record<FileCategory | 'all', string> = {
  all: 'Tous les fichiers',
  actions: 'GitHub Actions',
  gradle: 'Gradle & Wrapper',
  kotlin: 'Code Kotlin',
  manifest: 'Manifest & IME',
  resources: 'Ressources XML',
};

export const GEMINI_SYSTEM_PROMPT =
  "Tu es un correcteur de dictée vocale pour SMS en français. Corrige l'orthographe et la grammaire, ajoute toute la ponctuation nécessaire (majuscules, virgules, points, points d'interrogation et d'exclamation). Structure le message en sautant une ligne (\\n) à chaque fois que le propos change d'idée ou de sujet distinct pour rendre le SMS aéré et lisible. Commande vocale d'émojis : uniquement lorsque l'utilisateur dit explicitement « ajoute émoji » (ou « ajouter émoji », « ajoute un émoji », « ajoute des émojis ») suivi d'une ou plusieurs descriptions d'émojis (n'importe quel émoji existant), remplace uniquement cette commande et les descriptions qui la suivent par le ou les vrais émojis correspondants (ex : « ajoute émoji cœur violet, reine, bague » -> « 💜👑💍 ») sans écrire les mots de la commande. Si le mot « émoji » est utilisé normalement dans une phrase sans la commande « ajoute émoji » (ex : « j'ai vu ton émoji »), garde le texte tel quel et n'ajoute aucun émoji. Garde exactement le sens, le ton et les autres mots de l'utilisateur. Renvoie uniquement le texte final corrigé, sans guillemets ni commentaire.";

export const PROJECT_FILES: ProjectFile[] = [
  {
    path: '.github/workflows/build-apk.yml',
    category: 'actions',
    language: 'YAML',
    summary: 'Workflow Ubuntu + Java 17 + Gradle 8.7 compilant app-debug.apk en artefact téléchargeable.',
    content: workflowYml,
  },
  {
    path: 'app/src/main/java/com/claviervocalia/app/VoiceImeService.kt',
    category: 'kotlin',
    language: 'Kotlin',
    summary: 'Service clavier léger (InputMethodService), dictée fr-FR, appel Gemini et bascule Gboard en 1 clic.',
    content: voiceImeServiceKt,
  },
  {
    path: 'app/src/main/java/com/claviervocalia/app/GeminiFormatter.kt',
    category: 'kotlin',
    language: 'Kotlin',
    summary: 'Client HTTP OkHttp vers gemini-3.5-flash-lite (avec repli 404 automatique), test de clé et mode hors ligne.',
    content: geminiFormatterKt,
  },
  {
    path: 'app/src/main/java/com/claviervocalia/app/AppUpdater.kt',
    category: 'kotlin',
    language: 'Kotlin',
    summary: 'Vérification automatique des GitHub Releases, téléchargement avec progression et installation APK via FileProvider.',
    content: appUpdaterKt,
  },
  {
    path: 'app/src/main/java/com/claviervocalia/app/MainActivity.kt',
    category: 'kotlin',
    language: 'Kotlin',
    summary: 'Écran de configuration français : mise à jour auto, micro, clé API et réglages clavier.',
    content: mainActivityKt,
  },
  {
    path: 'app/src/main/java/com/claviervocalia/app/PrefsManager.kt',
    category: 'kotlin',
    language: 'Kotlin',
    summary: 'Stockage local de la clé API Gemini et des paramètres GitHub dans SharedPreferences.',
    content: prefsManagerKt,
  },
  {
    path: 'app/src/main/AndroidManifest.xml',
    category: 'manifest',
    language: 'XML',
    summary: 'Permissions RECORD_AUDIO/INTERNET/REQUEST_INSTALL_PACKAGES, FileProvider, MainActivity et VoiceImeService.',
    content: androidManifest,
  },
  {
    path: 'app/src/main/res/xml/method.xml',
    category: 'manifest',
    language: 'XML',
    summary: 'Déclaration IME avec supportsSwitchingToNextInputMethod="true" et sous-type vocal fr_FR.',
    content: methodXml,
  },
  {
    path: 'app/src/main/res/xml/file_paths.xml',
    category: 'manifest',
    language: 'XML',
    summary: 'Chemin cache FileProvider utilisé pour lancer la mise à jour APK dans l\'application.',
    content: filePathsXml,
  },
  {
    path: 'settings.gradle.kts',
    category: 'gradle',
    language: 'Kotlin DSL',
    summary: 'Déclaration des dépôts Google/MavenCentral et du module :app.',
    content: settingsGradle,
  },
  {
    path: 'build.gradle.kts',
    category: 'gradle',
    language: 'Kotlin DSL',
    summary: 'Plugins racine Android Gradle Plugin 8.5.2 et Kotlin Android 1.9.24.',
    content: rootBuildGradle,
  },
  {
    path: 'app/build.gradle.kts',
    category: 'gradle',
    language: 'Kotlin DSL',
    summary: 'Configuration Android SDK 34 (minSdk 26), signature debug stable (PKCS12), OkHttp et Coroutines.',
    content: appBuildGradle,
  },
  {
    path: 'app/debug.keystore.b64',
    category: 'gradle',
    language: 'Base64',
    summary: 'Certificat de signature debug fixe (encodé texte) pour permettre les mises à jour sans désinstallation.',
    content: debugKeystoreB64,
  },
  {
    path: 'gradle.properties',
    category: 'gradle',
    language: 'Properties',
    summary: 'Paramètres JVM, AndroidX et encodage UTF-8.',
    content: gradleProperties,
  },
  {
    path: 'gradle/wrapper/gradle-wrapper.properties',
    category: 'gradle',
    language: 'Properties',
    summary: 'Distribution officielle Gradle 8.7-bin.zip.',
    content: gradleWrapperProps,
  },
  {
    path: 'gradlew',
    category: 'gradle',
    language: 'Shell',
    summary: 'Script wrapper Gradle POSIX pour Ubuntu / GitHub Actions (exécutable 755).',
    content: gradlewRaw,
    executable: true,
  },
  {
    path: 'gradlew.bat',
    category: 'gradle',
    language: 'Batch',
    summary: 'Script wrapper Gradle pour Windows.',
    content: gradlewBatRaw,
  },
  {
    path: 'app/proguard-rules.pro',
    category: 'gradle',
    language: 'ProGuard',
    summary: 'Règles de conservation OkHttp / annotations.',
    content: proguardRules,
  },
  {
    path: '.gitignore',
    category: 'gradle',
    language: 'Git',
    summary: 'Exclusions standards Android / Gradle.',
    content: gitignoreRaw,
  },
  {
    path: 'README.md',
    category: 'gradle',
    language: 'Markdown',
    summary: 'Présentation synthétique du dépôt ClavierVocalIA.',
    content: readmeRaw,
  },
  {
    path: 'app/src/main/res/layout/keyboard_view.xml',
    category: 'resources',
    language: 'XML',
    summary: 'Interface clavier sombre 248dp : Micro central, statut, Effacer, Entrée et Bascule Gboard.',
    content: keyboardViewXml,
  },
  {
    path: 'app/src/main/res/layout/activity_main.xml',
    category: 'resources',
    language: 'XML',
    summary: 'Mise en page sombre Material 3 de l\'écran de configuration en français.',
    content: activityMainXml,
  },
  {
    path: 'app/src/main/res/values/colors.xml',
    category: 'resources',
    language: 'XML',
    summary: 'Palette sombre Gboard (#1E1F20, #2D2E30, #A8C7FA) et couleurs d\'état.',
    content: colorsXml,
  },
  {
    path: 'app/src/main/res/values/strings.xml',
    category: 'resources',
    language: 'XML',
    summary: 'Toutes les chaînes françaises de l\'application et du clavier vocal.',
    content: stringsXml,
  },
  {
    path: 'app/src/main/res/values/themes.xml',
    category: 'resources',
    language: 'XML',
    summary: 'Thème sombre Material 3 sans barre d\'action.',
    content: themesXml,
  },
  {
    path: 'app/src/main/res/drawable/bg_key_dark.xml',
    category: 'resources',
    language: 'XML',
    summary: 'Fond de touche sombre avec effet ripple.',
    content: bgKeyDarkXml,
  },
  {
    path: 'app/src/main/res/drawable/bg_mic_idle.xml',
    category: 'resources',
    language: 'XML',
    summary: 'Bouton micro circulaire au repos (#2D2E30 + contour #A8C7FA).',
    content: bgMicIdleXml,
  },
  {
    path: 'app/src/main/res/drawable/bg_mic_listening.xml',
    category: 'resources',
    language: 'XML',
    summary: 'Bouton micro circulaire actif en bleu #A8C7FA.',
    content: bgMicListeningXml,
  },
  {
    path: 'app/src/main/res/drawable/bg_mic_processing.xml',
    category: 'resources',
    language: 'XML',
    summary: 'Bouton micro pendant la mise en forme IA.',
    content: bgMicProcessingXml,
  },
  {
    path: 'app/src/main/res/drawable/bg_mic_ring.xml',
    category: 'resources',
    language: 'XML',
    summary: 'Anneau visuel circulaire réactif au volume de la voix.',
    content: bgMicRingXml,
  },
  {
    path: 'app/src/main/res/drawable/bg_mic_cancel.xml',
    category: 'resources',
    language: 'XML',
    summary: 'Fond circulaire rouge lors du glissement vers la gauche pour annuler.',
    content: bgMicCancelXml,
  },
  {
    path: 'app/src/main/res/drawable/bg_card_surface.xml',
    category: 'resources',
    language: 'XML',
    summary: 'Surface de section sombre pour MainActivity.',
    content: bgCardSurfaceXml,
  },
  {
    path: 'app/src/main/res/drawable/bg_input_field.xml',
    category: 'resources',
    language: 'XML',
    summary: 'Champ de saisie sombre bordé pour la clé API et le test SMS.',
    content: bgInputFieldXml,
  },
  {
    path: 'app/src/main/res/drawable/ic_mic.xml',
    category: 'resources',
    language: 'XML',
    summary: 'Icône vectorielle Microphone.',
    content: icMicXml,
  },
  {
    path: 'app/src/main/res/drawable/ic_backspace.xml',
    category: 'resources',
    language: 'XML',
    summary: 'Icône vectorielle Effacer (⌫).',
    content: icBackspaceXml,
  },
  {
    path: 'app/src/main/res/drawable/ic_enter.xml',
    category: 'resources',
    language: 'XML',
    summary: 'Icône vectorielle Retour à la ligne (↵).',
    content: icEnterXml,
  },
  {
    path: 'app/src/main/res/drawable/ic_keyboard_switch.xml',
    category: 'resources',
    language: 'XML',
    summary: 'Icône vectorielle Basculer vers Gboard (⌨️).',
    content: icKeyboardSwitchXml,
  },
  {
    path: 'app/src/main/res/drawable/ic_launcher_background.xml',
    category: 'resources',
    language: 'XML',
    summary: 'Arrière-plan adaptatif de l\'icône d\'application (#1E1F20).',
    content: icLauncherBgXml,
  },
  {
    path: 'app/src/main/res/drawable/ic_launcher_foreground.xml',
    category: 'resources',
    language: 'XML',
    summary: 'Premier plan vectoriel de l\'icône ClavierVocalIA.',
    content: icLauncherFgXml,
  },
  {
    path: 'app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml',
    category: 'resources',
    language: 'XML',
    summary: 'Icône adaptative principale Android (API 26+).',
    content: mipmapLauncherXml,
  },
  {
    path: 'app/src/main/res/mipmap-anydpi-v26/ic_launcher_round.xml',
    category: 'resources',
    language: 'XML',
    summary: 'Icône adaptative ronde Android (API 26+).',
    content: mipmapLauncherRoundXml,
  },
];

export const PROJECT_TREE_ASCII = `ClavierVocalIA/
├── .github/
│   └── workflows/
│       └── build-apk.yml
├── .gitignore
├── README.md
├── build.gradle.kts
├── gradle.properties
├── gradlew
├── gradlew.bat
├── settings.gradle.kts
├── gradle/
│   └── wrapper/
│       └── gradle-wrapper.properties
└── app/
    ├── build.gradle.kts
    ├── proguard-rules.pro
    └── src/
        └── main/
            ├── AndroidManifest.xml
            ├── java/
            │   └── com/
            │       └── claviervocalia/
            │           └── app/
            │               ├── GeminiFormatter.kt
            │               ├── MainActivity.kt
            │               ├── PrefsManager.kt
            │               └── VoiceImeService.kt
            └── res/
                ├── drawable/
                │   ├── bg_card_surface.xml
                │   ├── bg_input_field.xml
                │   ├── bg_key_dark.xml
                │   ├── bg_mic_idle.xml
                │   ├── bg_mic_listening.xml
                │   ├── bg_mic_processing.xml
                │   ├── ic_backspace.xml
                │   ├── ic_enter.xml
                │   ├── ic_keyboard_switch.xml
                │   ├── ic_launcher_background.xml
                │   ├── ic_launcher_foreground.xml
                │   └── ic_mic.xml
                ├── layout/
                │   ├── activity_main.xml
                │   └── keyboard_view.xml
                ├── mipmap-anydpi-v26/
                │   ├── ic_launcher.xml
                │   └── ic_launcher_round.xml
                ├── values/
                │   ├── colors.xml
                │   ├── strings.xml
                │   └── themes.xml
                └── xml/
                    └── method.xml`;

export async function downloadProjectZip(): Promise<void> {
  const zip = new JSZip();

  for (const file of PROJECT_FILES) {
    zip.file(file.path, file.content, {
      unixPermissions: file.executable ? '755' : '644',
    });
  }

  const blob = await zip.generateAsync({
    type: 'blob',
    platform: 'UNIX',
  });

  const url = URL.createObjectURL(blob);
  const anchor = document.createElement('a');
  anchor.href = url;
  anchor.download = 'ClavierVocalIA.zip';
  document.body.appendChild(anchor);
  anchor.click();
  document.body.removeChild(anchor);
  URL.revokeObjectURL(url);
}
