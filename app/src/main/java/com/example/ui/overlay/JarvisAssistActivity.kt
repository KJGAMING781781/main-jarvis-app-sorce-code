package com.example.ui.overlay

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.example.JarvisApplication
import com.example.MainActivity
import com.example.ai.GeminiExecutionUpdate
import com.example.data.ConversationEntity
import com.example.model.ActionStatus
import com.example.model.AssistantState
import com.example.model.CommandCategory
import com.example.model.ConversationTurn
import com.example.model.JarvisAction
import com.example.model.JarvisSettings
import com.example.model.VoiceProfile
import com.example.services.WakeWordEventBus
import com.example.ui.theme.JarvisTheme
import com.example.voice.SoundEffectsManager
import com.example.voice.SpeechRecognitionManager
import com.example.voice.TextToSpeechManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID

/**
 * Translucent bottom-anchored Gemini-style Assist Activity triggered via Android ASSIST /
 * power-button / swipe gesture or wake-word fallback when overlay permission is not granted.
 */
class JarvisAssistActivity : ComponentActivity() {

    private lateinit var app: JarvisApplication
    private lateinit var speechManager: SpeechRecognitionManager
    private lateinit var ttsManager: TextToSpeechManager
    private val soundEffects = SoundEffectsManager()

    private var sheetState by mutableStateOf(OverlaySheetState(isVisible = true))
    private var inputDraft by mutableStateOf("")
    private var activeQueryJob: Job? = null
    private var activeTurnId: String? = null
    private var activeAction: JarvisAction? = null

    private val micPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            beginListeningSession()
        } else {
            sheetState = sheetState.copy(
                assistantState = AssistantState.ERROR,
                statusHint = "Microphone permission is required for voice commands, Sir."
            )
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
        app = application as JarvisApplication
        speechManager = SpeechRecognitionManager(applicationContext)
        ttsManager = TextToSpeechManager(applicationContext)

        if (WakeWordEventBus.serviceRunning.value) {
            WakeWordEventBus.requestPause(true)
        }

        lifecycleScope.launch {
            val settings = app.settingsRepository.getCurrentSettings()
            sheetState = sheetState.copy(
                wakePhrase = settings.wakeWordPhrase,
                silentMode = settings.silentWakeWord,
                themeColor = settings.themeColor,
                personalityMode = settings.personalityMode,
                voiceProfile = settings.voiceProfile
            )
            val trailing = intent?.getStringExtra(EXTRA_TRAILING_COMMAND)
            if (!trailing.isNullOrBlank()) {
                submitPrompt(trailing)
            } else {
                soundEffects.playSubtleActivationTone()
                if (ContextCompat.checkSelfPermission(this@JarvisAssistActivity, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                    beginListeningSession(settings)
                } else {
                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
        }

        lifecycleScope.launch {
            speechManager.rmsLevel.collect { rms ->
                sheetState = sheetState.copy(rmsLevel = rms)
            }
        }
        lifecycleScope.launch {
            speechManager.partialText.collect { partial ->
                if (partial.isNotBlank()) {
                    sheetState = sheetState.copy(partialTranscript = partial)
                }
            }
        }

        setContent {
            JarvisTheme(themeColor = sheetState.themeColor) {
                Box(modifier = Modifier.fillMaxSize()) {
                    GeminiStyleHomeScreenOverlay(
                        state = sheetState,
                        inputDraft = inputDraft,
                        onInputDraftChange = { inputDraft = it },
                        onInputFocusChanged = {},
                        onSubmitText = {
                            val prompt = inputDraft.trim()
                            if (prompt.isNotEmpty()) {
                                inputDraft = ""
                                submitPrompt(prompt)
                            }
                        },
                        onMicClick = { toggleListening() },
                        onStopSpeaking = {
                            ttsManager.stop()
                            sheetState = sheetState.copy(assistantState = AssistantState.IDLE)
                        },
                        onReplayVoice = {
                            val reply = sheetState.jarvisReply
                            if (reply.isNotBlank()) {
                                lifecycleScope.launch {
                                    val s = app.settingsRepository.getCurrentSettings()
                                    speakReply(reply, s)
                                }
                            }
                        },
                        onRunPendingAction = { executePendingAction() },
                        onCancelPendingAction = { cancelPendingAction() },
                        onOpenFullApp = {
                            startActivity(
                                Intent(this@JarvisAssistActivity, MainActivity::class.java).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                                }
                            )
                            finish()
                        },
                        onOpenSettings = {
                            startActivity(
                                Intent(this@JarvisAssistActivity, MainActivity::class.java).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                                    putExtra(MainActivity.EXTRA_OPEN_SETTINGS, true)
                                }
                            )
                            finish()
                        },
                        onExpandPinnedBar = {},
                        onCycleVoiceProfile = { cycleAssistVoiceProfile() },
                        onDismiss = { finish() },
                        includeScrimDismiss = true,
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }
            }
        }
    }

    private fun toggleListening() {
        if (ttsManager.isSpeaking.value) {
            ttsManager.stop()
        }
        if (speechManager.isListening.value) {
            speechManager.stopListening()
            sheetState = sheetState.copy(assistantState = AssistantState.IDLE, rmsLevel = 0f)
        } else {
            soundEffects.playSubtleActivationTone()
            beginListeningSession()
        }
    }

    private fun beginListeningSession(preloadedSettings: JarvisSettings? = null) {
        lifecycleScope.launch {
            val settings = preloadedSettings ?: app.settingsRepository.getCurrentSettings()
            sheetState = sheetState.copy(
                assistantState = AssistantState.LISTENING,
                partialTranscript = "",
                statusHint = "Listening, Sir…"
            )
            speechManager.startListening(
                language = settings.language,
                suppressSystemBeeps = true,
                onResult = { transcript ->
                    val lower = transcript.lowercase(Locale.ROOT).trim()
                    if (lower == "close" || lower == "dismiss" || lower == "stop speaking") {
                        ttsManager.stop()
                        finish()
                    } else {
                        submitPrompt(transcript)
                    }
                },
                onError = { _ -> },
                onErrorCode = { code, errMsg ->
                    if (!SpeechRecognitionManager.isSilentTimeoutOrNoMatch(code)) {
                        soundEffects.playErrorPulse()
                    }
                    sheetState = sheetState.copy(
                        assistantState = AssistantState.ERROR,
                        statusHint = errMsg,
                        rmsLevel = 0f
                    )
                }
            )
        }
    }

    private fun submitPrompt(prompt: String) {
        val trimmed = prompt.trim()
        if (trimmed.isEmpty()) return

        activeQueryJob?.cancel()
        activeQueryJob = lifecycleScope.launch {
            val settings = app.settingsRepository.getCurrentSettings()
            val telemetry = app.deviceController.readTelemetry()
            val dao = app.database.conversationDao()
            val recentHistory = dao.observeConversations().first().take(8).map {
                ConversationTurn(id = it.id, userText = it.userText, jarvisReply = it.jarvisReply, timestampMillis = it.timestampMillis)
            }
            val customCommands = dao.observeCustomCommands().first().map {
                com.example.model.CustomVoiceCommand(it.id, it.triggerPhrase, it.actionType, it.actionPayload)
            }

            val turnId = UUID.randomUUID().toString()
            activeTurnId = turnId
            activeAction = null

            sheetState = sheetState.copy(
                assistantState = AssistantState.THINKING,
                userQuery = trimmed,
                jarvisReply = "",
                partialTranscript = "",
                pendingAction = null,
                statusHint = null
            )

            app.geminiRepository.processPrompt(
                userPrompt = trimmed,
                imageBase64 = null,
                settings = settings,
                telemetry = telemetry,
                recentHistory = recentHistory,
                customCommands = customCommands
            ).collect { update ->
                when (update) {
                    is GeminiExecutionUpdate.Partial -> {
                        sheetState = sheetState.copy(
                            assistantState = AssistantState.THINKING,
                            jarvisReply = update.accumulatedText
                        )
                    }
                    is GeminiExecutionUpdate.Completed -> {
                        val parsed = update.parsed
                        val action = parsed.action
                        activeAction = action

                        if (update.autoFixedGeminiModel != null || update.autoFixedGroqModel != null) {
                            app.settingsRepository.updateSettings { cur ->
                                cur.copy(
                                    resolvedGeminiModelId = update.autoFixedGeminiModel ?: cur.resolvedGeminiModelId,
                                    geminiModel = update.autoFixedGeminiModel?.let { id ->
                                        com.example.model.GeminiModelOption.entries.firstOrNull { it.modelId == id }
                                    } ?: cur.geminiModel,
                                    resolvedGroqModelId = update.autoFixedGroqModel ?: cur.resolvedGroqModelId,
                                    groqModel = update.autoFixedGroqModel?.let { id ->
                                        com.example.model.GroqModelOption.entries.firstOrNull { it.modelId == id }
                                    } ?: cur.groqModel
                                )
                            }
                        }

                        var effectiveSettings = settings
                        when (action) {
                            is JarvisAction.SwitchPersonality -> {
                                app.settingsRepository.updateSettings { it.copy(personalityMode = action.mode) }
                                effectiveSettings = effectiveSettings.copy(personalityMode = action.mode)
                            }
                            is JarvisAction.SwitchVoice -> {
                                app.settingsRepository.updateSettings {
                                    it.copy(
                                        voiceProfile = action.profile,
                                        selectedVoiceName = null,
                                        speechPitch = action.profile.defaultPitch,
                                        speechRate = action.profile.defaultRate
                                    )
                                }
                                effectiveSettings = effectiveSettings.copy(
                                    voiceProfile = action.profile,
                                    selectedVoiceName = null,
                                    speechPitch = action.profile.defaultPitch,
                                    speechRate = action.profile.defaultRate
                                )
                            }
                            is JarvisAction.SwitchLanguage -> {
                                app.settingsRepository.updateSettings { it.copy(language = action.language) }
                                effectiveSettings = effectiveSettings.copy(language = action.language)
                            }
                            is JarvisAction.SetCallerAnnouncement -> {
                                app.settingsRepository.updateSettings { it.copy(callerAnnouncementEnabled = action.enable) }
                                effectiveSettings = effectiveSettings.copy(callerAnnouncementEnabled = action.enable)
                            }
                            is JarvisAction.SetAutoAnswerCalls -> {
                                app.settingsRepository.updateSettings { it.copy(autoAnswerCallsEnabled = action.enable) }
                                effectiveSettings = effectiveSettings.copy(autoAnswerCallsEnabled = action.enable)
                            }
                            else -> Unit
                        }

                        var actionStatus = ActionStatus.PENDING
                        if (action != null && effectiveSettings.automationEnabled &&
                            !(action.requiresConfirmation && effectiveSettings.confirmSensitiveActions)
                        ) {
                            if (action is JarvisAction.SwitchPersonality ||
                                action is JarvisAction.SwitchVoice ||
                                action is JarvisAction.SwitchLanguage ||
                                action is JarvisAction.SetCallerAnnouncement ||
                                action is JarvisAction.SetAutoAnswerCalls
                            ) {
                                actionStatus = ActionStatus.EXECUTED
                            } else {
                                val res = app.commandExecutor.execute(action)
                                actionStatus = if (res.isSuccess) ActionStatus.EXECUTED else ActionStatus.PENDING
                                if (res.isSuccess) soundEffects.playActionConfirmSound()
                            }
                        }

                        dao.upsertConversation(
                            ConversationEntity(
                                id = turnId,
                                userText = trimmed,
                                jarvisReply = parsed.spokenAndDisplayText,
                                timestampMillis = System.currentTimeMillis(),
                                languageCode = effectiveSettings.language.name,
                                personalityName = effectiveSettings.personalityMode.name,
                                categoryName = if (action != null) CommandCategory.AUTOMATION.name else CommandCategory.VOICE.name,
                                actionTitle = action?.title,
                                actionSubtitle = action?.subtitle,
                                actionStatusName = actionStatus.name,
                                hasAttachedImage = false
                            )
                        )

                        sheetState = sheetState.copy(
                            assistantState = if (effectiveSettings.voiceResponseEnabled) AssistantState.SPEAKING else AssistantState.IDLE,
                            jarvisReply = parsed.spokenAndDisplayText,
                            pendingAction = action,
                            actionStatus = actionStatus,
                            voiceProfile = effectiveSettings.voiceProfile,
                            personalityMode = effectiveSettings.personalityMode
                        )

                        if (effectiveSettings.voiceResponseEnabled) {
                            speakReply(parsed.spokenAndDisplayText, effectiveSettings)
                        }
                    }
                    is GeminiExecutionUpdate.Failed -> {
                        soundEffects.playErrorPulse()
                        sheetState = sheetState.copy(
                            assistantState = AssistantState.ERROR,
                            statusHint = update.errorMessage
                        )
                    }
                }
            }
        }
    }

    private fun cycleAssistVoiceProfile() {
        lifecycleScope.launch {
            val current = app.settingsRepository.getCurrentSettings()
            val next = when (current.voiceProfile) {
                VoiceProfile.CLASSIC_JARVIS -> VoiceProfile.MALE_NATURAL
                VoiceProfile.MALE_NATURAL -> VoiceProfile.FEMALE_NATURAL
                else -> VoiceProfile.CLASSIC_JARVIS
            }
            app.settingsRepository.updateSettings {
                it.copy(
                    voiceProfile = next,
                    selectedVoiceName = null,
                    speechPitch = next.defaultPitch,
                    speechRate = next.defaultRate
                )
            }
            sheetState = sheetState.copy(
                voiceProfile = next,
                statusHint = "Voice switched to ${next.label}, Sir."
            )
        }
    }

    private fun speakReply(text: String, settings: JarvisSettings) {
        sheetState = sheetState.copy(assistantState = AssistantState.SPEAKING)
        ttsManager.speak(
            text = text,
            language = settings.language,
            profile = settings.voiceProfile,
            customVoiceName = settings.selectedVoiceName,
            pitch = settings.speechPitch,
            rate = settings.speechRate
        ) {
            if (sheetState.assistantState == AssistantState.SPEAKING) {
                sheetState = sheetState.copy(assistantState = AssistantState.IDLE)
            }
        }
    }

    private fun executePendingAction() {
        val action = activeAction ?: return
        val turnId = activeTurnId
        lifecycleScope.launch {
            app.commandExecutor.execute(action).onSuccess { msg ->
                soundEffects.playActionConfirmSound()
                if (turnId != null) {
                    app.database.conversationDao().updateActionStatus(turnId, ActionStatus.EXECUTED.name)
                }
                sheetState = sheetState.copy(actionStatus = ActionStatus.EXECUTED, statusHint = msg)
            }.onFailure { err ->
                soundEffects.playErrorPulse()
                sheetState = sheetState.copy(statusHint = err.message ?: "Action failed")
            }
        }
    }

    private fun cancelPendingAction() {
        val turnId = activeTurnId
        lifecycleScope.launch {
            if (turnId != null) {
                app.database.conversationDao().updateActionStatus(turnId, ActionStatus.CANCELLED.name)
            }
            sheetState = sheetState.copy(actionStatus = ActionStatus.CANCELLED, statusHint = "Cancelled, Sir.")
        }
    }

    override fun onDestroy() {
        activeQueryJob?.cancel()
        speechManager.release()
        ttsManager.release()
        if (WakeWordEventBus.serviceRunning.value) {
            WakeWordEventBus.requestPause(false)
        }
        super.onDestroy()
    }

    companion object {
        const val EXTRA_TRAILING_COMMAND = "extra_trailing_command"
    }
}
