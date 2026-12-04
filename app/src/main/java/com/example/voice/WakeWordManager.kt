package com.example.voice

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.example.model.WakeWordSensitivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.sqrt

/**
 * Pure-Kotlin wake-word phrase matcher and trailing-command extractor.
 * Handles both full ("Hey JARVIS open YouTube") and split ("Hey JARVIS" -> "open YouTube") speech,
 * plus common ASR phonetic variants when the first syllable overlapped VAD onset.
 */
object WakeWordMatcher {

    private val jarvisVariants = listOf(
        "hey jarvis",
        "hi jarvis",
        "ok jarvis",
        "okay jarvis",
        "hello jarvis",
        "a jarvis",
        "hey jarvish",
        "hey service",
        "jarvis",
        "jarvish"
    )

    private val geminiAliasVariants = listOf(
        "hey gemini",
        "ok gemini",
        "okay gemini",
        "hi gemini",
        "smart jarvis",
        "hey smart jarvis",
        "gemini"
    )

    fun matches(
        rawCandidate: String,
        configuredPhrase: String,
        acceptGeminiAlias: Boolean = true
    ): Boolean {
        val norm = normalize(rawCandidate)
        val target = normalize(configuredPhrase).ifBlank { "hey jarvis" }
        if (norm.isEmpty()) return false
        if (norm.contains(target)) return true

        // When default/Jarvis wake word is used, catch phonetic variants & VAD-clipped "jarvis"
        if (target.contains("jarvis") && jarvisVariants.any { variant -> containsWholeWordOrPhrase(norm, variant) }) {
            return true
        }
        if (acceptGeminiAlias && geminiAliasVariants.any { variant -> containsWholeWordOrPhrase(norm, variant) }) {
            return true
        }
        return false
    }

    fun extractTrailingCommand(
        rawCandidate: String,
        configuredPhrase: String,
        acceptGeminiAlias: Boolean = true
    ): String? {
        val cleanedOriginal = rawCandidate.trim()
        val norm = cleanedOriginal.lowercase(Locale.ROOT)
        val target = configuredPhrase.trim().lowercase(Locale.ROOT).ifBlank { "hey jarvis" }

        val matchCandidates = buildList {
            add(target)
            if (target.contains("jarvis")) {
                addAll(jarvisVariants)
            }
            if (acceptGeminiAlias) {
                addAll(geminiAliasVariants)
            }
        }

        for (phrase in matchCandidates) {
            val idx = norm.indexOf(phrase)
            if (idx >= 0) {
                val endIdx = (idx + phrase.length).coerceAtMost(cleanedOriginal.length)
                val after = cleanedOriginal.substring(endIdx).trim(',', '.', '!', '?', ' ')
                return after.takeIf { it.length >= 3 }
            }
        }
        return null
    }

    private fun normalize(text: String): String =
        text.lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    private fun containsWholeWordOrPhrase(haystack: String, needle: String): Boolean {
        if (haystack == needle) return true
        return haystack.startsWith("$needle ") ||
            haystack.endsWith(" $needle") ||
            haystack.contains(" $needle ")
    }
}

/**
 * Gemini-inspired Two-Stage Silent Background Wake-Word Engine:
 *
 * 1. **Stage 1 — Silent Acoustic VAD (AudioRecord)**:
 *    Continuously monitors microphone energy silently in memory with an adaptive ambient noise
 *    floor. During silence or background hum, Android SpeechRecognizer is NOT running—eliminating
 *    constant start/stop recognition beeps and minimizing battery drain.
 *
 * 2. **Stage 2 — Silent Targeted Verification (SpeechRecognizer)**:
 *    When speech energy crosses the VAD threshold, AudioRecord releases the microphone and
 *    SpeechRecognizer verifies the wake word silently (with beep-suppression guard & offline
 *    recognition preference). Partial results catch "Hey JARVIS" immediately while still
 *    capturing inline trailing commands ("Hey JARVIS open YouTube").
 */
class WakeWordManager(
    private val context: Context,
    private val onWakeWordDetected: (remainingCommand: String?) -> Unit,
    private val onStatusChanged: (String) -> Unit,
    private val onRmsUpdate: (Float) -> Unit = {}
) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val workerScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private var vadJob: Job? = null
    private var partialGraceJob: Job? = null
    private var recognizer: SpeechRecognizer? = null

    @Volatile
    private var isRunning = false

    @Volatile
    private var isPausedForCommand = false

    @Volatile
    private var isVerifyingSpeech = false

    @Volatile
    private var wakePhrase = "hey jarvis"

    @Volatile
    private var sensitivity = WakeWordSensitivity.MEDIUM

    @Volatile
    private var silentMode = true

    @Volatile
    private var acceptGeminiAlias = true

    private var savedNotifMuted = false
    private var savedSysMuted = false
    private var audioRecordFailCount = 0

    private val _isMonitoring = MutableStateFlow(false)
    val isMonitoring: StateFlow<Boolean> = _isMonitoring.asStateFlow()

    fun start(
        phrase: String,
        sensitivityLevel: WakeWordSensitivity,
        silent: Boolean = true,
        geminiAlias: Boolean = true
    ) {
        wakePhrase = phrase.trim().lowercase(Locale.ROOT).ifBlank { "hey jarvis" }
        sensitivity = sensitivityLevel
        silentMode = silent
        acceptGeminiAlias = geminiAlias
        if (isRunning) return

        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            onStatusChanged("Speech engine unavailable for wake-word")
            return
        }

        isRunning = true
        isPausedForCommand = false
        isVerifyingSpeech = false
        audioRecordFailCount = 0
        _isMonitoring.value = true
        onStatusChanged(buildListeningLabel())
        startSilentVadLoop()
    }

    fun updateConfig(
        phrase: String,
        sensitivityLevel: WakeWordSensitivity,
        silent: Boolean = true,
        geminiAlias: Boolean = true
    ) {
        val newPhrase = phrase.trim().lowercase(Locale.ROOT).ifBlank { "hey jarvis" }
        val changed = newPhrase != wakePhrase || silent != silentMode || geminiAlias != acceptGeminiAlias
        wakePhrase = newPhrase
        sensitivity = sensitivityLevel
        silentMode = silent
        acceptGeminiAlias = geminiAlias
        if (isRunning && changed && !isPausedForCommand) {
            onStatusChanged(buildListeningLabel())
        }
    }

    fun pauseForActiveCommand() {
        isPausedForCommand = true
        isVerifyingSpeech = false
        partialGraceJob?.cancel()
        vadJob?.cancel()
        vadJob = null
        mainHandler.post {
            restoreRecognitionBeeps()
            destroyRecognizerInternal()
        }
    }

    fun resumeAfterCommand() {
        if (!isRunning) return
        isPausedForCommand = false
        isVerifyingSpeech = false
        onStatusChanged(buildListeningLabel())
        startSilentVadLoop()
    }

    fun stop() {
        isRunning = false
        isPausedForCommand = false
        isVerifyingSpeech = false
        _isMonitoring.value = false
        partialGraceJob?.cancel()
        vadJob?.cancel()
        vadJob = null
        mainHandler.removeCallbacksAndMessages(null)
        mainHandler.post {
            restoreRecognitionBeeps()
            destroyRecognizerInternal()
        }
        onRmsUpdate(0f)
        onStatusChanged("Wake-word inactive")
    }

    fun release() {
        stop()
        workerScope.cancel()
    }

    private fun buildListeningLabel(): String {
        val modeLabel = if (silentMode) "Silent" else "Standard"
        return "$modeLabel listening for \"$wakePhrase\""
    }

    @SuppressLint("MissingPermission")
    private fun startSilentVadLoop() {
        if (!isRunning || isPausedForCommand || isVerifyingSpeech) return
        vadJob?.cancel()
        vadJob = workerScope.launch {
            val sampleRate = 16_000
            val frameSamples = 640 // 40ms frame
            val minBuf = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBuf <= 0) {
                fallbackToQuietRecognition(400L)
                return@launch
            }

            val bufferBytes = maxOf(minBuf, frameSamples * 4)
            var record = runCatching {
                AudioRecord(
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferBytes
                )
            }.getOrNull()

            if (record == null || record.state != AudioRecord.STATE_INITIALIZED) {
                runCatching { record?.release() }
                record = runCatching {
                    AudioRecord(
                        MediaRecorder.AudioSource.MIC,
                        sampleRate,
                        AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_16BIT,
                        bufferBytes
                    )
                }.getOrNull()
            }

            if (record == null || record.state != AudioRecord.STATE_INITIALIZED) {
                runCatching { record?.release() }
                audioRecordFailCount++
                fallbackToQuietRecognition(if (audioRecordFailCount > 2) 1500L else 500L)
                return@launch
            }

            val buffer = ShortArray(frameSamples)
            var noiseFloor = 0.015f
            var consecutiveSpeechFrames = 0
            val requiredFrames = when (sensitivity) {
                WakeWordSensitivity.HIGH -> 2
                WakeWordSensitivity.MEDIUM -> 3
                WakeWordSensitivity.LOW -> 4
            }

            try {
                record.startRecording()
                if (record.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                    fallbackToQuietRecognition(800L)
                    return@launch
                }
                audioRecordFailCount = 0

                // Brief 200ms warmup so mic bias settles without false triggers
                var warmupFrames = 5

                while (isActive && isRunning && !isPausedForCommand && !isVerifyingSpeech) {
                    val read = record.read(buffer, 0, buffer.size)
                    if (read <= 0) {
                        delay(40L)
                        continue
                    }

                    val rms = computeNormalizedRms(buffer, read)
                    // Keep idle monitoring hidden and silent without driving UI waveforms

                    if (warmupFrames > 0) {
                        noiseFloor = noiseFloor * 0.6f + rms * 0.4f
                        warmupFrames--
                        continue
                    }

                    val floorMultiplier = when (sensitivity) {
                        WakeWordSensitivity.HIGH -> 1.85f
                        WakeWordSensitivity.MEDIUM -> 2.25f
                        WakeWordSensitivity.LOW -> 2.85f
                    }
                    val absoluteMin = when (sensitivity) {
                        WakeWordSensitivity.HIGH -> 0.025f
                        WakeWordSensitivity.MEDIUM -> 0.042f
                        WakeWordSensitivity.LOW -> 0.075f
                    }
                    val triggerThreshold = maxOf(absoluteMin, noiseFloor * floorMultiplier)

                    if (rms >= triggerThreshold) {
                        consecutiveSpeechFrames++
                        if (consecutiveSpeechFrames >= requiredFrames) {
                            break
                        }
                    } else {
                        consecutiveSpeechFrames = 0
                        // Slowly adapt ambient noise floor during quiet periods
                        noiseFloor = (noiseFloor * 0.96f + rms * 0.04f).coerceIn(0.005f, 0.14f)
                    }
                }
            } catch (_: Throwable) {
                // Handled by cleanup & restart
            } finally {
                runCatching {
                    if (record.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                        record.stop()
                    }
                }
                runCatching { record.release() }
                onRmsUpdate(0f)
            }

            if (isActive && isRunning && !isPausedForCommand && consecutiveSpeechFrames >= requiredFrames) {
                isVerifyingSpeech = true
                mainHandler.post { startSilentWakeVerification() }
            }
        }
    }

    private fun computeNormalizedRms(samples: ShortArray, count: Int): Float {
        var sumSq = 0.0
        for (i in 0 until count) {
            val v = samples[i].toDouble() / 32768.0
            sumSq += v * v
        }
        val rms = sqrt(sumSq / count.coerceAtLeast(1)).toFloat()
        return (rms * 4.5f).coerceIn(0f, 1f)
    }

    private fun fallbackToQuietRecognition(delayMs: Long) {
        if (!isRunning || isPausedForCommand) return
        mainHandler.postDelayed({
            if (isRunning && !isPausedForCommand && !isVerifyingSpeech) {
                isVerifyingSpeech = true
                startSilentWakeVerification()
            }
        }, delayMs)
    }

    private fun startSilentWakeVerification() {
        if (!isRunning || isPausedForCommand) {
            isVerifyingSpeech = false
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            stop()
            return
        }

        partialGraceJob?.cancel()
        destroyRecognizerInternal()

        if (silentMode) {
            suppressRecognitionBeepsTemporarily()
        }

        val sr = runCatching {
            SpeechRecognizer.createSpeechRecognizer(context.applicationContext)
        }.getOrNull()

        if (sr == null) {
            restoreRecognitionBeeps()
            isVerifyingSpeech = false
            startSilentVadLoop()
            return
        }

        recognizer = sr
        var wakeTriggered = false

        sr.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                // Keep system/notification beep streams muted through verification completion so
                // SpeechRecognizer end-of-speech / no-match tones do not beep during silent background checks.
            }

            override fun onBeginningOfSpeech() {}

            override fun onRmsChanged(rmsdB: Float) {
                // Keep background wake verification silent without driving idle UI waves
            }

            override fun onBufferReceived(buffer: ByteArray?) {}

            override fun onEndOfSpeech() {
                onRmsUpdate(0f)
            }

            override fun onError(error: Int) {
                onRmsUpdate(0f)
                if (wakeTriggered) {
                    mainHandler.postDelayed({ restoreRecognitionBeeps() }, 120L)
                    return
                }

                partialGraceJob?.cancel()
                destroyRecognizerInternal()
                isVerifyingSpeech = false
                mainHandler.postDelayed({ restoreRecognitionBeeps() }, 120L)

                if (isRunning && !isPausedForCommand) {
                    val cooldown = if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) 900L else 250L
                    mainHandler.postDelayed({ startSilentVadLoop() }, cooldown)
                }
            }

            override fun onResults(results: Bundle?) {
                restoreRecognitionBeeps()
                onRmsUpdate(0f)
                partialGraceJob?.cancel()

                if (wakeTriggered) return

                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                val matched = matches.firstOrNull { WakeWordMatcher.matches(it, wakePhrase, acceptGeminiAlias) }

                destroyRecognizerInternal()
                isVerifyingSpeech = false

                if (matched != null) {
                    wakeTriggered = true
                    val trailing = WakeWordMatcher.extractTrailingCommand(matched, wakePhrase, acceptGeminiAlias)
                    pauseForActiveCommand()
                    onWakeWordDetected(trailing)
                } else if (isRunning && !isPausedForCommand) {
                    // Speech wasn't the wake word — return silently to Acoustic VAD
                    mainHandler.postDelayed({ startSilentVadLoop() }, 140L)
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                if (wakeTriggered) return
                val partial = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                    .orEmpty()

                if (WakeWordMatcher.matches(partial, wakePhrase, acceptGeminiAlias)) {
                    val trailing = WakeWordMatcher.extractTrailingCommand(partial, wakePhrase, acceptGeminiAlias)
                    if (!trailing.isNullOrBlank()) {
                        // User already spoke extra words after wake word; wait briefly for final results
                        partialGraceJob?.cancel()
                        partialGraceJob = workerScope.launch {
                            delay(1050L)
                            if (!wakeTriggered && isRunning && !isPausedForCommand) {
                                wakeTriggered = true
                                mainHandler.post {
                                    restoreRecognitionBeeps()
                                    destroyRecognizerInternal()
                                    isVerifyingSpeech = false
                                    pauseForActiveCommand()
                                    onWakeWordDetected(trailing)
                                }
                            }
                        }
                    } else if (partialGraceJob?.isActive != true) {
                        // User said "Hey JARVIS" — short 420ms grace check for trailing words, else catch immediately!
                        partialGraceJob = workerScope.launch {
                            delay(420L)
                            if (!wakeTriggered && isRunning && !isPausedForCommand) {
                                wakeTriggered = true
                                mainHandler.post {
                                    restoreRecognitionBeeps()
                                    destroyRecognizerInternal()
                                    isVerifyingSpeech = false
                                    pauseForActiveCommand()
                                    onWakeWordDetected(null)
                                }
                            }
                        }
                    }
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 950L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 750L)
        }

        runCatching { sr.startListening(intent) }.onFailure {
            restoreRecognitionBeeps()
            destroyRecognizerInternal()
            isVerifyingSpeech = false
            mainHandler.postDelayed({ startSilentVadLoop() }, 900L)
        }
    }

    private fun suppressRecognitionBeepsTemporarily() {
        val am = audioManager ?: return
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
        // Failsafe restore in case recognizer stalls or callback does not fire
        mainHandler.postDelayed({ restoreRecognitionBeeps() }, 4500L)
    }

    private fun restoreRecognitionBeeps() {
        val am = audioManager ?: return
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

    private fun destroyRecognizerInternal() {
        runCatching { recognizer?.cancel() }
        runCatching { recognizer?.destroy() }
        recognizer = null
    }
}
