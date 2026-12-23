package com.example.domain

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface MicStatus {
    data object Stopped : MicStatus
    data object Listening : MicStatus
    data object Processing : MicStatus
    data object Unavailable : MicStatus
    data class Error(val message: String) : MicStatus
}

data class TranscriptEvent(
    val text: String,
    val isFinal: Boolean,
)

class VoiceRecognizerManager(context: Context) {

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private var continuousModeRequested = false
    private var isManuallyStopped = true
    private var isRecognizing = false
    private var activeLanguage = "ar-SA"

    private val _micStatus = MutableStateFlow<MicStatus>(
        if (SpeechRecognizer.isRecognitionAvailable(appContext)) MicStatus.Stopped
        else MicStatus.Unavailable
    )
    val micStatus: StateFlow<MicStatus> = _micStatus.asStateFlow()

    private val _rmsLevel = MutableStateFlow(0f)
    val rmsLevel: StateFlow<Float> = _rmsLevel.asStateFlow()

    private val _lastTranscript = MutableStateFlow("")
    val lastTranscript: StateFlow<String> = _lastTranscript.asStateFlow()

    private val _transcriptEvents = MutableSharedFlow<TranscriptEvent>(extraBufferCapacity = 32)
    val transcriptEvents: SharedFlow<TranscriptEvent> = _transcriptEvents.asSharedFlow()

    private val restartRunnable = Runnable {
        if (continuousModeRequested && !isManuallyStopped) {
            startInternal()
        }
    }

    val isAvailable: Boolean
        get() = SpeechRecognizer.isRecognitionAvailable(appContext)

    fun startListening(continuous: Boolean) {
        mainHandler.post {
            if (!isAvailable) {
                _micStatus.value = MicStatus.Unavailable
                return@post
            }
            continuousModeRequested = continuous
            isManuallyStopped = false
            mainHandler.removeCallbacks(restartRunnable)
            startInternal()
        }
    }

    fun stopListening() {
        mainHandler.post {
            isManuallyStopped = true
            continuousModeRequested = false
            mainHandler.removeCallbacks(restartRunnable)
            _rmsLevel.value = 0f
            try {
                speechRecognizer?.stopListening()
                speechRecognizer?.cancel()
            } catch (_: Exception) {
                // Safe teardown on vendor implementations
            }
            isRecognizing = false
            if (_micStatus.value != MicStatus.Unavailable) {
                _micStatus.value = MicStatus.Stopped
            }
        }
    }

    fun release() {
        mainHandler.post {
            isManuallyStopped = true
            continuousModeRequested = false
            mainHandler.removeCallbacks(restartRunnable)
            _rmsLevel.value = 0f
            try {
                speechRecognizer?.destroy()
            } catch (_: Exception) {
            }
            speechRecognizer = null
            isRecognizing = false
        }
    }

    private fun ensureRecognizer() {
        if (speechRecognizer == null && isAvailable) {
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(appContext).apply {
                setRecognitionListener(listener)
            }
        }
    }

    private fun startInternal() {
        ensureRecognizer()
        val recognizer = speechRecognizer ?: run {
            _micStatus.value = MicStatus.Unavailable
            return
        }

        if (isRecognizing) {
            try {
                recognizer.cancel()
            } catch (_: Exception) {
            }
        }

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, activeLanguage)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ar")
            putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1100L)
        }

        try {
            isRecognizing = true
            _micStatus.value = MicStatus.Listening
            recognizer.startListening(intent)
        } catch (e: Exception) {
            isRecognizing = false
            _rmsLevel.value = 0f
            _micStatus.value = MicStatus.Error("تعذر تشغيل الميكروفون، يمكنك المتابعة بالعد اليدوي.")
        }
    }

    private fun scheduleRestart(delayMs: Long = 260L) {
        if (continuousModeRequested && !isManuallyStopped) {
            mainHandler.removeCallbacks(restartRunnable)
            mainHandler.postDelayed(restartRunnable, delayMs)
        }
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            if (!isManuallyStopped) {
                _micStatus.value = MicStatus.Listening
            }
        }

        override fun onBeginningOfSpeech() {
            if (!isManuallyStopped) {
                _micStatus.value = MicStatus.Listening
            }
        }

        override fun onRmsChanged(rmsdB: Float) {
            // Android rmsdB ranges roughly from -2 to 10
            val normalized = ((rmsdB + 2f) / 12f).coerceIn(0.05f, 1f)
            _rmsLevel.value = if (isManuallyStopped) 0f else normalized
        }

        override fun onBufferReceived(buffer: ByteArray?) = Unit

        override fun onEndOfSpeech() {
            _rmsLevel.value = 0f
            if (!isManuallyStopped) {
                _micStatus.value = MicStatus.Processing
            }
        }

        override fun onError(error: Int) {
            isRecognizing = false
            _rmsLevel.value = 0f

            if (isManuallyStopped) {
                _micStatus.value = MicStatus.Stopped
                return
            }

            when (error) {
                SpeechRecognizer.ERROR_NO_MATCH,
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                    if (continuousModeRequested) {
                        scheduleRestart(220L)
                    } else {
                        _micStatus.value = MicStatus.Stopped
                    }
                }
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> {
                    scheduleRestart(500L)
                }
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                    isManuallyStopped = true
                    continuousModeRequested = false
                    _micStatus.value = MicStatus.Error("يرجى منح إذن الميكروفون للتسبيح الصوتي.")
                }
                SpeechRecognizer.ERROR_AUDIO -> {
                    isManuallyStopped = true
                    continuousModeRequested = false
                    _micStatus.value = MicStatus.Error("تعذر الوصول إلى مدخل الصوت حالياً.")
                }
                SpeechRecognizer.ERROR_NETWORK,
                SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> {
                    _micStatus.value = MicStatus.Error(
                        "التعرف السحابي يحتاج اتصالاً أو حزمة اللغة العربية دون إنترنت. العداد اليدوي جاهز."
                    )
                    if (continuousModeRequested) {
                        scheduleRestart(1800L)
                    }
                }
                SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
                SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> {
                    if (activeLanguage == "ar-SA") {
                        activeLanguage = "ar"
                        scheduleRestart(300L)
                    } else {
                        isManuallyStopped = true
                        continuousModeRequested = false
                        _micStatus.value = MicStatus.Unavailable
                    }
                }
                else -> {
                    if (continuousModeRequested) {
                        scheduleRestart(600L)
                    } else {
                        _micStatus.value = MicStatus.Stopped
                    }
                }
            }
        }

        override fun onResults(results: Bundle?) {
            isRecognizing = false
            _rmsLevel.value = 0f
            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val best = matches?.firstOrNull()?.trim().orEmpty()
            if (best.isNotEmpty()) {
                _lastTranscript.value = best
                _transcriptEvents.tryEmit(TranscriptEvent(best, isFinal = true))
            }
            if (continuousModeRequested && !isManuallyStopped) {
                scheduleRestart(180L)
            } else {
                _micStatus.value = MicStatus.Stopped
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val partial = matches?.firstOrNull()?.trim().orEmpty()
            if (partial.isNotEmpty()) {
                _lastTranscript.value = partial
                _transcriptEvents.tryEmit(TranscriptEvent(partial, isFinal = false))
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }
}
