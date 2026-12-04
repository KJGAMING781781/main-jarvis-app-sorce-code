package com.example.voice

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.example.model.AssistantLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class SpeechRecognitionManager(private val context: Context) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var recognizer: SpeechRecognizer? = null

    private var savedNotifMuted = false
    private var savedSysMuted = false
    private val restoreBeepsRunnable = Runnable { restoreSystemBeeps() }

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _rmsLevel = MutableStateFlow(0f)
    val rmsLevel: StateFlow<Float> = _rmsLevel.asStateFlow()

    private val _partialText = MutableStateFlow("")
    val partialText: StateFlow<String> = _partialText.asStateFlow()

    val isAvailable: Boolean
        get() = SpeechRecognizer.isRecognitionAvailable(context)

    fun startListening(
        language: AssistantLanguage,
        suppressSystemBeeps: Boolean = true,
        onResult: (String) -> Unit,
        onError: (String) -> Unit,
        onErrorCode: ((Int, String) -> Unit)? = null
    ) {
        mainHandler.post {
            if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                _isListening.value = false
                val msg = "Android speech recognition engine is unavailable on this device. Use text input in AI Chat or Home."
                onError(msg)
                onErrorCode?.invoke(SpeechRecognizer.ERROR_CLIENT, msg)
                return@post
            }

            destroyInternal()
            if (suppressSystemBeeps) {
                suppressSystemBeepsTemporarily()
            }

            val sr = runCatching {
                SpeechRecognizer.createSpeechRecognizer(context.applicationContext)
            }.getOrNull()

            if (sr == null) {
                restoreSystemBeeps()
                _isListening.value = false
                val msg = "Unable to initialize speech recognizer."
                onError(msg)
                onErrorCode?.invoke(SpeechRecognizer.ERROR_CLIENT, msg)
                return@post
            }
            recognizer = sr

            sr.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    _isListening.value = true
                    _partialText.value = ""
                    mainHandler.postDelayed({ restoreSystemBeeps() }, 220L)
                }

                override fun onBeginningOfSpeech() {}

                override fun onRmsChanged(rmsdB: Float) {
                    _rmsLevel.value = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                }

                override fun onBufferReceived(buffer: ByteArray?) {}

                override fun onEndOfSpeech() {
                    if (suppressSystemBeeps) suppressSystemBeepsTemporarily()
                    _isListening.value = false
                    _rmsLevel.value = 0f
                }

                override fun onError(error: Int) {
                    mainHandler.postDelayed({ restoreSystemBeeps() }, 160L)
                    _isListening.value = false
                    _rmsLevel.value = 0f
                    _partialText.value = ""
                    val msg = when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH -> "I didn't catch that, Sir. Please try again."
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Listening timed out, Sir."
                        SpeechRecognizer.ERROR_AUDIO -> "Microphone audio error."
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required."
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech engine busy. Retrying momentarily."
                        else -> "Speech capture interrupted (code $error)."
                    }
                    onErrorCode?.invoke(error, msg)
                    onError(msg)
                }

                override fun onResults(results: Bundle?) {
                    mainHandler.postDelayed({ restoreSystemBeeps() }, 160L)
                    _isListening.value = false
                    _rmsLevel.value = 0f
                    _partialText.value = ""
                    val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()
                    if (text.isNotEmpty()) {
                        onResult(text)
                    } else {
                        val msg = "No speech recognized, Sir."
                        onErrorCode?.invoke(SpeechRecognizer.ERROR_NO_MATCH, msg)
                        onError(msg)
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()
                    if (partial.isNotEmpty()) {
                        _partialText.value = partial
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, language.localeTag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1600L)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }
            _isListening.value = true
            runCatching { sr.startListening(intent) }.onFailure {
                restoreSystemBeeps()
                _isListening.value = false
                val msg = "Speech capture failed to start."
                onErrorCode?.invoke(SpeechRecognizer.ERROR_CLIENT, msg)
                onError(msg)
            }
        }
    }

    fun stopListening() {
        mainHandler.post {
            runCatching { recognizer?.stopListening() }
            _isListening.value = false
            _rmsLevel.value = 0f
            mainHandler.postDelayed({ restoreSystemBeeps() }, 200L)
        }
    }

    private fun suppressSystemBeepsTemporarily() {
        val am = audioManager ?: return
        mainHandler.removeCallbacks(restoreBeepsRunnable)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                if (!am.isStreamMute(AudioManager.STREAM_NOTIFICATION)) {
                    am.adjustStreamVolume(AudioManager.STREAM_NOTIFICATION, AudioManager.ADJUST_MUTE, 0)
                    savedNotifMuted = true
                }
                if (!am.isStreamMute(AudioManager.STREAM_SYSTEM)) {
                    am.adjustStreamVolume(AudioManager.STREAM_SYSTEM, AudioManager.ADJUST_MUTE, 0)
                    savedSysMuted = true
                }
            }
        }
        mainHandler.postDelayed(restoreBeepsRunnable, 6000L)
    }

    private fun restoreSystemBeeps() {
        val am = audioManager ?: return
        mainHandler.removeCallbacks(restoreBeepsRunnable)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            if (savedNotifMuted) {
                runCatching { am.adjustStreamVolume(AudioManager.STREAM_NOTIFICATION, AudioManager.ADJUST_UNMUTE, 0) }
                savedNotifMuted = false
            }
            if (savedSysMuted) {
                runCatching { am.adjustStreamVolume(AudioManager.STREAM_SYSTEM, AudioManager.ADJUST_UNMUTE, 0) }
                savedSysMuted = false
            }
        }
    }

    private fun destroyInternal() {
        runCatching { recognizer?.cancel() }
        runCatching { recognizer?.destroy() }
        recognizer = null
        restoreSystemBeeps()
    }

    fun release() {
        mainHandler.post {
            destroyInternal()
        }
    }

    companion object {
        fun isSilentTimeoutOrNoMatch(errorCode: Int): Boolean =
            errorCode == SpeechRecognizer.ERROR_NO_MATCH ||
                errorCode == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
    }
}
