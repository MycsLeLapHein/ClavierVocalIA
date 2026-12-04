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
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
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
    private var lastPartialText: String = ""

    private val mainHandler = Handler(Looper.getMainLooper())
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var activeFormatJob: Job? = null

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

        btnMic?.setOnClickListener {
            when (voiceState) {
                VoiceState.IDLE -> startDictation()
                VoiceState.LISTENING -> stopDictationManually()
                VoiceState.PROCESSING -> Unit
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
            stopAndReleaseRecognizer()
            switchToPreviousKeyboard()
        }

        updateUiState(VoiceState.IDLE)
        return rootView
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        // Aucun service actif en arrière-plan lorsque le clavier se ferme
        mainHandler.removeCallbacks(backspaceRepeatRunnable)
        activeFormatJob?.cancel()
        activeFormatJob = null
        stopAndReleaseRecognizer()
        updateUiState(VoiceState.IDLE)
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(backspaceRepeatRunnable)
        activeFormatJob?.cancel()
        stopAndReleaseRecognizer()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun startDictation() {
        if (!hasRecordAudioPermission()) {
            tvStatus?.text = getString(R.string.status_permission_needed)
            return
        }

        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            tvStatus?.text = getString(R.string.status_speech_unavailable)
            return
        }

        stopAndReleaseRecognizer()
        lastPartialText = ""

        val recognizer = SpeechRecognizer.createSpeechRecognizer(this)
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                updateUiState(VoiceState.LISTENING)
            }

            override fun onBeginningOfSpeech() {
                updateUiState(VoiceState.LISTENING)
            }

            override fun onRmsChanged(rmsdB: Float) = Unit

            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() {
                if (voiceState == VoiceState.LISTENING) {
                    updateUiState(VoiceState.PROCESSING)
                }
            }

            override fun onError(error: Int) {
                val recoveredText = lastPartialText.trim()
                stopAndReleaseRecognizer()
                if (recoveredText.isNotEmpty() &&
                    (error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT ||
                        error == SpeechRecognizer.ERROR_NO_MATCH)
                ) {
                    processRecognizedText(recoveredText)
                } else {
                    updateUiState(VoiceState.IDLE)
                    tvStatus?.text = when (error) {
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                            getString(R.string.status_permission_needed)
                        SpeechRecognizer.ERROR_AUDIO ->
                            getString(R.string.status_mic_busy)
                        else -> getString(R.string.status_idle)
                    }
                }
            }

            override fun onResults(results: Bundle?) {
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val finalText = matches?.firstOrNull()?.trim().orEmpty()
                    .ifEmpty { lastPartialText.trim() }
                stopAndReleaseRecognizer()

                if (finalText.isNotEmpty()) {
                    processRecognizedText(finalText)
                } else {
                    updateUiState(VoiceState.IDLE)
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
        }

        try {
            speechRecognizer = recognizer
            updateUiState(VoiceState.LISTENING)
            recognizer.startListening(intent)
        } catch (_: Exception) {
            stopAndReleaseRecognizer()
            updateUiState(VoiceState.IDLE)
            tvStatus?.text = getString(R.string.status_speech_unavailable)
        }
    }

    private fun stopDictationManually() {
        val recognizer = speechRecognizer
        if (recognizer != null) {
            updateUiState(VoiceState.PROCESSING)
            recognizer.stopListening()
        } else {
            updateUiState(VoiceState.IDLE)
        }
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
            val result = GeminiFormatter.formatDictation(apiKey, rawText)
            commitFormattedText(result.text)
            updateUiState(VoiceState.IDLE)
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
                tvStatus?.text = getString(R.string.status_listening)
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
        private const val BACKSPACE_INITIAL_DELAY_MS = 400L
        private const val BACKSPACE_REPEAT_INTERVAL_MS = 65L
    }
}
