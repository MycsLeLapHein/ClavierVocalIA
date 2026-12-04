import { useState } from 'react';
import { Check, Copy } from 'lucide-react';
import { PROJECT_TREE_ASCII } from '../data/projectFiles';

type BrandTab = 'pixel' | 'samsung' | 'xiaomi';

interface BrandGuide {
  id: BrandTab;
  name: string;
  subtitle: string;
  enableKeyboardSteps: string[];
  enableNavButtonSteps: string[];
  tip: string;
}

const BRAND_GUIDES: Record<BrandTab, BrandGuide> = {
  pixel: {
    id: 'pixel',
    name: 'Android pur / Pixel',
    subtitle: 'Google Pixel, Nokia, Motorola, Sony, Android Stock (Android 12 à 15)',
    enableKeyboardSteps: [
      'Ouvrez l\'application ClavierVocalIA puis appuyez sur « Ouvrir les réglages clavier Android » (ou ouvrez Paramètres → Système → Clavier → Clavier à l\'écran).',
      'Activez l\'interrupteur en face de ClavierVocalIA, puis validez le message d\'avertissement standard Android en appuyant sur OK.',
      'Laissez Gboard activé comme clavier principal : ClavierVocalIA fonctionne en clavier secondaire à la demande.',
    ],
    enableNavButtonSteps: [
      'Sur Android pur / Pixel, le bouton rapide de changement de clavier (petite icône clavier tout en bas à droite de l\'écran) apparaît automatiquement dès que 2 claviers sont activés et qu\'un clavier est ouvert.',
      'Si vous utilisez la navigation par gestes et ne le voyez pas : ouvrez Paramètres → Système → Mode de navigation → Navigation par gestes (icône engrenage) et vérifiez que le masquage de la barre inférieure est désactivé.',
      'Lorsque vous êtes dans Google Messages ou WhatsApp avec Gboard ouvert : un simple appui sur l\'icône clavier tout en bas à droite bascule instantanément sur ClavierVocalIA. Pour revenir à Gboard, touchez le bouton ⌨️ en bas à gauche de ClavierVocalIA.',
    ],
    tip: 'Astuce Pixel : un appui court sur l\'icône en bas à droite bascule directement au clavier suivant sans ouvrir de fenêtre pop-up grâce à supportsSwitchingToNextInputMethod="true".',
  },
  samsung: {
    id: 'samsung',
    name: 'Samsung One UI',
    subtitle: 'Galaxy S, Galaxy A, Galaxy Z (One UI 5, 6 et 7)',
    enableKeyboardSteps: [
      'Ouvrez ClavierVocalIA puis appuyez sur « Ouvrir les réglages clavier Android » (ou allez dans Paramètres → Gestion globale → Liste des claviers et clavier par défaut).',
      'Activez l\'interrupteur ClavierVocalIA et confirmez sur OK.',
      'Vérifiez que « Clavier par défaut » reste réglé sur Gboard (ou Clavier Samsung selon votre habitude).',
    ],
    enableNavButtonSteps: [
      'Dans le même écran Paramètres → Gestion globale → Liste des claviers et clavier par défaut, activez l\'option « Bouton Clavier dans la barre de navigation ».',
      'Si la barre de navigation est masquée : ouvrez Paramètres → Affichage → Barre de navigation et vérifiez que « Afficher le bouton pour masquer le clavier » est bien activé.',
      'Dès qu\'un champ SMS est ouvert, une petite icône clavier s\'affiche tout en bas à droite (ou à gauche selon votre réglage One UI). Un appui dessus bascule vers ClavierVocalIA ; un appui sur ⌨️ en bas à gauche de ClavierVocalIA vous ramène immédiatement à Gboard.',
    ],
    tip: 'Sur Samsung One UI 6+, un appui court sur le bouton clavier de la barre de navigation peut ouvrir le sélecteur ; dans ClavierVocalIA, la touche ⌨️ en bas à gauche renvoie toujours à Gboard en 1 clic direct.',
  },
  xiaomi: {
    id: 'xiaomi',
    name: 'Xiaomi / HyperOS / Redmi',
    subtitle: 'Xiaomi, Redmi, POCO (MIUI 13/14 et HyperOS 1/2)',
    enableKeyboardSteps: [
      'Ouvrez ClavierVocalIA puis appuyez sur « Ouvrir les réglages clavier Android » (ou ouvrez Paramètres → Paramètres supplémentaires → Langues et saisie → Gérer les claviers).',
      'Activez l\'interrupteur ClavierVocalIA puis appuyez sur OK pour confirmer.',
      'Dans Paramètres supplémentaires → Langues et saisie → Clavier actuel, gardez Gboard par défaut.',
    ],
    enableNavButtonSteps: [
      'Ouvrez Paramètres → Écran d\'accueil → Navigation système.',
      'Si vous utilisez les Gestes, désactivez « Masquer l\'indicateur plein écran » (la barre fine en bas doit être visible pour que le bouton clavier puisse apparaître à droite).',
      'Ouvrez ensuite Paramètres → Paramètres supplémentaires → Langues et saisie → Gérer les claviers et assurez-vous que l\'option d\'affichage du sélecteur de clavier dans la barre de navigation est active (automatique dès que l\'indicateur plein écran est affiché).',
      'Touchez l\'icône clavier tout en bas à droite de l\'écran pour ouvrir ClavierVocalIA en un geste, puis touchez ⌨️ en bas à gauche pour revenir instantanément sur Gboard.',
    ],
    tip: 'Sur HyperOS, si la dictée vocale ne démarre pas la première fois, vérifiez dans Paramètres → Applications → Gérer les applications → ClavierVocalIA → Autorisations que « Microphone » est bien sur « Autoriser uniquement si l\'appli est en cours d\'utilisation ».',
  },
};

export default function InstallationGuide() {
  const [selectedBrand, setSelectedBrand] = useState<BrandTab>('pixel');
  const [completedSteps, setCompletedSteps] = useState<Record<string, boolean>>({});
  const [copiedCmd, setCopiedCmd] = useState(false);

  const toggleStep = (key: string) => {
    setCompletedSteps((prev) => ({ ...prev, [key]: !prev[key] }));
  };

  const gitPushCommands = `git init
git add .
git commit -m "Initialisation ClavierVocalIA"
git branch -M main
git remote add origin https://github.com/VOTRE-PSEUDO/ClavierVocalIA.git
git push -u origin main`;

  const copyGitCommands = async () => {
    try {
      await navigator.clipboard.writeText(gitPushCommands);
      setCopiedCmd(true);
      window.setTimeout(() => setCopiedCmd(false), 1800);
    } catch {
      // Ignore
    }
  };

  const brand = BRAND_GUIDES[selectedBrand];

  return (
    <section id="guide" className="py-16 border-t border-black/8">
      <div className="max-w-[1200px] mx-auto px-6">
        {/* Section Title */}
        <div className="max-w-2xl pb-12">
          <p className="text-xs font-medium text-[#52525B] mb-2">
            Tutoriel débutant · Aucune installation d&apos;Android Studio requise
          </p>
          <h2 className="font-serif text-3xl md:text-4xl font-semibold tracking-tight text-[#18181B]">
            Guide d&apos;installation complet de A à Z
          </h2>
          <p className="mt-3 text-[15px] leading-relaxed text-[#52525B]">
            Suivez les quatre étapes ci-dessous dans l&apos;ordre exact. Chaque étape indique
            précisément où cliquer, depuis la création du dépôt GitHub jusqu&apos;au basculement en
            un clic sur votre smartphone Android.
          </p>
        </div>

        <div className="divide-y divide-black/10">
          {/* ÉTAPE A */}
          <article className="py-10 first:pt-0 grid grid-cols-1 lg:grid-cols-12 gap-8">
            <div className="lg:col-span-4">
              <div className="flex items-center justify-between gap-3">
                <span className="font-mono text-xs text-[#52525B] tabular-nums">Étape A</span>
                <button
                  type="button"
                  onClick={() => toggleStep('A')}
                  className={`text-xs font-medium transition-colors duration-150 cursor-pointer ${
                    completedSteps['A'] ? 'text-[#15803D]' : 'text-[#52525B] hover:text-[#18181B]'
                  }`}
                >
                  {completedSteps['A'] ? 'Terminée' : 'Marquer comme faite'}
                </button>
              </div>
              <h3 className="mt-2 font-serif text-2xl font-semibold text-[#18181B]">
                Créer le dépôt privé sur GitHub et y déposer les fichiers
              </h3>
              <p className="mt-2 text-sm leading-relaxed text-[#52525B]">
                Durée estimée : 3 minutes. Vous pouvez tout envoyer depuis votre navigateur ou via
                Git.
              </p>
            </div>

            <div className="lg:col-span-8 space-y-6 text-[15px] leading-relaxed text-[#27272A]">
              <ol className="space-y-4 list-decimal pl-5">
                <li>
                  Connectez-vous sur <span className="font-mono text-[13.5px]">github.com</span>{' '}
                  (créez un compte gratuit si besoin), puis cliquez sur le bouton{' '}
                  <strong className="font-semibold text-[#18181B]">+</strong> en haut à droite →{' '}
                  <strong className="font-semibold text-[#18181B]">New repository</strong>.
                </li>
                <li>
                  Dans <strong className="font-semibold text-[#18181B]">Repository name</strong>,
                  tapez exactement{' '}
                  <span className="font-mono text-[13.5px] bg-[#F4F3EF] px-1.5 py-0.5 rounded">
                    ClavierVocalIA
                  </span>
                  . Sélectionnez{' '}
                  <strong className="font-semibold text-[#18181B]">Private</strong> (dépôt privé),
                  ne cochez rien d&apos;autre, puis cliquez sur{' '}
                  <strong className="font-semibold text-[#18181B]">Create repository</strong>.
                </li>
                <li>
                  Cliquez sur le bouton{' '}
                  <strong className="font-semibold text-[#18181B]">Télécharger le ZIP</strong> en
                  haut de cette page, puis décompressez{' '}
                  <span className="font-mono text-[13.5px]">ClavierVocalIA.zip</span> dans un
                  dossier sur votre PC.
                </li>
                <li>
                  <strong className="font-semibold text-[#18181B]">
                    Méthode la plus fiable (conserve le dossier caché .github) :
                  </strong>{' '}
                  sur la page de votre nouveau dépôt vide, cliquez sur le lien bleu{' '}
                  <strong className="font-semibold text-[#18181B]">
                    uploading an existing file
                  </strong>
                  . Affichez les fichiers cachés dans votre explorateur Windows/Mac (Ctrl+H sur
                  Linux, Cmd+Maj+. sur Mac, ou Affichage → Éléments masqués sur Windows),
                  sélectionnez <strong>tout le contenu</strong> du dossier décompressé (y compris le
                  dossier <span className="font-mono text-[13px]">.github</span>), glissez-le dans
                  la zone GitHub, puis cliquez sur{' '}
                  <strong className="font-semibold text-[#18181B]">Commit changes</strong>.
                </li>
                <li>
                  <strong className="font-semibold text-[#18181B]">
                    Alternative en ligne de commande (si Git est installé) :
                  </strong>{' '}
                  ouvrez un terminal dans le dossier décompressé et collez ces commandes :
                </li>
              </ol>

              <div className="rounded-lg bg-[#18181B] text-[#F4F4F5] overflow-hidden">
                <div className="flex items-center justify-between px-4 py-2 border-b border-white/10 text-xs text-[#A1A1AA]">
                  <span className="font-mono">Terminal (dossier ClavierVocalIA)</span>
                  <button
                    type="button"
                    onClick={copyGitCommands}
                    className="inline-flex items-center gap-1.5 text-[#A8C7FA] hover:underline cursor-pointer"
                  >
                    {copiedCmd ? <Check className="w-3.5 h-3.5" /> : <Copy className="w-3.5 h-3.5" />}
                    {copiedCmd ? 'Copié' : 'Copier'}
                  </button>
                </div>
                <pre className="p-4 text-xs font-mono leading-relaxed overflow-x-auto">
                  {gitPushCommands}
                </pre>
              </div>

              <details className="rounded-lg bg-[#F4F3EF] border border-black/8">
                <summary className="px-4 py-3 text-sm font-medium text-[#18181B] cursor-pointer select-none">
                  Vérifier l&apos;arborescence exacte attendue à la racine du dépôt GitHub
                </summary>
                <pre className="px-4 pb-4 pt-2 text-xs font-mono leading-relaxed text-[#27272A] overflow-x-auto border-t border-black/8">
                  {PROJECT_TREE_ASCII}
                </pre>
              </details>
            </div>
          </article>

          {/* ÉTAPE B */}
          <article className="py-10 grid grid-cols-1 lg:grid-cols-12 gap-8">
            <div className="lg:col-span-4">
              <div className="flex items-center justify-between gap-3">
                <span className="font-mono text-xs text-[#52525B] tabular-nums">Étape B</span>
                <button
                  type="button"
                  onClick={() => toggleStep('B')}
                  className={`text-xs font-medium transition-colors duration-150 cursor-pointer ${
                    completedSteps['B'] ? 'text-[#15803D]' : 'text-[#52525B] hover:text-[#18181B]'
                  }`}
                >
                  {completedSteps['B'] ? 'Terminée' : 'Marquer comme faite'}
                </button>
              </div>
              <h3 className="mt-2 font-serif text-2xl font-semibold text-[#18181B]">
                Compiler et installer l&apos;APK depuis GitHub Actions
              </h3>
              <p className="mt-2 text-sm leading-relaxed text-[#52525B]">
                Durée estimée : 2 à 4 minutes de compilation automatique sur les serveurs Ubuntu de
                GitHub.
              </p>
            </div>

            <div className="lg:col-span-8 space-y-5 text-[15px] leading-relaxed text-[#27272A]">
              <ol className="space-y-4 list-decimal pl-5">
                <li>
                  Sur la page de votre dépôt GitHub, cliquez sur l&apos;onglet{' '}
                  <strong className="font-semibold text-[#18181B]">Actions</strong> dans la barre
                  horizontale du haut.
                </li>
                <li>
                  Vous verrez une exécution en cours (point jaune tournant) nommée{' '}
                  <strong className="font-semibold text-[#18181B]">
                    Compiler ClavierVocalIA (APK Debug)
                  </strong>
                  . Si rien n&apos;a démarré automatiquement, cliquez à gauche sur{' '}
                  <em>Compiler ClavierVocalIA (APK Debug)</em> puis sur{' '}
                  <strong className="font-semibold text-[#18181B]">Run workflow</strong> →{' '}
                  <strong className="font-semibold text-[#18181B]">Run workflow</strong>.
                </li>
                <li>
                  Attendez 2 à 3 minutes jusqu&apos;à ce que la coche devienne{' '}
                  <strong className="font-semibold text-[#15803D]">verte</strong>. Le workflow
                  installe automatiquement Java 17, Gradle 8.7, génère{' '}
                  <span className="font-mono text-[13px]">gradle-wrapper.jar</span> si absent, et
                  lance <span className="font-mono text-[13px]">./gradlew assembleDebug</span>.
                </li>
                <li>
                  Cliquez sur le titre de l&apos;exécution verte, descendez tout en bas jusqu&apos;à
                  la section <strong className="font-semibold text-[#18181B]">Artifacts</strong>, et
                  cliquez sur{' '}
                  <strong className="font-semibold text-[#18181B]">ClavierVocalIA-debug-apk</strong>{' '}
                  pour télécharger le fichier ZIP directement depuis votre téléphone Android (en vous
                  connectant à GitHub dans Chrome sur mobile) ou depuis votre PC puis transféré par
                  câble / Google Drive.
                </li>
                <li>
                  Sur votre téléphone Android, ouvrez l&apos;application{' '}
                  <strong className="font-semibold text-[#18181B]">Fichiers</strong> (ou Mes
                  fichiers) → dossier <strong className="font-semibold text-[#18181B]">Téléchargements</strong>,
                  appuyez sur <span className="font-mono text-[13px]">ClavierVocalIA-debug-apk.zip</span>{' '}
                  pour l&apos;extraire, puis appuyez sur{' '}
                  <span className="font-mono text-[13px]">app-debug.apk</span>.
                </li>
                <li>
                  <strong className="font-semibold text-[#18181B]">
                    Autoriser les « Sources inconnues » :
                  </strong>{' '}
                  Android affiche un message de sécurité indiquant que votre navigateur ou
                  gestionnaire de fichiers n&apos;est pas autorisé à installer des applis inconnues.
                  Appuyez sur <strong className="font-semibold text-[#18181B]">Paramètres</strong>,
                  activez l&apos;interrupteur{' '}
                  <strong className="font-semibold text-[#18181B]">
                    Autoriser à partir de cette source
                  </strong>
                  , revenez en arrière, puis appuyez sur{' '}
                  <strong className="font-semibold text-[#18181B]">Installer</strong> (si Google
                  Play Protect demande confirmation car l&apos;APK vient de votre propre compilation
                  privée, choisissez <em>Plus de détails → Installer quand même</em>).
                </li>
              </ol>
            </div>
          </article>

          {/* ÉTAPE C */}
          <article className="py-10 grid grid-cols-1 lg:grid-cols-12 gap-8">
            <div className="lg:col-span-4">
              <div className="flex items-center justify-between gap-3">
                <span className="font-mono text-xs text-[#52525B] tabular-nums">Étape C</span>
                <button
                  type="button"
                  onClick={() => toggleStep('C')}
                  className={`text-xs font-medium transition-colors duration-150 cursor-pointer ${
                    completedSteps['C'] ? 'text-[#15803D]' : 'text-[#52525B] hover:text-[#18181B]'
                  }`}
                >
                  {completedSteps['C'] ? 'Terminée' : 'Marquer comme faite'}
                </button>
              </div>
              <h3 className="mt-2 font-serif text-2xl font-semibold text-[#18181B]">
                Créer gratuitement votre clé API Google Gemini
              </h3>
              <p className="mt-2 text-sm leading-relaxed text-[#52525B]">
                Durée estimée : 2 minutes. Aucune carte bancaire requise pour le niveau gratuit de
                Google AI Studio.
              </p>
            </div>

            <div className="lg:col-span-8 space-y-5 text-[15px] leading-relaxed text-[#27272A]">
              <ol className="space-y-4 list-decimal pl-5">
                <li>
                  Sur votre téléphone (ou votre PC), ouvrez{' '}
                  <span className="font-mono text-[13.5px] bg-[#F4F3EF] px-1.5 py-0.5 rounded">
                    https://aistudio.google.com/apikey
                  </span>{' '}
                  et connectez-vous avec votre compte Google habituel.
                </li>
                <li>
                  Dans le menu de gauche ou en haut à droite, cliquez sur{' '}
                  <strong className="font-semibold text-[#18181B]">Get API key</strong> puis sur le
                  bouton <strong className="font-semibold text-[#18181B]">Create API key</strong>.
                </li>
                <li>
                  Sélectionnez un projet par défaut (ou créez-en un en 1 clic si proposé), puis
                  cliquez sur <strong className="font-semibold text-[#18181B]">Copy</strong> à côté
                  de la clé qui commence par{' '}
                  <span className="font-mono text-[13.5px]">AIzaSy...</span>.
                </li>
                <li>
                  Ouvrez l&apos;application{' '}
                  <strong className="font-semibold text-[#18181B]">ClavierVocalIA</strong> sur votre
                  téléphone Android :
                  <ul className="mt-2 space-y-1.5 list-disc pl-5 text-[14.5px] text-[#3F3F46]">
                    <li>
                      Dans le bloc <strong>1. Autorisation Microphone</strong>, appuyez sur{' '}
                      <strong>Autoriser le microphone</strong> puis choisissez{' '}
                      <em>Lorsque vous utilisez l&apos;appli</em>.
                    </li>
                    <li>
                      Dans le bloc <strong>2. Clé API Google Gemini</strong>, appuyez directement
                      sur <strong>Coller / Enregistrer</strong> (l&apos;application lit votre
                      presse-papiers et sauvegarde la clé localement dans SharedPreferences).
                    </li>
                    <li>
                      Appuyez sur <strong>Tester la clé</strong> : le message vert{' '}
                      <em>« Clé API valide avec gemini-3.5-flash-lite »</em> doit s&apos;afficher en
                      moins de deux secondes.
                    </li>
                  </ul>
                </li>
              </ol>
            </div>
          </article>

          {/* ÉTAPE D */}
          <article className="py-10 grid grid-cols-1 lg:grid-cols-12 gap-8">
            <div className="lg:col-span-4">
              <div className="flex items-center justify-between gap-3">
                <span className="font-mono text-xs text-[#52525B] tabular-nums">Étape D</span>
                <button
                  type="button"
                  onClick={() => toggleStep('D')}
                  className={`text-xs font-medium transition-colors duration-150 cursor-pointer ${
                    completedSteps['D'] ? 'text-[#15803D]' : 'text-[#52525B] hover:text-[#18181B]'
                  }`}
                >
                  {completedSteps['D'] ? 'Terminée' : 'Marquer comme faite'}
                </button>
              </div>
              <h3 className="mt-2 font-serif text-2xl font-semibold text-[#18181B]">
                Activer ClavierVocalIA et le bouton rapide en bas à droite
              </h3>
              <p className="mt-2 text-sm leading-relaxed text-[#52525B]">
                Choisissez la marque de votre téléphone pour afficher le chemin exact dans les
                paramètres Android.
              </p>
            </div>

            <div className="lg:col-span-8 space-y-6">
              {/* Brand Selector Segmented Control */}
              <div
                className="inline-flex flex-wrap items-center gap-1 p-1 bg-[#F4F3EF] border border-black/8 rounded-lg"
                role="tablist"
                aria-label="Marque de téléphone Android"
              >
                {(['pixel', 'samsung', 'xiaomi'] as BrandTab[]).map((id) => {
                  const item = BRAND_GUIDES[id];
                  const active = selectedBrand === id;
                  return (
                    <button
                      key={id}
                      type="button"
                      role="tab"
                      aria-selected={active}
                      onClick={() => setSelectedBrand(id)}
                      className={`px-3.5 py-2 text-xs font-medium rounded-md transition-colors duration-150 whitespace-nowrap shrink-0 cursor-pointer ${
                        active
                          ? 'bg-[#FAF9F6] text-[#18181B] shadow-xs'
                          : 'text-[#52525B] hover:text-[#18181B]'
                      }`}
                    >
                      {item.name}
                    </button>
                  );
                })}
              </div>

              <div className="space-y-6 text-[15px] leading-relaxed text-[#27272A]">
                <div>
                  <p className="text-xs font-medium text-[#52525B]">{brand.subtitle}</p>
                </div>

                <div>
                  <h4 className="text-sm font-semibold text-[#18181B] mb-2.5">
                    1. Activer ClavierVocalIA comme clavier secondaire
                  </h4>
                  <ol className="space-y-2.5 list-decimal pl-5">
                    {brand.enableKeyboardSteps.map((step, idx) => (
                      <li key={idx}>{step}</li>
                    ))}
                  </ol>
                </div>

                <div className="pt-5 border-t border-black/8">
                  <h4 className="text-sm font-semibold text-[#18181B] mb-2.5">
                    2. Afficher le bouton de bascule en 1 clic tout en bas à droite de la barre de
                    navigation
                  </h4>
                  <ol className="space-y-2.5 list-decimal pl-5">
                    {brand.enableNavButtonSteps.map((step, idx) => (
                      <li key={idx}>{step}</li>
                    ))}
                  </ol>
                </div>

                <div className="p-4 rounded-lg bg-[#F4F3EF] border border-black/8 text-sm text-[#3F3F46]">
                  {brand.tip}
                </div>
              </div>
            </div>
          </article>
        </div>
      </div>
    </section>
  );
}
