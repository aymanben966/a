package com.example.domain

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

sealed interface MicStatus {
    data object Stopped : MicStatus
    data object Listening : MicStatus
    data object Processing : MicStatus
    data object Unavailable : MicStatus
    data class Error(val message: String, val code: Int = -1) : MicStatus
}

data class TranscriptEvent(
    val text: String,
    val candidates: List<String> = listOf(text),
    val isFinal: Boolean,
)

class VoiceRecognizerManager(context: Context) {

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private var continuousModeRequested = false
    private var isManuallyStopped = true
    private var isRecognizing = false
    private var consecutiveErrors = 0
    private var preferOffline = false
    private var languageIndex = 0

    private val languageFallbacks: List<String> = buildList {
        val deviceLang = Locale.getDefault().toLanguageTag()
        if (deviceLang.startsWith("ar", ignoreCase = true)) {
            add(deviceLang)
        }
        add("ar-SA")
        add("ar-EG")
        add("ar")
    }.distinct()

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
            startInternal(recreate = false)
        }
    }

    private val recreateAndStartRunnable = Runnable {
        if (!isManuallyStopped) {
            startInternal(recreate = true)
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
            consecutiveErrors = 0
            mainHandler.removeCallbacks(restartRunnable)
            mainHandler.removeCallbacks(recreateAndStartRunnable)

            // Update status immediately so UI pulses and reacts right away
            _micStatus.value = MicStatus.Listening
            _rmsLevel.value = 0.22f

            if (isRecognizing) {
                // Avoid calling cancel() and startListening() in the exact same frame
                destroyRecognizerInternal()
                mainHandler.postDelayed(recreateAndStartRunnable, 140L)
            } else {
                startInternal(recreate = false)
            }
        }
    }

    fun stopListening() {
        mainHandler.post {
            isManuallyStopped = true
            continuousModeRequested = false
            consecutiveErrors = 0
            mainHandler.removeCallbacks(restartRunnable)
            mainHandler.removeCallbacks(recreateAndStartRunnable)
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
            mainHandler.removeCallbacks(recreateAndStartRunnable)
            _rmsLevel.value = 0f
            destroyRecognizerInternal()
        }
    }

    private fun destroyRecognizerInternal() {
        try {
            speechRecognizer?.setRecognitionListener(null)
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        } catch (_: Exception) {
        }
        speechRecognizer = null
        isRecognizing = false
    }

    private fun ensureRecognizer(forceRecreate: Boolean) {
        if (forceRecreate) {
            destroyRecognizerInternal()
        }
        if (speechRecognizer == null && isAvailable) {
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(appContext).apply {
                setRecognitionListener(listener)
            }
        }
    }

    private fun startInternal(recreate: Boolean) {
        if (isManuallyStopped) return
        ensureRecognizer(forceRecreate = recreate)
        val recognizer = speechRecognizer ?: run {
            _micStatus.value = MicStatus.Unavailable
            return
        }

        val currentLanguage = languageFallbacks[languageIndex.coerceIn(0, languageFallbacks.lastIndex)]
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, currentLanguage)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, currentLanguage)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, preferOffline)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.packageName)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1600L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1100L)
        }

        try {
            isRecognizing = true
            _micStatus.value = MicStatus.Listening
            recognizer.startListening(intent)
            Log.d(TAG, "Started SpeechRecognizer lang=$currentLanguage preferOffline=$preferOffline")
        } catch (e: SecurityException) {
            isRecognizing = false
            isManuallyStopped = true
            continuousModeRequested = false
            _rmsLevel.value = 0f
            _micStatus.value = MicStatus.Error("يرجى منح إذن الميكروفون للتسبيح الصوتي.")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start listening", e)
            isRecognizing = false
            _rmsLevel.value = 0f
            destroyRecognizerInternal()
            _micStatus.value = MicStatus.Error("تعذر تشغيل الميكروفون حالياً، اضغط لإعادة المحاولة.")
        }
    }

    private fun scheduleRestart(delayMs: Long = 260L, recreate: Boolean = false) {
        if (continuousModeRequested && !isManuallyStopped) {
            mainHandler.removeCallbacks(restartRunnable)
            mainHandler.removeCallbacks(recreateAndStartRunnable)
            mainHandler.postDelayed(
                if (recreate) recreateAndStartRunnable else restartRunnable,
                delayMs,
            )
        }
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            if (!isManuallyStopped) {
                consecutiveErrors = 0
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
            val normalized = ((rmsdB + 2f) / 12f).coerceIn(0.08f, 1f)
            _rmsLevel.value = if (isManuallyStopped) 0f else normalized
        }

        override fun onBufferReceived(buffer: ByteArray?) = Unit

        override fun onEndOfSpeech() {
            _rmsLevel.value = 0.2f
            if (!isManuallyStopped) {
                _micStatus.value = MicStatus.Processing
            }
        }

        override fun onError(error: Int) {
            isRecognizing = false
            _rmsLevel.value = 0f
            Log.w(TAG, "SpeechRecognizer onError code=$error")

            if (isManuallyStopped) {
                _micStatus.value = MicStatus.Stopped
                return
            }

            when (error) {
                SpeechRecognizer.ERROR_NO_MATCH,
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                    if (continuousModeRequested) {
                        scheduleRestart(delayMs = 200L, recreate = false)
                    } else {
                        _micStatus.value = MicStatus.Stopped
                    }
                }

                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> {
                    consecutiveErrors++
                    if (consecutiveErrors <= 3) {
                        scheduleRestart(delayMs = 420L, recreate = true)
                    } else {
                        isManuallyStopped = true
                        continuousModeRequested = false
                        _micStatus.value = MicStatus.Error("خدمة الصوت مشغولة حالياً، اضغط لإعادة المحاولة.", error)
                    }
                }

                SpeechRecognizer.ERROR_CLIENT -> {
                    consecutiveErrors++
                    destroyRecognizerInternal()
                    if (continuousModeRequested && consecutiveErrors <= 2) {
                        scheduleRestart(delayMs = 380L, recreate = true)
                    } else {
                        isManuallyStopped = true
                        continuousModeRequested = false
                        _micStatus.value = MicStatus.Error(
                            "تعذر بدء التعرف الصوتي على هذا الجهاز. تأكد من تفعيل خدمة Google الصوتية.",
                            error,
                        )
                    }
                }

                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                    isManuallyStopped = true
                    continuousModeRequested = false
                    _micStatus.value = MicStatus.Error("يرجى منح إذن الميكروفون للتسبيح الصوتي.", error)
                }

                SpeechRecognizer.ERROR_AUDIO -> {
                    isManuallyStopped = true
                    continuousModeRequested = false
                    _micStatus.value = MicStatus.Error("تعذر الوصول إلى الميكروفون (تأكد أنه غير مستخدم بتطبيق آخر).", error)
                }

                SpeechRecognizer.ERROR_NETWORK,
                SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> {
                    consecutiveErrors++
                    if (!preferOffline && consecutiveErrors == 1) {
                        // Try offline Arabic pack if network is down
                        preferOffline = true
                        scheduleRestart(delayMs = 350L, recreate = true)
                    } else {
                        _micStatus.value = MicStatus.Error(
                            "التعرف الصوتي يحتاج اتصالاً بالإنترنت أو حزمة اللغة العربية دون إنترنت. العداد اليدوي جاهز.",
                            error,
                        )
                        isManuallyStopped = true
                        continuousModeRequested = false
                        preferOffline = false
                    }
                }

                SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
                SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> {
                    if (preferOffline) {
                        preferOffline = false
                        scheduleRestart(delayMs = 280L, recreate = true)
                    } else if (languageIndex < languageFallbacks.lastIndex) {
                        languageIndex++
                        scheduleRestart(delayMs = 280L, recreate = true)
                    } else {
                        isManuallyStopped = true
                        continuousModeRequested = false
                        _micStatus.value = MicStatus.Error(
                            "اللغة العربية غير مفعّلة في خدمة التعرف الصوتي على الجهاز.",
                            error,
                        )
                    }
                }

                else -> {
                    consecutiveErrors++
                    if (continuousModeRequested && consecutiveErrors <= 2) {
                        scheduleRestart(delayMs = 500L, recreate = true)
                    } else {
                        isManuallyStopped = true
                        continuousModeRequested = false
                        _micStatus.value = MicStatus.Error(
                            "حدث خطأ في خدمة التعرف الصوتي (رمز $error). اضغط لإعادة المحاولة.",
                            error,
                        )
                    }
                }
            }
        }

        override fun onResults(results: Bundle?) {
            isRecognizing = false
            consecutiveErrors = 0
            _rmsLevel.value = 0f
            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                .orEmpty()
            if (matches.isNotEmpty()) {
                val best = matches.first()
                _lastTranscript.value = best
                _transcriptEvents.tryEmit(
                    TranscriptEvent(text = best, candidates = matches, isFinal = true)
                )
            }
            if (continuousModeRequested && !isManuallyStopped) {
                scheduleRestart(delayMs = 160L, recreate = false)
            } else {
                _micStatus.value = MicStatus.Stopped
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                .orEmpty()
            if (matches.isNotEmpty()) {
                val best = matches.first()
                _lastTranscript.value = best
                _transcriptEvents.tryEmit(
                    TranscriptEvent(text = best, candidates = matches, isFinal = false)
                )
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    companion object {
        private const val TAG = "VoiceRecognizerManager"
    }
}
