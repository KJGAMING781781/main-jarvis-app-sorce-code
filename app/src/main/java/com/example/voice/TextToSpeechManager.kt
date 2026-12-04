package com.example.voice

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.example.model.AssistantLanguage
import com.example.model.TtsVoiceInfo
import com.example.model.VoiceProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

/**
 * Natural-language bilingual (EN / HI) Text-to-Speech engine with smart neural voice selection
 * for Male Natural, Female Natural, Classic JARVIS, Futuristic AI, and Robotic AI profiles,
 * plus natural sentence chunking with micro-pauses for lifelike conversational delivery.
 */
class TextToSpeechManager(context: Context) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var isReady = false
    private var onSpeechCompleteCallback: (() -> Unit)? = null
    private var finalUtteranceId: String? = null
    private var lastSpokenText: String = ""

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _availableVoices = MutableStateFlow<List<TtsVoiceInfo>>(emptyList())
    val availableVoices: StateFlow<List<TtsVoiceInfo>> = _availableVoices.asStateFlow()

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            isReady = status == TextToSpeech.SUCCESS
            if (isReady) {
                refreshAvailableVoices()
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        _isSpeaking.value = true
                    }

                    override fun onDone(utteranceId: String?) {
                        if (utteranceId == null || utteranceId == finalUtteranceId) {
                            _isSpeaking.value = false
                            val cb = onSpeechCompleteCallback
                            onSpeechCompleteCallback = null
                            mainHandler.post { cb?.invoke() }
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        _isSpeaking.value = false
                        val cb = onSpeechCompleteCallback
                        onSpeechCompleteCallback = null
                        mainHandler.post { cb?.invoke() }
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        _isSpeaking.value = false
                        val cb = onSpeechCompleteCallback
                        onSpeechCompleteCallback = null
                        mainHandler.post { cb?.invoke() }
                    }
                })
            }
        }
    }

    fun refreshAvailableVoices() {
        val voices = runCatching { tts?.voices?.toList().orEmpty() }.getOrDefault(emptyList())
        _availableVoices.value = voices
            .filter { it.locale.language == "en" || it.locale.language == "hi" }
            .sortedWith(compareByDescending<Voice> { it.quality }.thenBy { it.name })
            .map { v ->
                TtsVoiceInfo(
                    name = v.name,
                    locale = v.locale.toLanguageTag(),
                    isNetwork = v.isNetworkConnectionRequired
                )
            }
    }

    fun speak(
        text: String,
        language: AssistantLanguage,
        profile: VoiceProfile,
        customVoiceName: String?,
        pitch: Float,
        rate: Float,
        onComplete: (() -> Unit)? = null
    ) {
        if (!isReady || text.isBlank()) {
            onComplete?.invoke()
            return
        }
        lastSpokenText = text
        onSpeechCompleteCallback = onComplete

        val engine = tts ?: run {
            onComplete?.invoke()
            return
        }
        val autoHindi = language == AssistantLanguage.HINDI || containsDevanagari(text)
        val effectiveLanguage = if (autoHindi) AssistantLanguage.HINDI else language

        val targetLocale = when {
            effectiveLanguage == AssistantLanguage.HINDI -> Locale.forLanguageTag("hi-IN")
            profile.preferBritish -> Locale.UK
            else -> Locale.US
        }

        val langStatus = engine.setLanguage(targetLocale)
        if (langStatus == TextToSpeech.LANG_MISSING_DATA || langStatus == TextToSpeech.LANG_NOT_SUPPORTED) {
            engine.setLanguage(Locale.US)
        }

        val installedVoices = runCatching { engine.voices?.toList().orEmpty() }.getOrDefault(emptyList())
        val selectedVoice: Voice? = if (!customVoiceName.isNullOrBlank()) {
            installedVoices.firstOrNull { it.name == customVoiceName }
        } else {
            pickBestNaturalVoice(installedVoices, effectiveLanguage, profile)
        }
        if (selectedVoice != null) {
            engine.voice = selectedVoice
        }

        // If device doesn't expose distinct gender voice, subtly shape pitch so male/female stay clearly distinct
        val adjustedPitch = when {
            selectedVoice == null && !profile.preferMale -> maxOf(pitch, 1.12f)
            selectedVoice == null && profile.preferMale -> minOf(pitch, 0.92f)
            else -> pitch
        }
        engine.setPitch(adjustedPitch.coerceIn(0.55f, 1.6f))
        engine.setSpeechRate(rate.coerceIn(0.55f, 1.9f))

        val spokenText = prepareNaturalSpeech(text)
        val chunks = splitIntoNaturalSentences(spokenText)

        if (chunks.isEmpty()) {
            onComplete?.invoke()
            return
        }

        _isSpeaking.value = true
        finalUtteranceId = "jarvis_utt_${UUID.randomUUID()}"
        chunks.forEachIndexed { idx, chunk ->
            val queueMode = if (idx == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            val isLast = idx == chunks.lastIndex
            val uttId = if (isLast) finalUtteranceId else "jarvis_part_${idx}_${UUID.randomUUID()}"
            engine.speak(chunk, queueMode, null, uttId)
            if (!isLast) {
                engine.playSilentUtterance(110L, TextToSpeech.QUEUE_ADD, "jarvis_pause_$idx")
            }
        }
    }

    fun repeatLast(
        language: AssistantLanguage,
        profile: VoiceProfile,
        customVoiceName: String?,
        pitch: Float,
        rate: Float
    ): Boolean {
        if (lastSpokenText.isBlank()) return false
        speak(lastSpokenText, language, profile, customVoiceName, pitch, rate)
        return true
    }

    fun stop() {
        finalUtteranceId = null
        onSpeechCompleteCallback = null
        tts?.stop()
        _isSpeaking.value = false
    }

    fun release() {
        finalUtteranceId = null
        onSpeechCompleteCallback = null
        mainHandler.removeCallbacksAndMessages(null)
        tts?.stop()
        tts?.shutdown()
        tts = null
        _isSpeaking.value = false
    }

    private fun prepareNaturalSpeech(raw: String): String {
        return raw
            .replace(Regex("```[\\s\\S]*?```"), "Code snippet provided on your screen.")
            .replace(Regex("https?://\\S+"), "link on screen")
            .replace(Regex("\\[([^\\]]+)]\\([^)]+\\)"), "$1")
            .replace("*", "")
            .replace("`", "")
            .replace("#", "")
            .replace("•", ", ")
            .replace("—", ", ")
            .replace("&", " and ")
            .replace("%", " percent")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun splitIntoNaturalSentences(text: String): List<String> {
        if (text.length <= 140) return listOf(text)
        val rawParts = text.split(Regex("(?<=[.!?।])\\s+"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (rawParts.isEmpty()) return listOf(text)

        val merged = mutableListOf<String>()
        val buf = StringBuilder()
        for (part in rawParts) {
            if (buf.length + part.length > 220 && buf.isNotEmpty()) {
                merged.add(buf.toString().trim())
                buf.clear()
            }
            if (buf.isNotEmpty()) buf.append(' ')
            buf.append(part)
        }
        if (buf.isNotEmpty()) merged.add(buf.toString().trim())
        return merged
    }

    private fun containsDevanagari(text: String): Boolean = text.any { it in '\u0900'..'\u097F' }

    private fun pickBestNaturalVoice(
        voices: List<Voice>,
        language: AssistantLanguage,
        profile: VoiceProfile
    ): Voice? {
        val langPrefix = if (language == AssistantLanguage.HINDI) "hi" else "en"
        val candidates = voices.filter { it.locale.language.equals(langPrefix, ignoreCase = true) }
        if (candidates.isEmpty()) return null

        return candidates.maxByOrNull { voice ->
            var score = 0
            val name = voice.name.lowercase(Locale.ROOT)
            val country = voice.locale.country.uppercase(Locale.ROOT)

            // Neural / high quality voices strongly preferred for natural assistant speech
            score += when {
                voice.quality >= Voice.QUALITY_VERY_HIGH -> 60
                voice.quality >= Voice.QUALITY_HIGH -> 42
                voice.quality >= Voice.QUALITY_NORMAL -> 20
                else -> 5
            }

            // Local voices have lower latency, unless network voice is much higher quality
            if (!voice.isNetworkConnectionRequired) score += 12

            // Locale preference
            if (language == AssistantLanguage.ENGLISH) {
                if (profile.preferBritish && country == "GB") score += 28
                if (!profile.preferBritish && (country == "US" || country == "IN")) score += 18
            }

            // Gender matching across Google TTS + Samsung/Xiaomi OEM voice identifiers
            val looksMale = isLikelyMaleVoice(name)
            val looksFemale = isLikelyFemaleVoice(name)
            if (profile.preferMale) {
                if (looksMale) score += 55
                if (looksFemale) score -= 50
            } else {
                if (looksFemale) score += 55
                if (looksMale) score -= 50
            }

            // Extra preference for expressive Google/Neural Studio voices
            if (name.contains("-x-") || name.contains("neural") || name.contains("natural") || name.contains("wavenet")) {
                score += 16
            }
            score
        }
    }

    private fun isLikelyMaleVoice(name: String): Boolean {
        return name.contains("male") && !name.contains("female") ||
            name.contains("_man") ||
            name.contains("-iom") ||
            name.contains("-iob") ||
            name.contains("-iol") ||
            name.contains("-tpd") ||
            name.contains("-tpf") ||
            name.contains("-gbd") ||
            name.contains("-rjs") ||
            name.contains("-hid") ||
            name.contains("-hif") ||
            name.contains("m00") ||
            name.contains("m01")
    }

    private fun isLikelyFemaleVoice(name: String): Boolean {
        return name.contains("female") ||
            name.contains("woman") ||
            name.contains("-iog") ||
            name.contains("-sfg") ||
            name.contains("-tpc") ||
            name.contains("-gba") ||
            name.contains("-fis") ||
            name.contains("-ena") ||
            name.contains("-enb") ||
            name.contains("-enc") ||
            name.contains("-enh") ||
            name.contains("-eni") ||
            name.contains("-hia") ||
            name.contains("-hie") ||
            name.contains("f00") ||
            name.contains("f01")
    }
}
