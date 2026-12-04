package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AiProvider
import com.example.model.AssistantLanguage
import com.example.model.GeminiModelOption
import com.example.model.GroqModelOption
import com.example.model.HudThemeColor
import com.example.model.JarvisSettings
import com.example.model.PersonalityMode
import com.example.model.VoiceProfile
import com.example.model.WakeWordSensitivity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "jarvis_settings_v2")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val LANGUAGE = stringPreferencesKey("language")
        val PERSONALITY = stringPreferencesKey("personality_mode")
        val VOICE_PROFILE = stringPreferencesKey("voice_profile")
        val SELECTED_VOICE_NAME = stringPreferencesKey("selected_voice_name")
        val VOICE_RESPONSE_ENABLED = booleanPreferencesKey("voice_response_enabled")
        val PAIR_VOICE_MODE = booleanPreferencesKey("pair_voice_mode")
        val SPEECH_PITCH = floatPreferencesKey("speech_pitch")
        val SPEECH_RATE = floatPreferencesKey("speech_rate")
        val WAKE_WORD_ENABLED = booleanPreferencesKey("wake_word_enabled")
        val SILENT_WAKE_WORD = booleanPreferencesKey("silent_wake_word")
        val ACCEPT_GEMINI_ALIAS_WAKE = booleanPreferencesKey("accept_gemini_alias_wake")
        val HOME_SCREEN_OVERLAY = booleanPreferencesKey("home_screen_overlay")
        val HOME_SCREEN_BOTTOM_BAR_PINNED = booleanPreferencesKey("home_screen_bottom_bar_pinned")
        val WAKE_WORD_PHRASE = stringPreferencesKey("wake_word_phrase")
        val WAKE_WORD_SENSITIVITY = stringPreferencesKey("wake_word_sensitivity")
        val AUTO_RETURN_LISTENING = booleanPreferencesKey("auto_return_listening")
        val CONTINUOUS_CONVERSATION = booleanPreferencesKey("continuous_conversation")
        val START_ON_BOOT = booleanPreferencesKey("start_on_boot")
        val CALLER_ANNOUNCEMENT_ENABLED = booleanPreferencesKey("caller_announcement_enabled")
        val AUTO_ANSWER_CALLS_ENABLED = booleanPreferencesKey("auto_answer_calls_enabled")
        val AUTOMATION_ENABLED = booleanPreferencesKey("automation_enabled")
        val CONFIRM_SENSITIVE = booleanPreferencesKey("confirm_sensitive")
        val AI_PROVIDER = stringPreferencesKey("ai_provider")
        val GEMINI_MODEL = stringPreferencesKey("gemini_model")
        val RESOLVED_GEMINI_MODEL_ID = stringPreferencesKey("resolved_gemini_model_id")
        val GROQ_MODEL = stringPreferencesKey("groq_model")
        val RESOLVED_GROQ_MODEL_ID = stringPreferencesKey("resolved_groq_model_id")
        val AUTO_FIX_AI_ERRORS = booleanPreferencesKey("auto_fix_ai_errors")
        val STREAMING_ENABLED = booleanPreferencesKey("streaming_enabled")
        val MEMORY_ENABLED = booleanPreferencesKey("memory_enabled")
        val HOLOGRAM_ENABLED = booleanPreferencesKey("hologram_enabled")
        val THEME_COLOR = stringPreferencesKey("theme_color")
        val DYNAMIC_WAVEFORMS = booleanPreferencesKey("dynamic_waveforms")
    }

    val settingsFlow: Flow<JarvisSettings> = context.settingsDataStore.data.map { mapPrefs(it) }

    suspend fun getCurrentSettings(): JarvisSettings = settingsFlow.first()

    suspend fun updateSettings(transform: (JarvisSettings) -> JarvisSettings) {
        context.settingsDataStore.edit { prefs ->
            val updated = transform(mapPrefs(prefs))
            prefs[Keys.LANGUAGE] = updated.language.name
            prefs[Keys.PERSONALITY] = updated.personalityMode.name
            prefs[Keys.VOICE_PROFILE] = updated.voiceProfile.name
            if (updated.selectedVoiceName.isNullOrBlank()) {
                prefs.remove(Keys.SELECTED_VOICE_NAME)
            } else {
                prefs[Keys.SELECTED_VOICE_NAME] = updated.selectedVoiceName
            }
            prefs[Keys.VOICE_RESPONSE_ENABLED] = updated.voiceResponseEnabled
            prefs[Keys.PAIR_VOICE_MODE] = updated.pairVoiceWithMode
            prefs[Keys.SPEECH_PITCH] = updated.speechPitch
            prefs[Keys.SPEECH_RATE] = updated.speechRate
            prefs[Keys.WAKE_WORD_ENABLED] = updated.wakeWordEnabled
            prefs[Keys.SILENT_WAKE_WORD] = updated.silentWakeWord
            prefs[Keys.ACCEPT_GEMINI_ALIAS_WAKE] = updated.acceptGeminiAliasWake
            prefs[Keys.HOME_SCREEN_OVERLAY] = updated.homeScreenOverlayEnabled
            prefs[Keys.HOME_SCREEN_BOTTOM_BAR_PINNED] = updated.homeScreenBottomBarPinned
            prefs[Keys.WAKE_WORD_PHRASE] = updated.wakeWordPhrase
            prefs[Keys.WAKE_WORD_SENSITIVITY] = updated.wakeWordSensitivity.name
            prefs[Keys.AUTO_RETURN_LISTENING] = updated.autoReturnToListening
            prefs[Keys.CONTINUOUS_CONVERSATION] = updated.continuousConversation
            prefs[Keys.START_ON_BOOT] = updated.startOnBoot
            prefs[Keys.CALLER_ANNOUNCEMENT_ENABLED] = updated.callerAnnouncementEnabled
            prefs[Keys.AUTO_ANSWER_CALLS_ENABLED] = updated.autoAnswerCallsEnabled
            prefs[Keys.AUTOMATION_ENABLED] = updated.automationEnabled
            prefs[Keys.CONFIRM_SENSITIVE] = updated.confirmSensitiveActions
            prefs[Keys.AI_PROVIDER] = updated.aiProvider.name
            prefs[Keys.GEMINI_MODEL] = updated.geminiModel.name
            if (updated.resolvedGeminiModelId.isNullOrBlank()) {
                prefs.remove(Keys.RESOLVED_GEMINI_MODEL_ID)
            } else {
                prefs[Keys.RESOLVED_GEMINI_MODEL_ID] = updated.resolvedGeminiModelId
            }
            prefs[Keys.GROQ_MODEL] = updated.groqModel.name
            if (updated.resolvedGroqModelId.isNullOrBlank()) {
                prefs.remove(Keys.RESOLVED_GROQ_MODEL_ID)
            } else {
                prefs[Keys.RESOLVED_GROQ_MODEL_ID] = updated.resolvedGroqModelId
            }
            prefs[Keys.AUTO_FIX_AI_ERRORS] = updated.autoFixAiErrors
            prefs[Keys.STREAMING_ENABLED] = updated.streamingEnabled
            prefs[Keys.MEMORY_ENABLED] = updated.conversationMemoryEnabled
            prefs[Keys.HOLOGRAM_ENABLED] = updated.hologramEnabled
            prefs[Keys.THEME_COLOR] = updated.themeColor.name
            prefs[Keys.DYNAMIC_WAVEFORMS] = updated.dynamicWaveformsEnabled
        }
    }

    suspend fun resetToDefaults() {
        context.settingsDataStore.edit { it.clear() }
    }

    private fun mapPrefs(prefs: Preferences): JarvisSettings {
        return JarvisSettings(
            language = prefs[Keys.LANGUAGE]?.let { enumOrNull<AssistantLanguage>(it) } ?: AssistantLanguage.ENGLISH,
            personalityMode = prefs[Keys.PERSONALITY]?.let { enumOrNull<PersonalityMode>(it) } ?: PersonalityMode.NORMAL,
            voiceProfile = prefs[Keys.VOICE_PROFILE]?.let { enumOrNull<VoiceProfile>(it) } ?: VoiceProfile.CLASSIC_JARVIS,
            selectedVoiceName = prefs[Keys.SELECTED_VOICE_NAME],
            voiceResponseEnabled = prefs[Keys.VOICE_RESPONSE_ENABLED] ?: true,
            pairVoiceWithMode = prefs[Keys.PAIR_VOICE_MODE] ?: false,
            speechPitch = prefs[Keys.SPEECH_PITCH] ?: 0.80f,
            speechRate = prefs[Keys.SPEECH_RATE] ?: 0.98f,
            wakeWordEnabled = prefs[Keys.WAKE_WORD_ENABLED] ?: false,
            silentWakeWord = prefs[Keys.SILENT_WAKE_WORD] ?: true,
            acceptGeminiAliasWake = prefs[Keys.ACCEPT_GEMINI_ALIAS_WAKE] ?: true,
            homeScreenOverlayEnabled = prefs[Keys.HOME_SCREEN_OVERLAY] ?: true,
            homeScreenBottomBarPinned = prefs[Keys.HOME_SCREEN_BOTTOM_BAR_PINNED] ?: false,
            wakeWordPhrase = prefs[Keys.WAKE_WORD_PHRASE] ?: "Hey JARVIS",
            wakeWordSensitivity = prefs[Keys.WAKE_WORD_SENSITIVITY]?.let { enumOrNull<WakeWordSensitivity>(it) }
                ?: WakeWordSensitivity.MEDIUM,
            autoReturnToListening = prefs[Keys.AUTO_RETURN_LISTENING] ?: true,
            continuousConversation = prefs[Keys.CONTINUOUS_CONVERSATION] ?: false,
            startOnBoot = prefs[Keys.START_ON_BOOT] ?: false,
            callerAnnouncementEnabled = prefs[Keys.CALLER_ANNOUNCEMENT_ENABLED] ?: true,
            autoAnswerCallsEnabled = prefs[Keys.AUTO_ANSWER_CALLS_ENABLED] ?: false,
            automationEnabled = prefs[Keys.AUTOMATION_ENABLED] ?: true,
            confirmSensitiveActions = prefs[Keys.CONFIRM_SENSITIVE] ?: true,
            aiProvider = prefs[Keys.AI_PROVIDER]?.let { enumOrNull<AiProvider>(it) } ?: AiProvider.AUTO,
            geminiModel = prefs[Keys.GEMINI_MODEL]?.let { enumOrNull<GeminiModelOption>(it) }
                ?: GeminiModelOption.GEMINI_2_5_FLASH,
            resolvedGeminiModelId = prefs[Keys.RESOLVED_GEMINI_MODEL_ID],
            groqModel = prefs[Keys.GROQ_MODEL]?.let { enumOrNull<GroqModelOption>(it) }
                ?: GroqModelOption.LLAMA_3_3_70B,
            resolvedGroqModelId = prefs[Keys.RESOLVED_GROQ_MODEL_ID],
            autoFixAiErrors = prefs[Keys.AUTO_FIX_AI_ERRORS] ?: true,
            streamingEnabled = prefs[Keys.STREAMING_ENABLED] ?: true,
            conversationMemoryEnabled = prefs[Keys.MEMORY_ENABLED] ?: true,
            hologramEnabled = prefs[Keys.HOLOGRAM_ENABLED] ?: true,
            themeColor = prefs[Keys.THEME_COLOR]?.let { enumOrNull<HudThemeColor>(it) } ?: HudThemeColor.CYAN,
            dynamicWaveformsEnabled = prefs[Keys.DYNAMIC_WAVEFORMS] ?: true
        )
    }

    private inline fun <reified T : Enum<T>> enumOrNull(name: String): T? =
        runCatching { enumValueOf<T>(name) }.getOrNull()
}
