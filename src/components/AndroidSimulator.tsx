import { useState, useRef, useEffect } from 'react';
import {
  Mic,
  Delete,
  CornerDownLeft,
  Keyboard,
  Send,
  Wifi,
  WifiOff,
  Eye,
  EyeOff,
} from 'lucide-react';

type ScreenMode = 'ime' | 'settings';
type KeyboardMode = 'voice' | 'gboard';
type VoiceState = 'idle' | 'listening' | 'processing';

interface DictationScenario {
  id: string;
  label: string;
  raw: string;
  formatted: string;
}

const DICTATION_SCENARIOS: DictationScenario[] = [
  {
    id: 'rdv',
    label: 'Rendez-vous + courses',
    raw: 'salut julien je sors du bureau dans dix minutes on se retrouve devant la gare comme prevu ah au fait pense a prendre du pain en passant devant la boulangerie merci a tout de suite',
    formatted:
      'Salut Julien, je sors du bureau dans dix minutes. On se retrouve devant la gare comme prévu.\n\nAh au fait, pense à prendre du pain en passant devant la boulangerie. Merci, à tout de suite !',
  },
  {
    id: 'question',
    label: 'Question famille',
    raw: 'coucou maman est ce que tu es disponible dimanche midi pour dejeuner a la maison sinon on peut decaler a samedi prochain dis moi ce qui t arrange le mieux',
    formatted:
      "Coucou Maman, est-ce que tu es disponible dimanche midi pour déjeuner à la maison ?\n\nSinon, on peut décaler à samedi prochain. Dis-moi ce qui t'arrange le mieux !",
  },
  {
    id: 'pro',
    label: 'Message pro rapide',
    raw: 'bonjour marc j ai bien recu le devis mis a jour tout est bon pour moi par contre pour la livraison est ce que mardi matin vers neuf heures c est jouable bonne journee',
    formatted:
      "Bonjour Marc, j'ai bien reçu le devis mis à jour, tout est bon pour moi.\n\nPar contre, pour la livraison, est-ce que mardi matin vers 9 heures c'est jouable ? Bonne journée.",
  },
];

interface BrowserSpeechRecognitionEvent {
  results: {
    [index: number]: {
      [index: number]: {
        transcript: string;
      };
    };
    length: number;
  };
}

interface BrowserSpeechRecognition {
  lang: string;
  interimResults: boolean;
  maxAlternatives: number;
  onstart: (() => void) | null;
  onresult: ((event: BrowserSpeechRecognitionEvent) => void) | null;
  onerror: (() => void) | null;
  onend: (() => void) | null;
  start: () => void;
  stop: () => void;
}

function capitalizeFallback(raw: string): string {
  const cleaned = raw.trim();
  if (!cleaned) return '';
  return cleaned.charAt(0).toUpperCase() + cleaned.slice(1);
}

function formatFrenchClientDemo(raw: string): string {
  const matched = DICTATION_SCENARIOS.find(
    (s) => s.raw.toLowerCase() === raw.trim().toLowerCase()
  );
  if (matched) return matched.formatted;

  const cleaned = raw.trim();
  if (!cleaned) return '';
  const capitalized = capitalizeFallback(cleaned);
  return /[.!?]$/.test(capitalized) ? capitalized : `${capitalized}.`;
}

const GBOARD_ROWS = [
  ['a', 'z', 'e', 'r', 't', 'y', 'u', 'i', 'o', 'p'],
  ['q', 's', 'd', 'f', 'g', 'h', 'j', 'k', 'l', 'm'],
  ['w', 'x', 'c', 'v', 'b', 'n'],
];

export default function AndroidSimulator() {
  const [screenMode, setScreenMode] = useState<ScreenMode>('ime');
  const [keyboardMode, setKeyboardMode] = useState<KeyboardMode>('voice');
  const [voiceState, setVoiceState] = useState<VoiceState>('idle');
  const [isOffline, setIsOffline] = useState(false);

  const [messages, setMessages] = useState<Array<{ sender: 'other' | 'me'; text: string }>>([
    {
      sender: 'other',
      text: 'Tu pars vers quelle heure du bureau ? Dis-moi si tu as besoin de quelque chose.',
    },
  ]);
  const [draft, setDraft] = useState('');
  const [lastRawHeard, setLastRawHeard] = useState<string | null>(null);
  const [scenarioIdx, setScenarioIdx] = useState(0);

  // MainActivity simulated state
  const [micGranted, setMicGranted] = useState(false);
  const [apiKeyInput, setApiKeyInput] = useState('');
  const [showKey, setShowKey] = useState(false);
  const [apiKeyMessage, setApiKeyMessage] = useState(
    "Aucune clé enregistrée (en cas d'absence, le texte brut sera inséré)."
  );
  const [apiKeyMessageType, setApiKeyMessageType] = useState<'neutral' | 'ok' | 'warn' | 'error'>(
    'neutral'
  );
  const [imeEnabled, setImeEnabled] = useState(false);

  const timersRef = useRef<number[]>([]);
  const recognitionRef = useRef<BrowserSpeechRecognition | null>(null);

  useEffect(() => {
    return () => {
      timersRef.current.forEach((id) => window.clearTimeout(id));
      recognitionRef.current?.stop();
    };
  }, []);

  const commitText = (text: string) => {
    if (!text) return;
    setDraft((prev) => {
      if (!prev) return text;
      const lastChar = prev[prev.length - 1];
      const needsSpace = !/\s/.test(lastChar);
      return needsSpace ? `${prev} ${text}` : `${prev}${text}`;
    });
  };

  const runSimulatedScenario = (scenario: DictationScenario) => {
    if (voiceState !== 'idle') return;
    setKeyboardMode('voice');
    setScreenMode('ime');
    setLastRawHeard(null);
    setVoiceState('listening');

    const t1 = window.setTimeout(() => {
      setLastRawHeard(scenario.raw);
      setVoiceState('processing');

      const t2 = window.setTimeout(() => {
        const finalOutput = isOffline ? capitalizeFallback(scenario.raw) : scenario.formatted;
        commitText(finalOutput);
        setVoiceState('idle');
      }, isOffline ? 180 : 720);

      timersRef.current.push(t2);
    }, 1050);

    timersRef.current.push(t1);
  };

  const handleMicPress = () => {
    if (voiceState === 'processing') return;

    if (voiceState === 'listening') {
      if (recognitionRef.current) {
        recognitionRef.current.stop();
        recognitionRef.current = null;
      } else {
        timersRef.current.forEach((id) => window.clearTimeout(id));
        timersRef.current = [];
        const current = DICTATION_SCENARIOS[scenarioIdx % DICTATION_SCENARIOS.length];
        setLastRawHeard(current.raw);
        setVoiceState('processing');
        const t = window.setTimeout(() => {
          commitText(isOffline ? capitalizeFallback(current.raw) : current.formatted);
          setScenarioIdx((i) => (i + 1) % DICTATION_SCENARIOS.length);
          setVoiceState('idle');
        }, isOffline ? 180 : 650);
        timersRef.current.push(t);
      }
      return;
    }

    // Try browser Web Speech API (fr-FR) if supported, otherwise run realistic demo dictation
    const win = window as unknown as {
      SpeechRecognition?: new () => BrowserSpeechRecognition;
      webkitSpeechRecognition?: new () => BrowserSpeechRecognition;
    };
    const SpeechRecCtor = win.SpeechRecognition || win.webkitSpeechRecognition;

    if (SpeechRecCtor) {
      try {
        const rec = new SpeechRecCtor();
        rec.lang = 'fr-FR';
        rec.interimResults = false;
        rec.maxAlternatives = 1;
        let receivedText = '';

        rec.onstart = () => {
          setVoiceState('listening');
        };
        rec.onresult = (event) => {
          const transcript = event.results?.[0]?.[0]?.transcript?.trim() ?? '';
          if (transcript) {
            receivedText = transcript;
            setLastRawHeard(transcript);
          }
        };
        rec.onerror = () => {
          recognitionRef.current = null;
          setVoiceState('idle');
          const fallbackScenario = DICTATION_SCENARIOS[scenarioIdx % DICTATION_SCENARIOS.length];
          setScenarioIdx((i) => (i + 1) % DICTATION_SCENARIOS.length);
          runSimulatedScenario(fallbackScenario);
        };
        rec.onend = () => {
          recognitionRef.current = null;
          if (!receivedText) {
            setVoiceState('idle');
            return;
          }
          setVoiceState('processing');
          const t = window.setTimeout(() => {
            const output = isOffline
              ? capitalizeFallback(receivedText)
              : formatFrenchClientDemo(receivedText);
            commitText(output);
            setVoiceState('idle');
          }, isOffline ? 160 : 520);
          timersRef.current.push(t);
        };

        recognitionRef.current = rec;
        rec.start();
        return;
      } catch {
        // Fallback smoothly to realistic scenario
      }
    }

    const nextScenario = DICTATION_SCENARIOS[scenarioIdx % DICTATION_SCENARIOS.length];
    setScenarioIdx((i) => (i + 1) % DICTATION_SCENARIOS.length);
    runSimulatedScenario(nextScenario);
  };

  const handleBackspace = () => {
    setDraft((prev) => prev.slice(0, -1));
  };

  const handleEnter = () => {
    setDraft((prev) => `${prev}\n`);
  };

  const handleSendSms = () => {
    const trimmed = draft.trim();
    if (!trimmed) return;
    setMessages((prev) => [...prev, { sender: 'me', text: trimmed }]);
    setDraft('');
    setLastRawHeard(null);
  };

  const statusText =
    voiceState === 'listening'
      ? 'Écoute en cours...'
      : voiceState === 'processing'
        ? 'Mise en forme IA...'
        : 'Appuyez pour parler';

  return (
    <div id="simulateur" className="flex flex-col gap-4">
      {/* Mode switcher above device frame */}
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div
          className="inline-flex items-center p-1 bg-[#F4F3EF] border border-black/8 rounded-lg"
          role="tablist"
          aria-label="Vue de l'application Android"
        >
          <button
            type="button"
            role="tab"
            aria-selected={screenMode === 'ime'}
            onClick={() => setScreenMode('ime')}
            className={`px-3 py-1.5 text-xs font-medium rounded-md transition-colors duration-150 whitespace-nowrap shrink-0 cursor-pointer ${
              screenMode === 'ime'
                ? 'bg-[#FAF9F6] text-[#18181B] shadow-xs'
                : 'text-[#52525B] hover:text-[#18181B]'
            }`}
          >
            Clavier (VoiceImeService)
          </button>
          <button
            type="button"
            role="tab"
            aria-selected={screenMode === 'settings'}
            onClick={() => setScreenMode('settings')}
            className={`px-3 py-1.5 text-xs font-medium rounded-md transition-colors duration-150 whitespace-nowrap shrink-0 cursor-pointer ${
              screenMode === 'settings'
                ? 'bg-[#FAF9F6] text-[#18181B] shadow-xs'
                : 'text-[#52525B] hover:text-[#18181B]'
            }`}
          >
            Réglages (MainActivity)
          </button>
        </div>

        {screenMode === 'ime' && (
          <button
            type="button"
            onClick={() => setIsOffline((v) => !v)}
            className={`inline-flex items-center gap-1.5 px-3 py-1.5 text-xs font-medium rounded-lg border transition-colors duration-150 whitespace-nowrap shrink-0 cursor-pointer ${
              isOffline
                ? 'bg-[#FEF3C7] border-[#D97706]/30 text-[#92400E]'
                : 'bg-[#F4F3EF] border-black/8 text-[#3F3F46] hover:text-[#18181B]'
            }`}
            title="Simuler une coupure réseau pour tester le repli hors ligne"
          >
            {isOffline ? <WifiOff className="w-3.5 h-3.5" /> : <Wifi className="w-3.5 h-3.5" />}
            {isOffline ? 'Mode hors ligne simulé' : 'Réseau actif'}
          </button>
        )}
      </div>

      {/* Android Device Viewport */}
      <div className="w-full max-w-[390px] mx-auto rounded-[28px] bg-[#141516] p-2.5 border border-black/15">
        <div className="rounded-[20px] overflow-hidden bg-[#1E1F20] text-[#E3E3E3] flex flex-col h-[568px]">
          {/* Android Status Bar */}
          <div className="flex items-center justify-between px-5 py-2 text-[11px] font-mono tabular-nums text-[#9AA0A6] bg-[#18191A]">
            <span>09:41</span>
            <span>5G · 86%</span>
          </div>

          {screenMode === 'ime' ? (
            <>
              {/* SMS App Top Bar */}
              <div className="px-4 py-2.5 bg-[#18191A] border-b border-[#333538] flex items-center justify-between">
                <div>
                  <p className="text-sm font-medium text-[#E3E3E3]">Julien</p>
                  <p className="text-[11px] text-[#9AA0A6]">Messages · SMS</p>
                </div>
                <span className="text-[11px] font-mono text-[#9AA0A6]">
                  {keyboardMode === 'voice' ? 'ClavierVocalIA' : 'Gboard'}
                </span>
              </div>

              {/* SMS Messages Stream */}
              <div className="flex-1 overflow-y-auto px-3.5 py-3 space-y-2.5 bg-[#121314]">
                {messages.map((msg, idx) => (
                  <div
                    key={idx}
                    className={`flex ${msg.sender === 'me' ? 'justify-end' : 'justify-start'}`}
                  >
                    <div
                      className={`max-w-[85%] rounded-2xl px-3.5 py-2 text-[13px] leading-relaxed whitespace-pre-line ${
                        msg.sender === 'me'
                          ? 'bg-[#0842A0] text-[#E3E3E3]'
                          : 'bg-[#262729] text-[#E3E3E3]'
                      }`}
                    >
                      {msg.text}
                    </div>
                  </div>
                ))}
                {lastRawHeard && (
                  <div className="pt-1 text-[11px] text-[#9AA0A6] leading-snug">
                    Dictée brute captée : « {lastRawHeard} »
                  </div>
                )}
              </div>

              {/* Active SMS Input Bar */}
              <div className="px-3 py-2 bg-[#18191A] border-t border-[#333538] flex items-end gap-2">
                <textarea
                  value={draft}
                  onChange={(e) => setDraft(e.target.value)}
                  rows={2}
                  placeholder="SMS..."
                  aria-label="Champ SMS actif"
                  className="flex-1 resize-none rounded-2xl bg-[#2D2E30] px-3.5 py-2 text-[13px] text-[#E3E3E3] placeholder:text-[#9AA0A6] focus:outline-none focus:ring-1 focus:ring-[#A8C7FA]"
                />
                <button
                  type="button"
                  onClick={handleSendSms}
                  disabled={!draft.trim()}
                  aria-label="Envoyer le SMS"
                  className="w-9 h-9 rounded-full bg-[#A8C7FA] text-[#062E6F] flex items-center justify-center shrink-0 disabled:opacity-40 transition-opacity duration-150 cursor-pointer"
                >
                  <Send className="w-4 h-4" />
                </button>
              </div>

              {/* Keyboard Area: fixed 216px matching Android 248dp proportion */}
              {keyboardMode === 'voice' ? (
                <div className="h-[216px] bg-[#1E1F20] px-4 pt-3 pb-3.5 flex flex-col justify-between select-none">
                  {/* Status Indicator */}
                  <div className="text-center">
                    <span
                      className={`text-[13px] font-medium transition-colors duration-150 ${
                        voiceState === 'idle' ? 'text-[#9AA0A6]' : 'text-[#A8C7FA]'
                      }`}
                    >
                      {statusText}
                    </span>
                  </div>

                  {/* Keyboard Controls Grid: Switch bottom-left, Big Mic center, Backspace + Enter right */}
                  <div className="flex-1 grid grid-cols-[58px_1fr_58px] items-center pt-1">
                    {/* Bottom-Left: Switch to Gboard in 1 click */}
                    <div className="h-full flex items-end">
                      <button
                        type="button"
                        onClick={() => {
                          if (voiceState === 'idle') setKeyboardMode('gboard');
                        }}
                        aria-label="Basculer vers Gboard en un clic"
                        title="switchToPreviousInputMethod()"
                        className="w-[54px] h-[46px] rounded-[13px] bg-[#2D2E30] hover:bg-[#3C4043] active:scale-95 text-[#E3E3E3] flex items-center justify-center transition-all duration-150 cursor-pointer"
                      >
                        <Keyboard className="w-5 h-5" />
                      </button>
                    </div>

                    {/* Center: Large Microphone Button */}
                    <div className="flex items-center justify-center">
                      <button
                        type="button"
                        onClick={handleMicPress}
                        disabled={voiceState === 'processing'}
                        aria-label={statusText}
                        className={`w-[86px] h-[86px] rounded-full flex items-center justify-center transition-all duration-150 active:scale-95 cursor-pointer ${
                          voiceState === 'listening'
                            ? 'bg-[#A8C7FA] text-[#1E1F20]'
                            : voiceState === 'processing'
                              ? 'bg-[#3C4043] text-[#A8C7FA] border-2 border-[#A8C7FA] opacity-85'
                              : 'bg-[#2D2E30] text-[#A8C7FA] border-2 border-[#A8C7FA] hover:bg-[#35373A]'
                        }`}
                      >
                        <Mic className="w-9 h-9" />
                      </button>
                    </div>

                    {/* Right Column: Backspace (top) & Enter (bottom) */}
                    <div className="h-full flex flex-col justify-between py-0.5">
                      <button
                        type="button"
                        onClick={handleBackspace}
                        aria-label="Effacer"
                        title="deleteSurroundingText(1, 0)"
                        className="w-[54px] h-[46px] rounded-[13px] bg-[#2D2E30] hover:bg-[#3C4043] active:scale-95 text-[#E3E3E3] flex items-center justify-center transition-all duration-150 cursor-pointer"
                      >
                        <Delete className="w-5 h-5" />
                      </button>
                      <button
                        type="button"
                        onClick={handleEnter}
                        aria-label="Retour à la ligne"
                        title="sendKeyEvent(KeyEvent.KEYCODE_ENTER)"
                        className="w-[54px] h-[46px] rounded-[13px] bg-[#2D2E30] hover:bg-[#3C4043] active:scale-95 text-[#A8C7FA] flex items-center justify-center transition-all duration-150 cursor-pointer"
                      >
                        <CornerDownLeft className="w-5 h-5" />
                      </button>
                    </div>
                  </div>
                </div>
              ) : (
                /* Simulated Gboard Dark Theme to demonstrate 1-tap switching back & forth */
                <div className="h-[216px] bg-[#1E1F20] px-2 pt-3 pb-2.5 flex flex-col justify-between select-none">
                  <div className="space-y-1.5">
                    {GBOARD_ROWS.map((row, rIdx) => (
                      <div key={rIdx} className="flex justify-center gap-1">
                        {row.map((key) => (
                          <button
                            key={key}
                            type="button"
                            onClick={() => setDraft((prev) => prev + key)}
                            className="h-9 flex-1 max-w-[33px] rounded-md bg-[#2D2E30] hover:bg-[#3C4043] active:scale-95 text-[#E3E3E3] text-sm font-medium transition-colors duration-100 cursor-pointer"
                          >
                            {key}
                          </button>
                        ))}
                        {rIdx === 2 && (
                          <button
                            type="button"
                            onClick={handleBackspace}
                            aria-label="Effacer"
                            className="h-9 w-11 rounded-md bg-[#3C4043] text-[#E3E3E3] flex items-center justify-center cursor-pointer"
                          >
                            <Delete className="w-4 h-4" />
                          </button>
                        )}
                      </div>
                    ))}
                  </div>
                  <div className="flex items-center gap-1.5 px-1">
                    <span className="h-9 px-3 rounded-md bg-[#3C4043] text-[#9AA0A6] text-xs flex items-center">
                      ?123
                    </span>
                    <button
                      type="button"
                      onClick={() => setDraft((prev) => `${prev} `)}
                      className="h-9 flex-1 rounded-md bg-[#2D2E30] hover:bg-[#3C4043] text-xs text-[#9AA0A6] cursor-pointer"
                    >
                      Français (Gboard)
                    </button>
                    <button
                      type="button"
                      onClick={handleEnter}
                      aria-label="Entrée"
                      className="h-9 w-12 rounded-md bg-[#A8C7FA] text-[#062E6F] flex items-center justify-center cursor-pointer"
                    >
                      <CornerDownLeft className="w-4 h-4" />
                    </button>
                  </div>
                </div>
              )}

              {/* Android System Navigation Bar with bottom-right 1-click keyboard switch icon */}
              <div className="h-9 bg-[#141516] px-5 flex items-center justify-between border-t border-[#262729]">
                <span className="w-6" aria-hidden="true" />
                <span className="w-24 h-1 rounded-full bg-[#5F6368]" aria-hidden="true" />
                <button
                  type="button"
                  onClick={() =>
                    setKeyboardMode((m) => (m === 'voice' ? 'gboard' : 'voice'))
                  }
                  aria-label="Bouton rapide barre de navigation Android : basculer le clavier"
                  title="Bouton rapide barre de navigation Android (supportsSwitchingToNextInputMethod=true)"
                  className="w-7 h-7 rounded-md hover:bg-[#2D2E30] text-[#A8C7FA] flex items-center justify-center transition-colors duration-150 cursor-pointer"
                >
                  <Keyboard className="w-4 h-4" />
                </button>
              </div>
            </>
          ) : (
            /* MainActivity Interactive Preview */
            <div className="flex-1 overflow-y-auto px-4 py-4 space-y-3.5 bg-[#1E1F20]">
              <div>
                <h4 className="text-lg font-semibold text-[#E3E3E3]">ClavierVocalIA</h4>
                <p className="text-xs text-[#9AA0A6] mt-0.5 leading-relaxed">
                  Clavier vocal secondaire léger avec mise en forme SMS par Gemini 3.5 Flash Lite.
                </p>
              </div>

              {/* Block 1: Mic permission */}
              <div className="rounded-xl bg-[#262729] border border-[#333538] p-3.5 space-y-2.5">
                <p className="text-[13px] font-semibold text-[#E3E3E3]">
                  1. Autorisation Microphone
                </p>
                <p className={`text-xs ${micGranted ? 'text-[#81C995]' : 'text-[#FDD663]'}`}>
                  {micGranted
                    ? 'Statut : Microphone autorisé'
                    : 'Statut : Autorisation requise pour la dictée'}
                </p>
                <button
                  type="button"
                  onClick={() => setMicGranted(true)}
                  disabled={micGranted}
                  className="w-full py-2 rounded-lg bg-[#A8C7FA] text-[#062E6F] text-xs font-semibold disabled:opacity-50 transition-opacity duration-150 cursor-pointer"
                >
                  {micGranted ? 'Microphone autorisé' : 'Autoriser le microphone'}
                </button>
              </div>

              {/* Block 2: Gemini API Key */}
              <div className="rounded-xl bg-[#262729] border border-[#333538] p-3.5 space-y-2.5">
                <p className="text-[13px] font-semibold text-[#E3E3E3]">
                  2. Clé API Google Gemini
                </p>
                <div className="flex items-center gap-1.5">
                  <input
                    type={showKey ? 'text' : 'password'}
                    value={apiKeyInput}
                    onChange={(e) => setApiKeyInput(e.target.value)}
                    placeholder="AIzaSy..."
                    aria-label="Clé API Google Gemini"
                    className="flex-1 min-w-0 rounded-lg bg-[#1E1F20] border border-[#333538] px-2.5 py-2 text-xs text-[#E3E3E3] placeholder:text-[#9AA0A6] focus:outline-none focus:border-[#A8C7FA]"
                  />
                  <button
                    type="button"
                    onClick={() => setShowKey((s) => !s)}
                    aria-label={showKey ? 'Masquer la clé' : 'Afficher la clé'}
                    className="p-2 rounded-lg text-[#A8C7FA] hover:bg-[#2D2E30] cursor-pointer"
                  >
                    {showKey ? <EyeOff className="w-4 h-4" /> : <Eye className="w-4 h-4" />}
                  </button>
                </div>
                <div className="flex items-center gap-2">
                  <button
                    type="button"
                    onClick={() => {
                      const val = apiKeyInput.trim() || 'AIzaSyDemoKeyExempleClavierVocalIA';
                      setApiKeyInput(val);
                      setApiKeyMessage("Clé API enregistrée dans les préférences de l'application.");
                      setApiKeyMessageType('ok');
                    }}
                    className="flex-1 py-2 rounded-lg bg-[#A8C7FA] text-[#062E6F] text-xs font-semibold cursor-pointer"
                  >
                    Coller / Enregistrer
                  </button>
                  <button
                    type="button"
                    onClick={() => {
                      if (!apiKeyInput.trim()) {
                        setApiKeyMessage('Veuillez saisir ou coller une clé avant de tester.');
                        setApiKeyMessageType('error');
                        return;
                      }
                      setApiKeyMessage(
                        'Clé API valide avec gemini-3.5-flash-lite. Réponse test : « Salut, ça va ? On se voit ce soir ? »'
                      );
                      setApiKeyMessageType('ok');
                    }}
                    className="px-3 py-2 rounded-lg border border-[#A8C7FA] text-[#A8C7FA] text-xs font-medium cursor-pointer"
                  >
                    Tester la clé
                  </button>
                </div>
                <p
                  className={`text-[11px] leading-snug ${
                    apiKeyMessageType === 'ok'
                      ? 'text-[#81C995]'
                      : apiKeyMessageType === 'error'
                        ? 'text-[#F28B82]'
                        : 'text-[#9AA0A6]'
                  }`}
                >
                  {apiKeyMessage}
                </p>
              </div>

              {/* Block 3: Enable Android IME */}
              <div className="rounded-xl bg-[#262729] border border-[#333538] p-3.5 space-y-2.5">
                <p className="text-[13px] font-semibold text-[#E3E3E3]">
                  3. Activer le clavier Android
                </p>
                <p className={`text-xs ${imeEnabled ? 'text-[#81C995]' : 'text-[#FDD663]'}`}>
                  {imeEnabled
                    ? 'Statut : ClavierVocalIA activé dans Android'
                    : 'Statut : Non encore activé dans les paramètres système'}
                </p>
                <button
                  type="button"
                  onClick={() => setImeEnabled((v) => !v)}
                  className="w-full py-2 rounded-lg bg-[#A8C7FA] text-[#062E6F] text-xs font-semibold cursor-pointer"
                >
                  Ouvrir les réglages clavier Android
                </button>
              </div>
            </div>
          )}
        </div>
      </div>

      {/* Quick realistic test phrases below the phone */}
      {screenMode === 'ime' && (
        <div className="max-w-[390px] mx-auto w-full pt-1">
          <p className="text-xs text-[#52525B] mb-2">
            Tester une dictée simulée (ou appuyez sur le micro pour dicter) :
          </p>
          <div className="flex flex-wrap gap-2">
            {DICTATION_SCENARIOS.map((sc) => (
              <button
                key={sc.id}
                type="button"
                disabled={voiceState !== 'idle'}
                onClick={() => runSimulatedScenario(sc)}
                className="px-2.5 py-1.5 text-xs font-medium text-[#18181B] bg-[#F4F3EF] hover:bg-[#EAE8E1] border border-black/8 rounded-md transition-colors duration-150 disabled:opacity-50 whitespace-nowrap cursor-pointer"
              >
                {sc.label}
              </button>
            ))}
          </div>
        </div>
      )}
    </div>
  );
}
