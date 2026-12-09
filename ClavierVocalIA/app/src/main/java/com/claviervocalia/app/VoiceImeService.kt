package com.claviervocalia.app

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.inputmethodservice.InputMethodService
import android.media.MediaRecorder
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
import java.io.File
import java.util.Locale
import kotlin.math.sqrt

class VoiceImeService : InputMethodService() {

    private enum class VoiceState {
        IDLE,
        LISTENING,
        PROCESSING
    }

    private lateinit var prefs: PrefsManager

    private var btnMic: ImageButton? = null
    private var viewVoiceRing: View? = null
    private var tvStatus: TextView? = null
    private var tvSlideCancel: TextView? = null
    private var btnBackspace: ImageButton? = null
    private var btnEnter: ImageButton? = null
    private var btnSwitchKeyboard: ImageButton? = null

    private var voiceState: VoiceState = VoiceState.IDLE

    // Mode principal (en ligne + clé API) : enregistrement AAC silencieux continu -> Gemini direct
    // Zéro "ding/dong", zéro coupure, zéro perte de mots pendant les pauses.
    private var mediaRecorder: MediaRecorder? = null
    private var currentAudioFile: File? = null
    private var recordingStartTimeMs: Long = 0L
    private var usingDirectAudio: Boolean = false
    private var smoothedVoiceLevel: Float = 0f

    // Mode repli (hors connexion ou sans clé API) : SpeechRecognizer local Android
    private var speechRecognizer: SpeechRecognizer? = null
    private var lastPartialText: String = ""

    // Push-to-Talk + Glisser vers la gauche pour annuler
    private var isHoldingMic: Boolean = false
    private var micPressDownTimeMs: Long = 0L
    private var startedOnCurrentPress: Boolean = false
    private var touchDownRawX: Float = 0f
    private var isSlideCancelArmed: Boolean = false

    private val mainHandler = Handler(Looper.getMainLooper())
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var activeFormatJob: Job? = null

    private val recordingTimerRunnable = object : Runnable {
        override fun run() {
            if (voiceState == VoiceState.LISTENING && usingDirectAudio) {
                val elapsedSec = ((SystemClock.elapsedRealtime() - recordingStartTimeMs) / 1000L)
                    .coerceAtLeast(0L)
                val minutes = elapsedSec / 60L
                val seconds = elapsedSec % 60L
                val formatted = String.format(Locale.FRANCE, "%d:%02d", minutes, seconds)
                val actionHint = if (isHoldingMic) "relâchez pour finir" else "appuyez pour finir"
                tvStatus?.text = "Écoute · $formatted ($actionHint)"
                mainHandler.postDelayed(this, 500L)
            }
        }
    }

    private val amplitudePollRunnable = object : Runnable {
        override fun run() {
            if (voiceState == VoiceState.LISTENING && usingDirectAudio) {
                val amp = try {
                    mediaRecorder?.maxAmplitude ?: 0
                } catch (_: Exception) {
                    0
                }
                val linear = (amp.coerceAtLeast(0).toFloat() / 12000f).coerceIn(0f, 1f)
                val curved = sqrt(linear.toDouble()).toFloat()
                updateVoiceRingLevel(curved)
                mainHandler.postDelayed(this, AMPLITUDE_POLL_MS)
            }
        }
    }

    private val cancelNoticeRunnable = Runnable {
        if (voiceState == VoiceState.IDLE) {
            tvStatus?.text = getString(R.string.status_idle)
            tvStatus?.setTextColor(ContextCompat.getColor(this, R.color.gboard_text_secondary))
        }
    }

    private val delayedStopRunnable = Runnable {
        executeStopDictation()
    }

    private val stopSafetyRunnable = Runnable {
        if (voiceState == VoiceState.PROCESSING && activeFormatJob == null) {
            val recovered = lastPartialText.trim()
            lastPartialText = ""
            stopAndReleaseRecognizer()
            if (recovered.isNotEmpty()) {
                commitFormattedText(GeminiFormatter.capitalizeFallback(recovered))
            }
            updateUiState(VoiceState.IDLE)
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
        viewVoiceRing = rootView.findViewById(R.id.viewVoiceRing)
        tvStatus = rootView.findViewById(R.id.tvStatus)
        tvSlideCancel = rootView.findViewById(R.id.tvSlideCancel)
        btnBackspace = rootView.findViewById(R.id.btnBackspace)
        btnEnter = rootView.findViewById(R.id.btnEnter)
        btnSwitchKeyboard = rootView.findViewById(R.id.btnSwitchKeyboard)

        val density = resources.displayMetrics.density
        val cancelThresholdPx = SLIDE_CANCEL_THRESHOLD_DP * density
        val maxVisualShiftPx = SLIDE_MAX_VISUAL_SHIFT_DP * density

        // Push-to-Talk : maintenez pour parler, glissez vers la gauche pour annuler, relâchez pour envoyer.
        // Un appui court (< 350 ms) fonctionne aussi en mode mains libres (rappuyez pour arrêter).
        btnMic?.setOnTouchListener { view, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    if (voiceState == VoiceState.PROCESSING) return@setOnTouchListener true
                    view.isPressed = true
                    view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    micPressDownTimeMs = SystemClock.elapsedRealtime()
                    touchDownRawX = event.rawX
                    isSlideCancelArmed = false

                    if (voiceState == VoiceState.IDLE) {
                        isHoldingMic = true
                        startedOnCurrentPress = true
                        startDictation()
                    } else if (voiceState == VoiceState.LISTENING) {
                        startedOnCurrentPress = false
                        isHoldingMic = false
                        stopDictationManually(withTailDelay = false)
                    }
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    if (startedOnCurrentPress && isHoldingMic && voiceState == VoiceState.LISTENING) {
                        val deltaX = event.rawX - touchDownRawX
                        val dragLeftPx = (-deltaX).coerceAtLeast(0f)
                        val shiftX = -dragLeftPx.coerceAtMost(maxVisualShiftPx)
                        btnMic?.translationX = shiftX
                        viewVoiceRing?.translationX = shiftX

                        val armed = dragLeftPx >= cancelThresholdPx
                        if (armed && !isSlideCancelArmed) {
                            isSlideCancelArmed = true
                            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                            applySlideCancelVisual(armed = true)
                        } else if (!armed && isSlideCancelArmed) {
                            isSlideCancelArmed = false
                            applySlideCancelVisual(armed = false)
                        }
                    }
                    true
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    view.isPressed = false
                    resetMicPositionAnimated()

                    if (startedOnCurrentPress && voiceState == VoiceState.LISTENING) {
                        if (isSlideCancelArmed) {
                            isSlideCancelArmed = false
                            startedOnCurrentPress = false
                            isHoldingMic = false
                            cancelActiveDictationWithNotice()
                            return@setOnTouchListener true
                        }

                        val heldDurationMs = SystemClock.elapsedRealtime() - micPressDownTimeMs
                        isHoldingMic = false
                        tvSlideCancel?.visibility = View.INVISIBLE

                        if (heldDurationMs >= HOLD_THRESHOLD_MS) {
                            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                            stopDictationManually(withTailDelay = true)
                        } else {
                            if (usingDirectAudio) {
                                mainHandler.removeCallbacks(recordingTimerRunnable)
                                mainHandler.post(recordingTimerRunnable)
                            } else {
                                tvStatus?.text = getString(R.string.status_listening)
                            }
                        }
                    }
                    startedOnCurrentPress = false
                    isSlideCancelArmed = false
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
        isHoldingMic = false
        startedOnCurrentPress = false
        isSlideCancelArmed = false
        usingDirectAudio = false
        lastPartialText = ""
        smoothedVoiceLevel = 0f
        mainHandler.removeCallbacks(backspaceRepeatRunnable)
        mainHandler.removeCallbacks(recordingTimerRunnable)
        mainHandler.removeCallbacks(amplitudePollRunnable)
        mainHandler.removeCallbacks(cancelNoticeRunnable)
        mainHandler.removeCallbacks(delayedStopRunnable)
        mainHandler.removeCallbacks(stopSafetyRunnable)
        activeFormatJob?.cancel()
        activeFormatJob = null
        releaseMediaRecorder(deleteFile = true)
        stopAndReleaseRecognizer()
        hideVoiceRingImmediately()
        btnMic?.animate()?.cancel()
        btnMic?.translationX = 0f
    }

    private fun cancelActiveDictationWithNotice() {
        cancelAllDictationWork()
        updateUiState(VoiceState.IDLE)
        tvStatus?.text = getString(R.string.status_cancelled)
        tvStatus?.setTextColor(ContextCompat.getColor(this, R.color.status_error))
        mainHandler.removeCallbacks(cancelNoticeRunnable)
        mainHandler.postDelayed(cancelNoticeRunnable, CANCEL_NOTICE_DURATION_MS)
    }

    private fun startDictation() {
        if (!hasRecordAudioPermission()) {
            isHoldingMic = false
            startedOnCurrentPress = false
            tvStatus?.text = getString(R.string.status_permission_needed)
            return
        }

        val keepHold = isHoldingMic
        val keepStarted = startedOnCurrentPress
        cancelAllDictationWork()
        isHoldingMic = keepHold
        startedOnCurrentPress = keepStarted

        val hasApiKey = prefs.hasApiKey()
        if (isNetworkConnected() && hasApiKey) {
            if (startDirectAudioRecording()) {
                return
            }
        }

        // Repli hors connexion ou sans clé API : SpeechRecognizer local Android
        startOfflineSpeechRecognizer()
    }

    private fun startDirectAudioRecording(): Boolean {
        return try {
            val outFile = File(cacheDir, "dictation_temp.aac")
            if (outFile.exists()) outFile.delete()

            val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(this)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }

            recorder.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.AAC_ADTS)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioChannels(1)
                setAudioSamplingRate(16000)
                setAudioEncodingBitRate(32000)
                setOutputFile(outFile.absolutePath)
                prepare()
                start()
            }

            mediaRecorder = recorder
            currentAudioFile = outFile
            recordingStartTimeMs = SystemClock.elapsedRealtime()
            usingDirectAudio = true
            smoothedVoiceLevel = 0f
            updateUiState(VoiceState.LISTENING)
            mainHandler.removeCallbacks(recordingTimerRunnable)
            mainHandler.post(recordingTimerRunnable)
            mainHandler.removeCallbacks(amplitudePollRunnable)
            mainHandler.post(amplitudePollRunnable)
            true
        } catch (_: Exception) {
            releaseMediaRecorder(deleteFile = true)
            usingDirectAudio = false
            false
        }
    }

    private fun startOfflineSpeechRecognizer() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            isHoldingMic = false
            startedOnCurrentPress = false
            updateUiState(VoiceState.IDLE)
            tvStatus?.text = getString(R.string.status_speech_unavailable)
            return
        }

        usingDirectAudio = false
        lastPartialText = ""
        smoothedVoiceLevel = 0f

        val recognizer = try {
            SpeechRecognizer.createSpeechRecognizer(this)
        } catch (_: Exception) {
            isHoldingMic = false
            updateUiState(VoiceState.IDLE)
            tvStatus?.text = getString(R.string.status_speech_unavailable)
            return
        }

        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) = Unit
            override fun onBeginningOfSpeech() = Unit

            override fun onRmsChanged(rmsdB: Float) {
                if (voiceState == VoiceState.LISTENING && !usingDirectAudio) {
                    val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                    updateVoiceRingLevel(normalized)
                }
            }

            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit

            override fun onError(error: Int) {
                mainHandler.removeCallbacks(stopSafetyRunnable)
                val recovered = lastPartialText.trim()
                lastPartialText = ""
                stopAndReleaseRecognizer()
                if (recovered.isNotEmpty()) {
                    commitFormattedText(GeminiFormatter.capitalizeFallback(recovered))
                }
                updateUiState(VoiceState.IDLE)
            }

            override fun onResults(results: Bundle?) {
                mainHandler.removeCallbacks(stopSafetyRunnable)
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val raw = matches?.firstOrNull()?.trim().orEmpty().ifEmpty { lastPartialText.trim() }
                lastPartialText = ""
                stopAndReleaseRecognizer()
                if (raw.isNotEmpty()) {
                    commitFormattedText(GeminiFormatter.capitalizeFallback(raw))
                }
                updateUiState(VoiceState.IDLE)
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
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fr-FR")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "fr-FR")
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

    private fun stopDictationManually(withTailDelay: Boolean) {
        isHoldingMic = false
        isSlideCancelArmed = false
        mainHandler.removeCallbacks(recordingTimerRunnable)
        mainHandler.removeCallbacks(amplitudePollRunnable)
        mainHandler.removeCallbacks(delayedStopRunnable)
        updateUiState(VoiceState.PROCESSING)

        if (withTailDelay) {
            // Petit délai de 200 ms pour ne jamais couper la toute dernière syllabe au relâchement
            mainHandler.postDelayed(delayedStopRunnable, RELEASE_TAIL_DELAY_MS)
        } else {
            executeStopDictation()
        }
    }

    private fun executeStopDictation() {
        if (usingDirectAudio) {
            finishDirectAudioAndSendToGemini()
        } else {
            val recognizer = speechRecognizer
            if (recognizer != null) {
                mainHandler.removeCallbacks(stopSafetyRunnable)
                mainHandler.postDelayed(stopSafetyRunnable, STOP_SAFETY_TIMEOUT_MS)
                try {
                    recognizer.stopListening()
                } catch (_: Exception) {
                    mainHandler.removeCallbacks(stopSafetyRunnable)
                    stopAndReleaseRecognizer()
                    if (lastPartialText.isNotBlank()) {
                        commitFormattedText(GeminiFormatter.capitalizeFallback(lastPartialText))
                        lastPartialText = ""
                    }
                    updateUiState(VoiceState.IDLE)
                }
            } else {
                updateUiState(VoiceState.IDLE)
            }
        }
    }

    private fun finishDirectAudioAndSendToGemini() {
        usingDirectAudio = false
        val audioFile = currentAudioFile
        val elapsedMs = SystemClock.elapsedRealtime() - recordingStartTimeMs

        val stoppedCleanly = stopMediaRecorderSafely()

        if (!stoppedCleanly || audioFile == null || !audioFile.exists() || elapsedMs < MIN_AUDIO_DURATION_MS) {
            audioFile?.delete()
            currentAudioFile = null
            updateUiState(VoiceState.IDLE)
            return
        }

        val audioBytes = try {
            audioFile.readBytes()
        } catch (_: Exception) {
            ByteArray(0)
        } finally {
            audioFile.delete()
            currentAudioFile = null
        }

        if (audioBytes.size < 256) {
            updateUiState(VoiceState.IDLE)
            return
        }

        val apiKey = prefs.getApiKey()
        if (apiKey.isEmpty() || !isNetworkConnected()) {
            updateUiState(VoiceState.IDLE)
            tvStatus?.text = "Connexion requise pour la dictée IA"
            return
        }

        val customDictionary = prefs.getCustomDictionaryList()

        activeFormatJob?.cancel()
        activeFormatJob = serviceScope.launch {
            try {
                val result = GeminiFormatter.transcribeAndFormatAudio(
                    apiKey = apiKey,
                    audioBytes = audioBytes,
                    mimeType = "audio/aac",
                    customDictionary = customDictionary
                )
                if (result.text.isNotEmpty()) {
                    commitFormattedText(result.text)
                    updateUiState(VoiceState.IDLE)
                } else if (!result.formattedByAi && !result.note.isNullOrBlank()) {
                    updateUiState(VoiceState.IDLE)
                    tvStatus?.text = result.note
                } else {
                    updateUiState(VoiceState.IDLE)
                }
            } finally {
                activeFormatJob = null
            }
        }
    }

    private fun updateVoiceRingLevel(rawLevel: Float) {
        val ring = viewVoiceRing ?: return
        if (voiceState != VoiceState.LISTENING || isSlideCancelArmed) return

        smoothedVoiceLevel = smoothedVoiceLevel * 0.45f + rawLevel.coerceIn(0f, 1f) * 0.55f
        val targetScale = 1.05f + smoothedVoiceLevel * 0.37f
        val targetAlpha = 0.28f + smoothedVoiceLevel * 0.57f

        if (ring.visibility != View.VISIBLE) {
            ring.visibility = View.VISIBLE
        }
        ring.animate()
            .scaleX(targetScale)
            .scaleY(targetScale)
            .alpha(targetAlpha)
            .setDuration(AMPLITUDE_POLL_MS)
            .start()
    }

    private fun hideVoiceRingImmediately() {
        viewVoiceRing?.let { ring ->
            ring.animate().cancel()
            ring.visibility = View.INVISIBLE
            ring.scaleX = 1f
            ring.scaleY = 1f
            ring.alpha = 0f
            ring.translationX = 0f
        }
    }

    private fun resetMicPositionAnimated() {
        btnMic?.animate()?.translationX(0f)?.setDuration(120L)?.start()
        viewVoiceRing?.animate()?.translationX(0f)?.setDuration(120L)?.start()
    }

    private fun applySlideCancelVisual(armed: Boolean) {
        if (armed) {
            btnMic?.setBackgroundResource(R.drawable.bg_mic_cancel)
            btnMic?.setColorFilter(ContextCompat.getColor(this, R.color.gboard_bg))
            viewVoiceRing?.visibility = View.INVISIBLE
            tvSlideCancel?.text = getString(R.string.status_release_to_cancel)
            tvSlideCancel?.setTextColor(ContextCompat.getColor(this, R.color.status_error))
        } else {
            btnMic?.setBackgroundResource(R.drawable.bg_mic_listening)
            btnMic?.setColorFilter(ContextCompat.getColor(this, R.color.gboard_bg))
            viewVoiceRing?.visibility = View.VISIBLE
            tvSlideCancel?.text = getString(R.string.status_slide_cancel_hint)
            tvSlideCancel?.setTextColor(ContextCompat.getColor(this, R.color.gboard_text_secondary))
        }
    }

    private fun stopMediaRecorderSafely(): Boolean {
        val recorder = mediaRecorder ?: return false
        mediaRecorder = null
        return try {
            recorder.stop()
            true
        } catch (_: RuntimeException) {
            false
        } finally {
            try {
                recorder.reset()
            } catch (_: Exception) {
            }
            try {
                recorder.release()
            } catch (_: Exception) {
            }
        }
    }

    private fun releaseMediaRecorder(deleteFile: Boolean) {
        mediaRecorder?.let { recorder ->
            try {
                recorder.stop()
            } catch (_: Exception) {
            }
            try {
                recorder.reset()
            } catch (_: Exception) {
            }
            try {
                recorder.release()
            } catch (_: Exception) {
            }
        }
        mediaRecorder = null
        if (deleteFile) {
            currentAudioFile?.delete()
            currentAudioFile = null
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
                hideVoiceRingImmediately()
                tvSlideCancel?.visibility = View.INVISIBLE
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

                viewVoiceRing?.let { ring ->
                    ring.visibility = View.VISIBLE
                    ring.scaleX = 1.05f
                    ring.scaleY = 1.05f
                    ring.alpha = 0.28f
                }

                if (isHoldingMic) {
                    tvSlideCancel?.text = getString(R.string.status_slide_cancel_hint)
                    tvSlideCancel?.setTextColor(ContextCompat.getColor(this, R.color.gboard_text_secondary))
                    tvSlideCancel?.visibility = View.VISIBLE
                } else {
                    tvSlideCancel?.visibility = View.INVISIBLE
                }
            }
            VoiceState.PROCESSING -> {
                hideVoiceRingImmediately()
                tvSlideCancel?.visibility = View.INVISIBLE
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
        private const val RELEASE_TAIL_DELAY_MS = 200L
        private const val MIN_AUDIO_DURATION_MS = 250L
        private const val AMPLITUDE_POLL_MS = 65L
        private const val CANCEL_NOTICE_DURATION_MS = 1300L
        private const val SLIDE_CANCEL_THRESHOLD_DP = 72f
        private const val SLIDE_MAX_VISUAL_SHIFT_DP = 48f
        private const val BACKSPACE_INITIAL_DELAY_MS = 400L
        private const val BACKSPACE_REPEAT_INTERVAL_MS = 65L
        private const val STOP_SAFETY_TIMEOUT_MS = 1400L
    }
}
