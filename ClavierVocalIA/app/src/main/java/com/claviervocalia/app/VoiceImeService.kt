package com.claviervocalia.app

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.inputmethodservice.InputMethodService
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.ImageButton
import android.widget.TextView
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class VoiceImeService : InputMethodService() {

    private enum class VoiceState {
        IDLE,
        LISTENING,
        PROCESSING
    }

    private lateinit var prefs: PrefsManager

    private var btnMic: ImageButton? = null
    private var tvStatus: TextView? = null
    private var btnBackspace: ImageButton? = null
    private var btnEnter: ImageButton? = null
    private var btnSwitchKeyboard: ImageButton? = null

    private var speechRecognizer: SpeechRecognizer? = null
    private var voiceState: VoiceState = VoiceState.IDLE

    private val dictatedSegments = mutableListOf<String>()
    private var lastPartialText: String = ""
    private var isUserDictating: Boolean = false
    private var isHoldingMic: Boolean = false
    private var micPressDownTimeMs: Long = 0L
    private var startedOnCurrentPress: Boolean = false
    private var consecutiveSilentCycles: Int = 0

    private val mainHandler = Handler(Looper.getMainLooper())
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var activeFormatJob: Job? = null

    private val restartListeningRunnable = Runnable {
        if (isUserDictating && voiceState == VoiceState.LISTENING) {
            launchSpeechSession()
        }
    }

    private val delayedStopRunnable = Runnable {
        executeStopDictation()
    }

    private val stopSafetyRunnable = Runnable {
        if (!isUserDictating && voiceState == VoiceState.PROCESSING && activeFormatJob == null) {
            if (lastPartialText.isNotBlank()) {
                dictatedSegments.add(lastPartialText.trim())
                lastPartialText = ""
            }
            stopAndReleaseRecognizer()
            finishAndFormatAll()
        }
    }

    private val backspaceRepeatRunnable = object : Runnable {
        override fun run() {
            currentInputConnection?.deleteSurroundingText(1, 0)
            mainHandler.postDelayed(this, BACKSPACE_REPEAT_INTERVAL_MS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        prefs = PrefsManager(this)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreateInputView(): View {
        val rootView = layoutInflater.inflate(R.layout.keyboard_view, null)

        btnMic = rootView.findViewById(R.id.btnMic)
        tvStatus = rootView.findViewById(R.id.tvStatus)
        btnBackspace = rootView.findViewById(R.id.btnBackspace)
        btnEnter = rootView.findViewById(R.id.btnEnter)
        btnSwitchKeyboard = rootView.findViewById(R.id.btnSwitchKeyboard)

        // Push-to-Talk : maintenez appuyé pour parler et relâchez pour valider.
        // Un appui court (< 350 ms) fonctionne aussi en mode mains libres (rappuyez pour arrêter).
        btnMic?.setOnTouchListener { view, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    if (voiceState == VoiceState.PROCESSING) return@setOnTouchListener true
                    view.isPressed = true
                    view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    micPressDownTimeMs = SystemClock.elapsedRealtime()

                    if (voiceState == VoiceState.IDLE) {
                        isHoldingMic = true
                        startedOnCurrentPress = true
                        startDictation()
                    } else if (voiceState == VoiceState.LISTENING) {
                        // L'utilisateur était en mode appui court et rappuie pour arrêter
                        startedOnCurrentPress = false
                        isHoldingMic = false
                        stopDictationManually(withTailDelay = false)
                    }
                    true
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    view.isPressed = false
                    if (startedOnCurrentPress && voiceState == VoiceState.LISTENING) {
                        val heldDurationMs = SystemClock.elapsedRealtime() - micPressDownTimeMs
                        isHoldingMic = false
                        if (heldDurationMs >= HOLD_THRESHOLD_MS) {
                            // Mode Push-to-Talk : relâchement = fin de dictée immédiate
                            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                            stopDictationManually(withTailDelay = true)
                        } else {
                            // Appui court : reste en écoute mains libres jusqu'au prochain appui
                            tvStatus?.text = getString(R.string.status_listening)
                        }
                    }
                    startedOnCurrentPress = false
                    true
                }

                else -> false
            }
        }

        btnEnter?.setOnClickListener {
            currentInputConnection?.let { ic ->
                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
            }
        }

        btnBackspace?.setOnTouchListener { view, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    view.isPressed = true
                    currentInputConnection?.deleteSurroundingText(1, 0)
                    mainHandler.removeCallbacks(backspaceRepeatRunnable)
                    mainHandler.postDelayed(backspaceRepeatRunnable, BACKSPACE_INITIAL_DELAY_MS)
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    view.isPressed = false
                    mainHandler.removeCallbacks(backspaceRepeatRunnable)
                    true
                }
                else -> false
            }
        }

        btnSwitchKeyboard?.setOnClickListener {
            cancelAllDictationWork()
            switchToPreviousKeyboard()
        }

        updateUiState(VoiceState.IDLE)
        return rootView
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        // Aucun service actif en arrière-plan lorsque le clavier se ferme
        cancelAllDictationWork()
        updateUiState(VoiceState.IDLE)
    }

    override fun onDestroy() {
        cancelAllDictationWork()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun cancelAllDictationWork() {
        isUserDictating = false
        isHoldingMic = false
        startedOnCurrentPress = false
        consecutiveSilentCycles = 0
        dictatedSegments.clear()
        lastPartialText = ""
        mainHandler.removeCallbacks(backspaceRepeatRunnable)
        mainHandler.removeCallbacks(restartListeningRunnable)
        mainHandler.removeCallbacks(delayedStopRunnable)
        mainHandler.removeCallbacks(stopSafetyRunnable)
        activeFormatJob?.cancel()
        activeFormatJob = null
        stopAndReleaseRecognizer()
    }

    private fun startDictation() {
        if (!hasRecordAudioPermission()) {
            isHoldingMic = false
            startedOnCurrentPress = false
            tvStatus?.text = getString(R.string.status_permission_needed)
            return
        }

        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            isHoldingMic = false
            startedOnCurrentPress = false
            tvStatus?.text = getString(R.string.status_speech_unavailable)
            return
        }

        val keepHold = isHoldingMic
        val keepStarted = startedOnCurrentPress
        cancelAllDictationWork()
        isHoldingMic = keepHold
        startedOnCurrentPress = keepStarted
        isUserDictating = true
        consecutiveSilentCycles = 0
        updateUiState(VoiceState.LISTENING)
        launchSpeechSession()
    }

    private fun launchSpeechSession() {
        stopAndReleaseRecognizer()
        lastPartialText = ""

        val recognizer = try {
            SpeechRecognizer.createSpeechRecognizer(this)
        } catch (_: Exception) {
            isUserDictating = false
            isHoldingMic = false
            updateUiState(VoiceState.IDLE)
            tvStatus?.text = getString(R.string.status_speech_unavailable)
            return
        }

        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                if (isUserDictating) {
                    updateUiState(VoiceState.LISTENING)
                }
            }

            override fun onBeginningOfSpeech() {
                consecutiveSilentCycles = 0
                if (isUserDictating) {
                    updateUiState(VoiceState.LISTENING)
                }
            }

            override fun onRmsChanged(rmsdB: Float) = Unit

            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() = Unit

            override fun onError(error: Int) {
                mainHandler.removeCallbacks(stopSafetyRunnable)
                val recoveredPartial = lastPartialText.trim()
                if (recoveredPartial.isNotEmpty()) {
                    dictatedSegments.add(recoveredPartial)
                    lastPartialText = ""
                }
                stopAndReleaseRecognizer()

                if (!isUserDictating) {
                    finishAndFormatAll()
                    return
                }

                when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH,
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                        if (isHoldingMic) {
                            // Tant que le doigt est maintenu sur le micro, on ne coupe JAMAIS
                            mainHandler.removeCallbacks(restartListeningRunnable)
                            mainHandler.postDelayed(restartListeningRunnable, RESTART_DELAY_MS)
                        } else {
                            consecutiveSilentCycles++
                            if (dictatedSegments.isNotEmpty() && consecutiveSilentCycles >= MAX_SILENT_CYCLES_AFTER_TEXT) {
                                isUserDictating = false
                                finishAndFormatAll()
                            } else if (dictatedSegments.isEmpty() && consecutiveSilentCycles >= MAX_SILENT_CYCLES_EMPTY) {
                                isUserDictating = false
                                updateUiState(VoiceState.IDLE)
                            } else {
                                mainHandler.removeCallbacks(restartListeningRunnable)
                                mainHandler.postDelayed(restartListeningRunnable, RESTART_DELAY_MS)
                            }
                        }
                    }
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                        isUserDictating = false
                        isHoldingMic = false
                        updateUiState(VoiceState.IDLE)
                        tvStatus?.text = getString(R.string.status_permission_needed)
                    }
                    SpeechRecognizer.ERROR_AUDIO -> {
                        isUserDictating = false
                        isHoldingMic = false
                        if (dictatedSegments.isNotEmpty()) {
                            finishAndFormatAll()
                        } else {
                            updateUiState(VoiceState.IDLE)
                            tvStatus?.text = getString(R.string.status_mic_busy)
                        }
                    }
                    else -> {
                        if (isHoldingMic) {
                            mainHandler.removeCallbacks(restartListeningRunnable)
                            mainHandler.postDelayed(restartListeningRunnable, RESTART_DELAY_MS)
                        } else if (dictatedSegments.isNotEmpty()) {
                            isUserDictating = false
                            finishAndFormatAll()
                        } else {
                            isUserDictating = false
                            updateUiState(VoiceState.IDLE)
                        }
                    }
                }
            }

            override fun onResults(results: Bundle?) {
                mainHandler.removeCallbacks(stopSafetyRunnable)
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val chunk = matches?.firstOrNull()?.trim().orEmpty()
                    .ifEmpty { lastPartialText.trim() }
                lastPartialText = ""

                if (chunk.isNotEmpty()) {
                    dictatedSegments.add(chunk)
                    consecutiveSilentCycles = 0
                }
                stopAndReleaseRecognizer()

                if (isUserDictating) {
                    // Relance immédiatement l'écoute tant que le doigt est maintenu ou la session active
                    mainHandler.removeCallbacks(restartListeningRunnable)
                    mainHandler.postDelayed(restartListeningRunnable, RESTART_DELAY_MS)
                } else {
                    finishAndFormatAll()
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                    .orEmpty()
                if (partial.isNotEmpty()) {
                    lastPartialText = partial
                    consecutiveSilentCycles = 0
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fr-FR")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "fr-FR")
            putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, true)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 4000L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 4000L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 10000L)
        }

        try {
            speechRecognizer = recognizer
            recognizer.startListening(intent)
        } catch (_: Exception) {
            stopAndReleaseRecognizer()
            if (dictatedSegments.isNotEmpty()) {
                isUserDictating = false
                isHoldingMic = false
                finishAndFormatAll()
            } else {
                isUserDictating = false
                isHoldingMic = false
                updateUiState(VoiceState.IDLE)
                tvStatus?.text = getString(R.string.status_speech_unavailable)
            }
        }
    }

    private fun stopDictationManually(withTailDelay: Boolean) {
        isUserDictating = false
        isHoldingMic = false
        mainHandler.removeCallbacks(restartListeningRunnable)
        mainHandler.removeCallbacks(delayedStopRunnable)
        updateUiState(VoiceState.PROCESSING)

        if (withTailDelay && speechRecognizer != null) {
            // Petit délai de 220 ms pour ne pas couper la toute dernière syllabe au relâchement
            mainHandler.postDelayed(delayedStopRunnable, RELEASE_TAIL_DELAY_MS)
        } else {
            executeStopDictation()
        }
    }

    private fun executeStopDictation() {
        val recognizer = speechRecognizer
        if (recognizer != null) {
            mainHandler.removeCallbacks(stopSafetyRunnable)
            mainHandler.postDelayed(stopSafetyRunnable, STOP_SAFETY_TIMEOUT_MS)
            try {
                recognizer.stopListening()
            } catch (_: Exception) {
                mainHandler.removeCallbacks(stopSafetyRunnable)
                stopAndReleaseRecognizer()
                finishAndFormatAll()
            }
        } else {
            finishAndFormatAll()
        }
    }

    private fun finishAndFormatAll() {
        mainHandler.removeCallbacks(restartListeningRunnable)
        mainHandler.removeCallbacks(delayedStopRunnable)
        mainHandler.removeCallbacks(stopSafetyRunnable)

        if (lastPartialText.isNotBlank()) {
            dictatedSegments.add(lastPartialText.trim())
            lastPartialText = ""
        }

        val combinedRaw = dictatedSegments.joinToString(" ").trim()
        dictatedSegments.clear()
        consecutiveSilentCycles = 0

        if (combinedRaw.isEmpty()) {
            updateUiState(VoiceState.IDLE)
            return
        }

        processRecognizedText(combinedRaw)
    }

    private fun processRecognizedText(rawText: String) {
        updateUiState(VoiceState.PROCESSING)

        if (!isNetworkConnected()) {
            commitFormattedText(GeminiFormatter.capitalizeFallback(rawText))
            updateUiState(VoiceState.IDLE)
            return
        }

        val apiKey = prefs.getApiKey()
        if (apiKey.isEmpty()) {
            commitFormattedText(GeminiFormatter.capitalizeFallback(rawText))
            updateUiState(VoiceState.IDLE)
            return
        }

        activeFormatJob?.cancel()
        activeFormatJob = serviceScope.launch {
            try {
                val result = GeminiFormatter.formatDictation(apiKey, rawText)
                commitFormattedText(result.text)
            } finally {
                activeFormatJob = null
                updateUiState(VoiceState.IDLE)
            }
        }
    }

    private fun commitFormattedText(formattedText: String) {
        if (formattedText.isEmpty()) return
        val ic = currentInputConnection ?: return

        val beforeCursor = ic.getTextBeforeCursor(1, 0)
        val needsLeadingSpace = !beforeCursor.isNullOrEmpty() &&
            !beforeCursor[0].isWhitespace()

        val textToCommit = if (needsLeadingSpace) " $formattedText" else formattedText
        ic.commitText(textToCommit, 1)
    }

    private fun switchToPreviousKeyboard() {
        val switched = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            switchToPreviousInputMethod()
        } else {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            val token = window?.window?.attributes?.token
            @Suppress("DEPRECATION")
            if (token != null) imm?.switchToLastInputMethod(token) == true else false
        }

        if (!switched) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                switchToNextInputMethod(false)
            } else {
                val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                val token = window?.window?.attributes?.token
                @Suppress("DEPRECATION")
                if (token != null) {
                    imm?.switchToNextInputMethod(token, false)
                }
            }
        }
    }

    private fun updateUiState(state: VoiceState) {
        voiceState = state
        when (state) {
            VoiceState.IDLE -> {
                tvStatus?.text = getString(R.string.status_idle)
                tvStatus?.setTextColor(ContextCompat.getColor(this, R.color.gboard_text_secondary))
                btnMic?.setBackgroundResource(R.drawable.bg_mic_idle)
                btnMic?.setColorFilter(ContextCompat.getColor(this, R.color.gboard_accent))
                btnMic?.isEnabled = true
            }
            VoiceState.LISTENING -> {
                tvStatus?.text = if (isHoldingMic) {
                    getString(R.string.status_listening_hold)
                } else {
                    getString(R.string.status_listening)
                }
                tvStatus?.setTextColor(ContextCompat.getColor(this, R.color.gboard_accent))
                btnMic?.setBackgroundResource(R.drawable.bg_mic_listening)
                btnMic?.setColorFilter(ContextCompat.getColor(this, R.color.gboard_bg))
                btnMic?.isEnabled = true
            }
            VoiceState.PROCESSING -> {
                tvStatus?.text = getString(R.string.status_processing)
                tvStatus?.setTextColor(ContextCompat.getColor(this, R.color.gboard_accent))
                btnMic?.setBackgroundResource(R.drawable.bg_mic_processing)
                btnMic?.setColorFilter(ContextCompat.getColor(this, R.color.gboard_accent))
                btnMic?.isEnabled = false
            }
        }
    }

    private fun stopAndReleaseRecognizer() {
        speechRecognizer?.let { recognizer ->
            try {
                recognizer.cancel()
            } catch (_: Exception) {
            }
            try {
                recognizer.destroy()
            } catch (_: Exception) {
            }
        }
        speechRecognizer = null
    }

    private fun hasRecordAudioPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun isNetworkConnected(): Boolean {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val capabilities = cm.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    companion object {
        private const val HOLD_THRESHOLD_MS = 350L
        private const val RELEASE_TAIL_DELAY_MS = 220L
        private const val BACKSPACE_INITIAL_DELAY_MS = 400L
        private const val BACKSPACE_REPEAT_INTERVAL_MS = 65L
        private const val RESTART_DELAY_MS = 100L
        private const val STOP_SAFETY_TIMEOUT_MS = 1400L
        private const val MAX_SILENT_CYCLES_AFTER_TEXT = 2
        private const val MAX_SILENT_CYCLES_EMPTY = 2
    }
}
