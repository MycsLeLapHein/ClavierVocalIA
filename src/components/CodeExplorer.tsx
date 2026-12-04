import { useState, useMemo } from 'react';
import { Copy, Check, Search, FolderTree, Download } from 'lucide-react';
import {
  PROJECT_FILES,
  PROJECT_TREE_ASCII,
  CATEGORY_LABELS,
  GEMINI_SYSTEM_PROMPT,
  type FileCategory,
  downloadProjectZip,
} from '../data/projectFiles';

export default function CodeExplorer() {
  const [selectedCategory, setSelectedCategory] = useState<FileCategory | 'all'>('all');
  const [searchQuery, setSearchQuery] = useState('');
  const [selectedPath, setSelectedPath] = useState<string>(PROJECT_FILES[0].path);
  const [copiedPath, setCopiedPath] = useState<string | null>(null);
  const [showTreeModal, setShowTreeModal] = useState(false);
  const [copiedTree, setCopiedTree] = useState(false);
  const [copiedPrompt, setCopiedPrompt] = useState(false);
  const [isZipping, setIsZipping] = useState(false);

  const filteredFiles = useMemo(() => {
    const q = searchQuery.trim().toLowerCase();
    return PROJECT_FILES.filter((file) => {
      const catMatch = selectedCategory === 'all' || file.category === selectedCategory;
      const queryMatch =
        !q ||
        file.path.toLowerCase().includes(q) ||
        file.summary.toLowerCase().includes(q);
      return catMatch && queryMatch;
    });
  }, [selectedCategory, searchQuery]);

  const activeFile = useMemo(() => {
    return (
      PROJECT_FILES.find((f) => f.path === selectedPath) ??
      filteredFiles[0] ??
      PROJECT_FILES[0]
    );
  }, [selectedPath, filteredFiles]);

  const lines = useMemo(() => activeFile.content.split('\n'), [activeFile.content]);

  const handleCopyFile = async () => {
    try {
      await navigator.clipboard.writeText(activeFile.content);
      setCopiedPath(activeFile.path);
      window.setTimeout(() => setCopiedPath(null), 1800);
    } catch {
      // Clipboard blocked in restricted frame
    }
  };

  const handleCopyTree = async () => {
    try {
      await navigator.clipboard.writeText(PROJECT_TREE_ASCII);
      setCopiedTree(true);
      window.setTimeout(() => setCopiedTree(false), 1800);
    } catch {
      // Ignore
    }
  };

  const handleCopyPrompt = async () => {
    try {
      await navigator.clipboard.writeText(GEMINI_SYSTEM_PROMPT);
      setCopiedPrompt(true);
      window.setTimeout(() => setCopiedPrompt(false), 1800);
    } catch {
      // Ignore
    }
  };

  const handleDownloadZip = async () => {
    setIsZipping(true);
    try {
      await downloadProjectZip();
    } finally {
      setIsZipping(false);
    }
  };

  const categories: Array<FileCategory | 'all'> = [
    'all',
    'actions',
    'kotlin',
    'manifest',
    'gradle',
    'resources',
  ];

  return (
    <section id="code-source" className="py-16 border-t border-black/8">
      <div className="max-w-[1200px] mx-auto px-6">
        {/* Section Header */}
        <div className="flex flex-col md:flex-row md:items-end justify-between gap-6 pb-8">
          <div className="max-w-2xl">
            <p className="text-xs font-medium text-[#52525B] mb-2">
              Arborescence complète · {PROJECT_FILES.length} fichiers prêts à compiler · Aucun TODO
            </p>
            <h2 className="font-serif text-3xl md:text-4xl font-semibold tracking-tight text-[#18181B]">
              Explorateur du projet ClavierVocalIA
            </h2>
            <p className="mt-3 text-[15px] leading-relaxed text-[#52525B]">
              Chaque fichier Kotlin, XML, Gradle et GitHub Actions est complet et directement
              copiable, ou téléchargeable en une archive ZIP prête à pousser sur votre dépôt privé.
            </p>
          </div>

          <div className="flex flex-wrap items-center gap-3 shrink-0">
            <button
              type="button"
              onClick={() => setShowTreeModal((v) => !v)}
              className="inline-flex items-center gap-2 px-4 py-2.5 text-sm font-medium text-[#18181B] bg-[#F4F3EF] hover:bg-[#EAE8E1] border border-black/10 rounded-lg transition-colors duration-150 whitespace-nowrap shrink-0 cursor-pointer"
            >
              <FolderTree className="w-4 h-4" />
              {showTreeModal ? "Masquer l'arborescence" : "Voir l'arborescence"}
            </button>
            <button
              type="button"
              onClick={handleDownloadZip}
              disabled={isZipping}
              className="inline-flex items-center gap-2 px-4 py-2.5 text-sm font-medium text-white bg-[#1D4ED8] hover:bg-[#1E40AF] rounded-lg transition-colors duration-150 disabled:opacity-60 whitespace-nowrap shrink-0 cursor-pointer"
            >
              <Download className="w-4 h-4" />
              {isZipping ? 'Préparation...' : 'Télécharger le ZIP'}
            </button>
          </div>
        </div>

        {/* Optional Collapsible Full ASCII Directory Tree */}
        {showTreeModal && (
          <div className="mb-8 rounded-xl bg-[#F4F3EF] border border-black/8 overflow-hidden">
            <div className="flex items-center justify-between px-5 py-3 border-b border-black/8">
              <span className="text-xs font-mono text-[#3F3F46]">
                Structure exacte des dossiers ClavierVocalIA/
              </span>
              <button
                type="button"
                onClick={handleCopyTree}
                className="inline-flex items-center gap-1.5 text-xs font-medium text-[#1D4ED8] hover:underline cursor-pointer"
              >
                {copiedTree ? <Check className="w-3.5 h-3.5" /> : <Copy className="w-3.5 h-3.5" />}
                {copiedTree ? 'Arborescence copiée' : "Copier l'arborescence"}
              </button>
            </div>
            <pre className="p-5 text-xs font-mono leading-relaxed text-[#27272A] overflow-x-auto">
              {PROJECT_TREE_ASCII}
            </pre>
          </div>
        )}

        {/* Category Filter Tabs & Search */}
        <div className="flex flex-col lg:flex-row lg:items-center justify-between gap-4 pb-5">
          <div className="flex flex-wrap items-center gap-1 p-1 bg-[#F4F3EF] border border-black/8 rounded-lg">
            {categories.map((cat) => {
              const active = selectedCategory === cat;
              return (
                <button
                  key={cat}
                  type="button"
                  onClick={() => setSelectedCategory(cat)}
                  className={`px-3 py-1.5 text-xs font-medium rounded-md transition-colors duration-150 whitespace-nowrap shrink-0 cursor-pointer ${
                    active
                      ? 'bg-[#FAF9F6] text-[#18181B] shadow-xs'
                      : 'text-[#52525B] hover:text-[#18181B]'
                  }`}
                >
                  {CATEGORY_LABELS[cat]}
                </button>
              );
            })}
          </div>

          <div className="relative w-full lg:w-72">
            <Search className="w-4 h-4 text-[#71717A] absolute left-3 top-1/2 -translate-y-1/2 pointer-events-none" />
            <input
              type="text"
              value={searchQuery}
              onChange={(e) => setSearchQuery(e.target.value)}
              placeholder="Filtrer un fichier (ex: VoiceIme, yml)..."
              aria-label="Filtrer les fichiers du projet"
              className="w-full pl-9 pr-3 py-2 text-sm bg-[#FAF9F6] border border-black/10 rounded-lg text-[#18181B] placeholder:text-[#71717A] focus:outline-none focus:border-[#1D4ED8]"
            />
          </div>
        </div>

        {/* Asymmetric 30 / 70 IDE Split */}
        <div className="grid grid-cols-1 lg:grid-cols-12 border border-black/10 rounded-xl overflow-hidden bg-[#FAF9F6]">
          {/* Left Sidebar: File List */}
          <aside className="lg:col-span-4 bg-[#F4F3EF] border-b lg:border-b-0 lg:border-r border-black/8 flex flex-col max-h-[560px]">
            <div className="px-4 py-3 border-b border-black/8 flex items-center justify-between text-xs text-[#52525B]">
              <span>Fichiers du dépôt</span>
              <span className="font-mono tabular-nums">
                {filteredFiles.length} / {PROJECT_FILES.length}
              </span>
            </div>

            {filteredFiles.length === 0 ? (
              <div className="p-6 text-center text-sm text-[#52525B]">
                <p>Aucun fichier ne correspond à « {searchQuery} ».</p>
                <button
                  type="button"
                  onClick={() => {
                    setSearchQuery('');
                    setSelectedCategory('all');
                  }}
                  className="mt-3 text-xs font-medium text-[#1D4ED8] hover:underline cursor-pointer"
                >
                  Réinitialiser le filtre
                </button>
              </div>
            ) : (
              <ul className="overflow-y-auto divide-y divide-black/6">
                {filteredFiles.map((file) => {
                  const isSelected = file.path === activeFile.path;
                  const fileName = file.path.split('/').pop() ?? file.path;
                  const dirPath = file.path.includes('/')
                    ? file.path.slice(0, file.path.lastIndexOf('/'))
                    : '/';
                  const lineCount = file.content.split('\n').length;

                  return (
                    <li key={file.path}>
                      <button
                        type="button"
                        onClick={() => setSelectedPath(file.path)}
                        className={`w-full text-left px-4 py-3 transition-colors duration-150 cursor-pointer ${
                          isSelected
                            ? 'bg-[#FAF9F6] text-[#18181B]'
                            : 'hover:bg-[#ECEAE3] text-[#3F3F46]'
                        }`}
                      >
                        <div className="flex items-center justify-between gap-2">
                          <span
                            className={`font-mono text-[13px] truncate ${
                              isSelected ? 'font-semibold text-[#1D4ED8]' : 'font-medium'
                            }`}
                          >
                            {fileName}
                          </span>
                          <span className="text-[11px] font-mono tabular-nums text-[#71717A] shrink-0">
                            {lineCount} l.
                          </span>
                        </div>
                        <p className="font-mono text-[11px] text-[#71717A] truncate mt-0.5">
                          {dirPath}
                        </p>
                      </button>
                    </li>
                  );
                })}
              </ul>
            )}
          </aside>

          {/* Right Pane: Code Viewer */}
          <div className="lg:col-span-8 flex flex-col max-h-[560px] bg-[#FAF9F6]">
            {/* File Header */}
            <div className="px-5 py-3.5 border-b border-black/8 flex flex-wrap items-center justify-between gap-3 bg-[#FAF9F6]">
              <div className="min-w-0">
                <p className="font-mono text-xs font-medium text-[#18181B] truncate">
                  ClavierVocalIA/{activeFile.path}
                </p>
                <p className="text-xs text-[#52525B] mt-0.5">
                  {activeFile.language} · <span className="tabular-nums">{lines.length} lignes</span> ·{' '}
                  {activeFile.summary}
                </p>
              </div>
              <button
                type="button"
                onClick={handleCopyFile}
                className="inline-flex items-center gap-1.5 px-3 py-1.5 text-xs font-medium text-[#18181B] bg-[#F4F3EF] hover:bg-[#EAE8E1] border border-black/10 rounded-md transition-colors duration-150 whitespace-nowrap shrink-0 cursor-pointer"
              >
                {copiedPath === activeFile.path ? (
                  <>
                    <Check className="w-3.5 h-3.5 text-[#15803D]" />
                    Copié
                  </>
                ) : (
                  <>
                    <Copy className="w-3.5 h-3.5" />
                    Copier ce fichier
                  </>
                )}
              </button>
            </div>

            {/* Monospace Code Content */}
            <div className="flex-1 overflow-auto bg-[#18181B] text-[#E4E4E7] p-4 font-mono text-[12.5px] leading-relaxed">
              <table className="w-full border-collapse">
                <tbody>
                  {lines.map((line, idx) => (
                    <tr key={idx} className="hover:bg-white/4">
                      <td className="select-none pr-4 text-right text-[#71717A] tabular-nums align-top w-10">
                        {idx + 1}
                      </td>
                      <td className="whitespace-pre text-[#F4F4F5]">{line || ' '}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>
        </div>

        {/* Verbatim Gemini System Prompt Strip */}
        <div className="mt-8 pt-6 border-t border-black/8 flex flex-col md:flex-row md:items-start justify-between gap-4">
          <div className="max-w-3xl">
            <p className="text-xs font-medium text-[#52525B] mb-1.5">
              Prompt système embarqué dans GeminiFormatter.kt · Modèle gemini-3.5-flash-lite
            </p>
            <p className="text-sm leading-relaxed text-[#27272A] font-normal">
              « {GEMINI_SYSTEM_PROMPT} »
            </p>
          </div>
          <button
            type="button"
            onClick={handleCopyPrompt}
            className="inline-flex items-center gap-1.5 px-3 py-1.5 text-xs font-medium text-[#18181B] bg-[#F4F3EF] hover:bg-[#EAE8E1] border border-black/10 rounded-md transition-colors duration-150 whitespace-nowrap shrink-0 self-start cursor-pointer"
          >
            {copiedPrompt ? <Check className="w-3.5 h-3.5 text-[#15803D]" /> : <Copy className="w-3.5 h-3.5" />}
            {copiedPrompt ? 'Prompt copié' : 'Copier le prompt'}
          </button>
        </div>
      </div>
    </section>
  );
}
