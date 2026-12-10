import { useState } from 'react';
import { Download, ArrowDown } from 'lucide-react';
import AndroidSimulator from './components/AndroidSimulator';
import CodeExplorer from './components/CodeExplorer';
import InstallationGuide from './components/InstallationGuide';
import { PROJECT_FILES, downloadProjectZip } from './data/projectFiles';

const ARCHITECTURE_SPECS = [
  {
    index: '01',
    title: 'Compilation APK autonome sur GitHub Actions',
    detail:
      'Workflow Ubuntu + Java 17 + Gradle 8.7 générant l'APK release signé (clé dans les Secrets GitHub) et la Release de mise à jour, avec initialisation automatique du wrapper Gradle.',
  },
  {
    index: '02',
    title: 'InputMethodService léger sans processus en arrière-plan',
    detail:
      'SpeechRecognizer (fr-FR) et les coroutines sont libérés immédiatement dans onFinishInputView() et onDestroy() dès la fermeture du clavier.',
  },
  {
    index: '03',
    title: 'Bascule directe vers Gboard en un seul appui',
    detail:
      'Touche ⌨️ en bas à gauche appelant switchToPreviousInputMethod() (repli switchToNextInputMethod(false)) et supportsSwitchingToNextInputMethod="true" dans method.xml.',
  },
  {
    index: '04',
    title: 'Correction SMS Gemini 3.5 Flash Lite et repli hors ligne',
    detail:
      'Requête OkHttp avec le prompt système SMS français exact, insertion via commitText(texteFormate, 1), ou texte brut avec majuscule initiale si le réseau est coupé.',
  },
];

export default function App() {
  const [isDownloading, setIsDownloading] = useState(false);

  const handleDownload = async () => {
    setIsDownloading(true);
    try {
      await downloadProjectZip();
    } finally {
      setIsDownloading(false);
    }
  };

  return (
    <div className="min-h-screen bg-[#FAF9F6] text-[#18181B]">
      {/* Strict 3-Zone Top Bar Contract */}
      <header className="sticky top-0 z-30 bg-[#FAF9F6]/95 backdrop-blur-xs border-b border-black/8">
        <div className="max-w-[1200px] mx-auto px-6 h-16 flex items-center justify-between gap-8">
          {/* Zone 1: Single text wordmark */}
          <a
            href="#apercu"
            className="font-serif text-xl font-semibold tracking-tight text-[#18181B] whitespace-nowrap shrink-0"
          >
            ClavierVocalIA
          </a>

          {/* Zone 2: 4 single-line nav links */}
          <nav
            aria-label="Navigation principale"
            className="hidden md:flex items-center gap-7 text-sm font-medium text-[#52525B]"
          >
            <a
              href="#apercu"
              className="hover:text-[#18181B] transition-colors duration-150 whitespace-nowrap shrink-0"
            >
              Aperçu
            </a>
            <a
              href="#simulateur"
              className="hover:text-[#18181B] transition-colors duration-150 whitespace-nowrap shrink-0"
            >
              Simulateur
            </a>
            <a
              href="#code-source"
              className="hover:text-[#18181B] transition-colors duration-150 whitespace-nowrap shrink-0"
            >
              Code source
            </a>
            <a
              href="#guide"
              className="hover:text-[#18181B] transition-colors duration-150 whitespace-nowrap shrink-0"
            >
              Guide A–D
            </a>
          </nav>

          {/* Zone 3: 1 Primary CTA */}
          <button
            type="button"
            onClick={handleDownload}
            disabled={isDownloading}
            className="inline-flex items-center gap-2 px-4 py-2 text-sm font-medium text-white bg-[#1D4ED8] hover:bg-[#1E40AF] rounded-lg transition-colors duration-150 disabled:opacity-60 whitespace-nowrap shrink-0 cursor-pointer"
          >
            <Download className="w-4 h-4" />
            {isDownloading ? 'Création...' : 'Télécharger le ZIP'}
          </button>
        </div>
      </header>

      <main>
        {/* Hero: Asymmetric 55 / 45 Editorial Split */}
        <section id="apercu" className="py-12 md:py-16">
          <div className="max-w-[1200px] mx-auto px-6">
            <div className="grid grid-cols-1 lg:grid-cols-12 gap-12 items-start">
              {/* Left Column (7/12): Project Brief + Architecture Hairline List */}
              <div className="lg:col-span-7 flex flex-col">
                <p className="text-xs font-medium text-[#52525B] mb-4">
                  Projet Android natif Kotlin · {PROJECT_FILES.length} fichiers complets · Min SDK 26 ·
                  Gemini 3.5 Flash Lite
                </p>

                <h1 className="font-serif text-4xl sm:text-5xl font-semibold tracking-tight text-[#18181B] leading-[1.1]">
                  Clavier vocal Android prêt pour GitHub Actions.
                </h1>

                <p className="mt-5 text-base leading-relaxed text-[#3F3F46] max-w-2xl">
                  Arborescence complète d&apos;un clavier virtuel secondaire léger (
                  <span className="font-mono text-[14px]">InputMethodService</span>) au thème sombre
                  Gboard : dictez vos SMS en français, Gemini 3.5 Flash Lite corrige et aère par
                  paragraphes, puis basculez vers Gboard en un seul clic.
                </p>

                <div className="mt-7 flex flex-wrap items-center gap-3">
                  <button
                    type="button"
                    onClick={handleDownload}
                    disabled={isDownloading}
                    className="inline-flex items-center gap-2 px-5 py-3 text-sm font-medium text-white bg-[#1D4ED8] hover:bg-[#1E40AF] rounded-lg transition-colors duration-150 disabled:opacity-60 whitespace-nowrap shrink-0 cursor-pointer"
                  >
                    <Download className="w-4 h-4" />
                    {isDownloading ? 'Création de l’archive...' : 'Télécharger ClavierVocalIA.zip'}
                  </button>

                  <a
                    href="#code-source"
                    className="inline-flex items-center gap-2 px-5 py-3 text-sm font-medium text-[#18181B] bg-[#F4F3EF] hover:bg-[#EAE8E1] border border-black/10 rounded-lg transition-colors duration-150 whitespace-nowrap shrink-0"
                  >
                    Parcourir les {PROJECT_FILES.length} fichiers
                    <ArrowDown className="w-4 h-4" />
                  </a>
                </div>

                {/* Hairline-divided Architectural Specifications (no repetitive card grid) */}
                <div className="mt-12 border-t border-black/10 divide-y divide-black/8">
                  {ARCHITECTURE_SPECS.map((spec) => (
                    <div
                      key={spec.index}
                      className="py-5 grid grid-cols-1 sm:grid-cols-[44px_1fr] gap-2 sm:gap-4"
                    >
                      <span className="font-mono text-xs text-[#71717A] tabular-nums pt-0.5">
                        {spec.index}.
                      </span>
                      <div>
                        <h2 className="text-[15px] font-semibold text-[#18181B]">{spec.title}</h2>
                        <p className="mt-1 text-sm leading-relaxed text-[#52525B]">{spec.detail}</p>
                      </div>
                    </div>
                  ))}
                </div>
              </div>

              {/* Right Column (5/12): Interactive Android Device Simulator */}
              <div className="lg:col-span-5">
                <AndroidSimulator />
              </div>
            </div>
          </div>
        </section>

        {/* Full Source Code Explorer */}
        <CodeExplorer />

        {/* Complete Step-by-Step Guide A to D */}
        <InstallationGuide />
      </main>

      {/* Quiet Minimal Footer */}
      <footer className="border-t border-black/8 py-8">
        <div className="max-w-[1200px] mx-auto px-6 flex flex-col sm:flex-row items-start sm:items-center justify-between gap-4 text-xs text-[#52525B]">
          <span>ClavierVocalIA · Projet Android Kotlin (com.claviervocalia.app)</span>
          <div className="flex items-center gap-6">
            <a href="#code-source" className="hover:text-[#18181B] transition-colors">
              Code source
            </a>
            <a href="#guide" className="hover:text-[#18181B] transition-colors">
              Tutoriel A–D
            </a>
            <button
              type="button"
              onClick={handleDownload}
              className="text-[#1D4ED8] font-medium hover:underline cursor-pointer"
            >
              Télécharger le ZIP
            </button>
          </div>
        </div>
      </footer>
    </div>
  );
}
