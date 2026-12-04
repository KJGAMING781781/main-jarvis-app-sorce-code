package com.example.model

import java.util.UUID

enum class AssistantState {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING,
    ERROR
}

enum class AssistantLanguage(
    val code: String,
    val localeTag: String,
    val displayName: String
) {
    ENGLISH(code = "EN", localeTag = "en-US", displayName = "English"),
    HINDI(code = "HI", localeTag = "hi-IN", displayName = "हिन्दी")
}

enum class PersonalityMode(
    val title: String,
    val badge: String,
    val description: String,
    val greetingExample: String
) {
    CRAZY(
        title = "Crazy Mode",
        badge = "CRAZY",
        description = "Extremely energetic, playful, dramatic sci-fi flair & clever humor.",
        greetingExample = "Sir! JARVIS systems are online. Your command has my complete attention!"
    ),
    NORMAL(
        title = "Normal Mode",
        badge = "NORMAL",
        description = "Professional, calm, intelligent, concise, and respectful.",
        greetingExample = "Certainly, Sir. All systems are operational. How may I assist you?"
    ),
    INTERESTING(
        title = "Interesting Mode",
        badge = "CURIOUS",
        description = "Friendly, curious, creative, and rich with fascinating insights.",
        greetingExample = "Interesting, Sir! There is something fascinating about that. Allow me to explain."
    )
}

enum class VoiceProfile(
    val label: String,
    val description: String,
    val defaultPitch: Float,
    val defaultRate: Float,
    val preferMale: Boolean,
    val preferBritish: Boolean
) {
    CLASSIC_JARVIS(
        label = "Classic Jarvis",
        description = "Deep, sophisticated British-inspired male assistant voice",
        defaultPitch = 0.80f,
        defaultRate = 0.98f,
        preferMale = true,
        preferBritish = true
    ),
    FUTURISTIC_AI(
        label = "Futuristic AI",
        description = "Crisp, cinematic holographic telemetry cadence",
        defaultPitch = 0.90f,
        defaultRate = 1.06f,
        preferMale = true,
        preferBritish = false
    ),
    MALE_NATURAL(
        label = "Male Natural",
        description = "Natural conversational male tone",
        defaultPitch = 0.96f,
        defaultRate = 1.00f,
        preferMale = true,
        preferBritish = false
    ),
    FEMALE_NATURAL(
        label = "Female Natural",
        description = "Clear, natural conversational female voice",
        defaultPitch = 1.12f,
        defaultRate = 1.00f,
        preferMale = false,
        preferBritish = false
    ),
    ROBOTIC_AI(
        label = "Robotic AI",
        description = "Deep synthetic science-fiction android cadence",
        defaultPitch = 0.66f,
        defaultRate = 0.90f,
        preferMale = true,
        preferBritish = false
    )
}

enum class AiProvider(val label: String, val summary: String) {
    AUTO("Auto (Smart Failover)", "Auto-detects keys & switches Gemini ↔ Groq on any error"),
    GEMINI("Google Gemini", "Gemini Flash / Pro & Multimodal Vision"),
    GROQ("Groq Cloud", "Ultra-fast Llama 3.3 / 3.1 / Llama 4 inference")
}

enum class GeminiModelOption(val modelId: String, val displayName: String, val summary: String) {
    GEMINI_2_5_FLASH("gemini-2.5-flash", "Gemini 2.5 Flash", "Fast, intelligent & multimodal"),
    GEMINI_2_5_FLASH_LITE("gemini-2.5-flash-lite", "Gemini 2.5 Flash-Lite", "Ultra-fast & high quota"),
    GEMINI_2_0_FLASH("gemini-2.0-flash", "Gemini 2.0 Flash", "Low-latency voice & chat"),
    GEMINI_2_5_PRO("gemini-2.5-pro", "Gemini 2.5 Pro", "Deep reasoning & coding")
}

enum class GroqModelOption(val modelId: String, val displayName: String, val summary: String) {
    LLAMA_3_3_70B("llama-3.3-70b-versatile", "Llama 3.3 70B", "Flagship reasoning & natural chat"),
    LLAMA_3_1_8B("llama-3.1-8b-instant", "Llama 3.1 8B Instant", "Sub-second voice latency"),
    LLAMA_4_SCOUT("meta-llama/llama-4-scout-17b-16e-instruct", "Llama 4 Scout 17B", "Fast next-gen multimodal")
}

enum class ApiConnectionStatus(val label: String) {
    UNCONFIGURED("API Key Not Set"),
    TESTING("Testing Connection…"),
    CONNECTED("Connected"),
    ERROR("Connection Error")
}

enum class WakeWordSensitivity(val label: String, val rmsThreshold: Float) {
    LOW("Low", 0.45f),
    MEDIUM("Medium", 0.25f),
    HIGH("High", 0.12f)
}

enum class HudThemeColor(val label: String) {
    CYAN("Cyan"),
    BLUE("Blue")
}

enum class NavTab(val route: String) {
    HOME("home"),
    AI_CHAT("chat"),
    AUTOMATION("automation"),
    HISTORY("history"),
    SETTINGS("settings")
}

enum class ActionStatus {
    PENDING,
    EXECUTED,
    CANCELLED
}

enum class CommandCategory {
    ALL,
    VOICE,
    AI_CHAT,
    AUTOMATION
}

sealed class JarvisAction(
    open val title: String,
    open val subtitle: String,
    open val requiresConfirmation: Boolean
) {
    data class OpenApp(
        val appName: String,
        val packageName: String? = null,
        override val title: String = "Open $appName",
        override val subtitle: String = "Launch installed application",
        override val requiresConfirmation: Boolean = false
    ) : JarvisAction(title, subtitle, requiresConfirmation)

    data class GoHome(
        override val title: String = "Return Home",
        override val subtitle: String = "Navigate to Android Home screen",
        override val requiresConfirmation: Boolean = false
    ) : JarvisAction(title, subtitle, requiresConfirmation)

    data class ToggleFlashlight(
        val enable: Boolean,
        override val title: String = if (enable) "Flashlight On" else "Flashlight Off",
        override val subtitle: String = "Hardware torch control",
        override val requiresConfirmation: Boolean = false
    ) : JarvisAction(title, subtitle, requiresConfirmation)

    data class MediaVolume(
        val direction: String, // "UP", "DOWN", "MUTE", "SET"
        val percent: Int? = null,
        override val title: String = "Media Volume",
        override val subtitle: String = direction,
        override val requiresConfirmation: Boolean = false
    ) : JarvisAction(title, subtitle, requiresConfirmation)

    data class MediaPlayback(
        val command: String, // "PLAY_PAUSE", "NEXT", "PREVIOUS"
        override val title: String = "Media Playback",
        override val subtitle: String = command.replace('_', ' '),
        override val requiresConfirmation: Boolean = false
    ) : JarvisAction(title, subtitle, requiresConfirmation)

    data class OpenSystemSetting(
        val settingType: String, // "WIFI", "BLUETOOTH", "LOCATION", "DISPLAY", "DND", "BATTERY", "SETTINGS"
        override val title: String,
        override val subtitle: String,
        override val requiresConfirmation: Boolean = false
    ) : JarvisAction(title, subtitle, requiresConfirmation)

    data class SetDoNotDisturb(
        val enable: Boolean,
        override val title: String = if (enable) "Enable Do Not Disturb" else "Disable Do Not Disturb",
        override val subtitle: String = "System interruption policy",
        override val requiresConfirmation: Boolean = true
    ) : JarvisAction(title, subtitle, requiresConfirmation)

    data class SetAlarm(
        val hour24: Int,
        val minute: Int,
        val label: String = "JARVIS Alarm",
        override val title: String = "Set Alarm",
        override val subtitle: String,
        override val requiresConfirmation: Boolean = false
    ) : JarvisAction(title, subtitle, requiresConfirmation)

    data class SetTimer(
        val seconds: Int,
        val label: String = "JARVIS Timer",
        override val title: String = "Start Timer",
        override val subtitle: String,
        override val requiresConfirmation: Boolean = false
    ) : JarvisAction(title, subtitle, requiresConfirmation)

    data class CreateCalendarEvent(
        val eventTitle: String,
        val description: String = "",
        override val title: String = "Create Calendar Event",
        override val subtitle: String = eventTitle,
        override val requiresConfirmation: Boolean = false
    ) : JarvisAction(title, subtitle, requiresConfirmation)

    data class SaveNote(
        val noteContent: String,
        override val title: String = "Save Note",
        override val subtitle: String = noteContent,
        override val requiresConfirmation: Boolean = false
    ) : JarvisAction(title, subtitle, requiresConfirmation)

    data class PrepareSms(
        val recipient: String,
        val body: String,
        override val title: String = "Prepare SMS",
        override val subtitle: String = if (recipient.isNotBlank()) "To $recipient: $body" else body,
        override val requiresConfirmation: Boolean = true
    ) : JarvisAction(title, subtitle, requiresConfirmation)

    data class PrepareWhatsApp(
        val message: String,
        override val title: String = "Prepare WhatsApp Message",
        override val subtitle: String = message,
        override val requiresConfirmation: Boolean = true
    ) : JarvisAction(title, subtitle, requiresConfirmation)

    data class InitiateCall(
        val phoneNumberOrQuery: String,
        override val title: String = "Initiate Call",
        override val subtitle: String = phoneNumberOrQuery,
        override val requiresConfirmation: Boolean = true
    ) : JarvisAction(title, subtitle, requiresConfirmation)

    data class WebSearch(
        val query: String,
        override val title: String = "Search Internet",
        override val subtitle: String = query,
        override val requiresConfirmation: Boolean = false
    ) : JarvisAction(title, subtitle, requiresConfirmation)

    data class ReadNotifications(
        override val title: String = "Read Notifications",
        override val subtitle: String = "Recent device alerts",
        override val requiresConfirmation: Boolean = false
    ) : JarvisAction(title, subtitle, requiresConfirmation)

    data class SwitchPersonality(
        val mode: PersonalityMode,
        override val title: String = "Switch to ${mode.title}",
        override val subtitle: String = mode.badge,
        override val requiresConfirmation: Boolean = false
    ) : JarvisAction(title, subtitle, requiresConfirmation)

    data class SwitchVoice(
        val profile: VoiceProfile,
        override val title: String = "Voice: ${profile.label}",
        override val subtitle: String = profile.description,
        override val requiresConfirmation: Boolean = false
    ) : JarvisAction(title, subtitle, requiresConfirmation)

    data class SwitchLanguage(
        val language: AssistantLanguage,
        override val title: String = "Language: ${language.displayName}",
        override val subtitle: String = language.localeTag,
        override val requiresConfirmation: Boolean = false
    ) : JarvisAction(title, subtitle, requiresConfirmation)

    data class DeviceDiagnostics(
        override val title: String = "Device Diagnostics",
        override val subtitle: String = "Hardware & telemetry report",
        override val requiresConfirmation: Boolean = false
    ) : JarvisAction(title, subtitle, requiresConfirmation)

    data class SetCallerAnnouncement(
        val enable: Boolean,
        override val title: String = if (enable) "Enable Caller Announcement" else "Disable Caller Announcement",
        override val subtitle: String = "Incoming call voice announcement",
        override val requiresConfirmation: Boolean = false
    ) : JarvisAction(title, subtitle, requiresConfirmation)

    data class SetAutoAnswerCalls(
        val enable: Boolean,
        override val title: String = if (enable) "Activate Auto-Answer Calls" else "Deactivate Auto-Answer Calls",
        override val subtitle: String = "Automatic incoming call answering",
        override val requiresConfirmation: Boolean = false
    ) : JarvisAction(title, subtitle, requiresConfirmation)
}

data class ConversationTurn(
    val id: String = UUID.randomUUID().toString(),
    val userText: String,
    val jarvisReply: String,
    val timestampMillis: Long = System.currentTimeMillis(),
    val language: AssistantLanguage = AssistantLanguage.ENGLISH,
    val personalityMode: PersonalityMode = PersonalityMode.NORMAL,
    val category: CommandCategory = CommandCategory.VOICE,
    val pendingAction: JarvisAction? = null,
    val actionStatus: ActionStatus = ActionStatus.PENDING,
    val isStreaming: Boolean = false,
    val hasAttachedImage: Boolean = false
)

data class NoteItem(
    val id: String = UUID.randomUUID().toString(),
    val content: String,
    val timestampMillis: Long = System.currentTimeMillis(),
    val isCompleted: Boolean = false
)

data class CustomVoiceCommand(
    val id: String = UUID.randomUUID().toString(),
    val triggerPhrase: String,
    val actionType: String, // "OPEN_APP", "FLASHLIGHT", "WIFI", "VOLUME_UP", "WEB_SEARCH"
    val actionPayload: String
)

data class DeviceTelemetry(
    val batteryPercent: Int = 100,
    val isCharging: Boolean = false,
    val isNetworkConnected: Boolean = true,
    val networkLabel: String = "Wi-Fi",
    val deviceModel: String = android.os.Build.MODEL ?: "Android",
    val androidVersion: String = android.os.Build.VERSION.RELEASE ?: "14",
    val availableStorageGb: String = "—",
    val lightLux: Float? = null,
    val hasFlashlight: Boolean = false,
    val isFlashlightOn: Boolean = false
)

data class PermissionStatusSnapshot(
    val microphoneGranted: Boolean = false,
    val notificationsGranted: Boolean = false,
    val cameraGranted: Boolean = false,
    val contactsGranted: Boolean = false,
    val callPhoneGranted: Boolean = false,
    val phoneStateGranted: Boolean = false,
    val callLogGranted: Boolean = false,
    val answerPhoneCallsGranted: Boolean = false,
    val callScreeningRoleHeld: Boolean = false,
    val notificationListenerEnabled: Boolean = false,
    val accessibilityEnabled: Boolean = false,
    val dndPolicyGranted: Boolean = false,
    val batteryOptimizationIgnored: Boolean = false,
    val overlayGranted: Boolean = false
)

data class JarvisSettings(
    val language: AssistantLanguage = AssistantLanguage.ENGLISH,
    val personalityMode: PersonalityMode = PersonalityMode.NORMAL,
    val voiceProfile: VoiceProfile = VoiceProfile.CLASSIC_JARVIS,
    val selectedVoiceName: String? = null,
    val voiceResponseEnabled: Boolean = true,
    val pairVoiceWithMode: Boolean = false,
    val speechPitch: Float = 0.80f,
    val speechRate: Float = 0.98f,
    val wakeWordEnabled: Boolean = false,
    val silentWakeWord: Boolean = true,
    val acceptGeminiAliasWake: Boolean = true,
    val homeScreenOverlayEnabled: Boolean = true,
    val homeScreenBottomBarPinned: Boolean = false,
    val wakeWordPhrase: String = "Hey JARVIS",
    val wakeWordSensitivity: WakeWordSensitivity = WakeWordSensitivity.MEDIUM,
    val autoReturnToListening: Boolean = true,
    val continuousConversation: Boolean = false,
    val startOnBoot: Boolean = false,
    val callerAnnouncementEnabled: Boolean = true,
    val autoAnswerCallsEnabled: Boolean = false,
    val automationEnabled: Boolean = true,
    val confirmSensitiveActions: Boolean = true,
    val aiProvider: AiProvider = AiProvider.AUTO,
    val geminiModel: GeminiModelOption = GeminiModelOption.GEMINI_2_5_FLASH,
    val resolvedGeminiModelId: String? = null,
    val groqModel: GroqModelOption = GroqModelOption.LLAMA_3_3_70B,
    val resolvedGroqModelId: String? = null,
    val autoFixAiErrors: Boolean = true,
    val streamingEnabled: Boolean = true,
    val conversationMemoryEnabled: Boolean = true,
    val hologramEnabled: Boolean = true,
    val themeColor: HudThemeColor = HudThemeColor.CYAN,
    val dynamicWaveformsEnabled: Boolean = true
)

data class TtsVoiceInfo(
    val name: String,
    val locale: String,
    val isNetwork: Boolean
)
