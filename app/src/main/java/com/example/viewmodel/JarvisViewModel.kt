package com.example.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.JarvisApplication
import com.example.ai.GeminiExecutionUpdate
import com.example.automation.QuickLaunchTarget
import com.example.calls.IncomingCallUiState
import com.example.data.ConversationEntity
import com.example.data.CustomCommandEntity
import com.example.data.NoteEntity
import com.example.model.ActionStatus
import com.example.model.AiProvider
import com.example.model.ApiConnectionStatus
import com.example.model.AssistantLanguage
import com.example.model.AssistantState
import com.example.model.CommandCategory
import com.example.model.ConversationTurn
import com.example.model.CustomVoiceCommand
import com.example.model.DeviceTelemetry
import com.example.model.GeminiModelOption
import com.example.model.GroqModelOption
import com.example.model.HudThemeColor
import com.example.model.JarvisAction
import com.example.model.JarvisSettings
import com.example.model.NoteItem
import com.example.model.PermissionStatusSnapshot
import com.example.model.PersonalityMode
import com.example.model.TtsVoiceInfo
import com.example.model.VoiceProfile
import com.example.model.WakeWordSensitivity
import com.example.security.SecureKeyStorage
import com.example.services.JarvisForegroundService
import com.example.services.WakeWordEventBus
import com.example.voice.SoundEffectsManager
import com.example.voice.SpeechRecognitionManager
import com.example.voice.TextToSpeechManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.Locale
import java.util.UUID

data class JarvisUiState(
    val assistantState: AssistantState = AssistantState.IDLE,
    val settings: JarvisSettings = JarvisSettings(),
    val telemetry: DeviceTelemetry = DeviceTelemetry(),
    val permissions: PermissionStatusSnapshot = PermissionStatusSnapshot(),
    val activeTurn: ConversationTurn? = null,
    val chatTurns: List<ConversationTurn> = emptyList(),
    val historyTurns: List<ConversationTurn> = emptyList(),
    val notes: List<NoteItem> = emptyList(),
    val customCommands: List<CustomVoiceCommand> = emptyList(),
    val quickLaunchApps: List<QuickLaunchTarget> = emptyList(),
    val availableVoices: List<TtsVoiceInfo> = emptyList(),
    val hasApiKey: Boolean = false,
    val apiKeyInput: String = "",
    val apiConnectionStatus: ApiConnectionStatus = ApiConnectionStatus.UNCONFIGURED,
    val apiStatusMessage: String = "",
    val geminiKeyAutoFromSecrets: Boolean = false,
    val hasGroqApiKey: Boolean = false,
    val groqApiKeyInput: String = "",
    val groqConnectionStatus: ApiConnectionStatus = ApiConnectionStatus.UNCONFIGURED,
    val groqStatusMessage: String = "",
    val autoDetectBusy: Boolean = false,
    val wakeWordServiceRunning: Boolean = false,
    val wakeWordServiceStatus: String = "Inactive",
    val rmsLevel: Float = 0f,
    val partialTranscript: String = "",
    val commandInput: String = "",
    val attachedImageUri: Uri? = null,
    val historyQuery: String = "",
    val selectedHistoryCategory: CommandCategory = CommandCategory.ALL,
    val mediaVolumePercent: Int = 50,
    val errorMessage: String? = null,
    val statusBanner: String? = null,
    val pendingConfirmationTurn: ConversationTurn? = null,
    val showBottomWakeBar: Boolean = false,
    val incomingCallState: IncomingCallUiState? = null
)

class JarvisViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as JarvisApplication
    private val dao = app.database.conversationDao()
    private val settingsRepo = app.settingsRepository
    private val geminiRepo = app.geminiRepository
    private val appLauncher = app.appLauncher
    private val deviceController = app.deviceController
    private val commandExecutor = app.commandExecutor
    private val permissionManager = app.permissionManager

    private val soundEffects = SoundEffectsManager()
    private val speechManager = SpeechRecognitionManager(application.applicationContext)
    private val ttsManager = TextToSpeechManager(application.applicationContext)

    private val isThinking = MutableStateFlow(false)
    private val hasErrorState = MutableStateFlow(false)
    private val errorMsgFlow = MutableStateFlow<String?>(null)
    private val telemetryFlow = MutableStateFlow(deviceController.readTelemetry())
    private val permissionsFlow = MutableStateFlow(permissionManager.snapshot())
    private val activeTurnFlow = MutableStateFlow<ConversationTurn?>(null)
    private val streamingTurnFlow = MutableStateFlow<ConversationTurn?>(null)
    private val pendingConfirmFlow = MutableStateFlow<ConversationTurn?>(null)

    private val commandInputFlow = MutableStateFlow("")
    private val attachedImageUriFlow = MutableStateFlow<Uri?>(null)
    private val historyQueryFlow = MutableStateFlow("")
    private val selectedCategoryFlow = MutableStateFlow(CommandCategory.ALL)
    private val statusBannerFlow = MutableStateFlow<String?>(null)
    private val inAppWakeBarFlow = MutableStateFlow(false)
    private val mediaVolumeFlow = MutableStateFlow(deviceController.getMediaVolumePercent())

    private val apiKeyInputFlow = MutableStateFlow(geminiRepo.getRawApiKey())
    private val hasApiKeyFlow = MutableStateFlow(geminiRepo.hasApiKey())
    private val apiStatusFlow = MutableStateFlow(
        if (geminiRepo.hasApiKey()) ApiConnectionStatus.CONNECTED else ApiConnectionStatus.UNCONFIGURED
    )
    private val apiStatusMsgFlow = MutableStateFlow(
        if (geminiRepo.hasApiKey()) {
            if (geminiRepo.isGeminiKeyFromBuildConfig()) "Auto-detected Gemini key from app configuration"
            else "Key encrypted in Android Keystore"
        } else "Enter or paste Gemini API key (AIza…)"
    )
    private val geminiFromBuildConfigFlow = MutableStateFlow(geminiRepo.isGeminiKeyFromBuildConfig())

    private val groqApiKeyInputFlow = MutableStateFlow(geminiRepo.getRawGroqApiKey())
    private val hasGroqApiKeyFlow = MutableStateFlow(geminiRepo.hasGroqApiKey())
    private val groqStatusFlow = MutableStateFlow(
        if (geminiRepo.hasGroqApiKey()) ApiConnectionStatus.CONNECTED else ApiConnectionStatus.UNCONFIGURED
    )
    private val groqStatusMsgFlow = MutableStateFlow(
        if (geminiRepo.hasGroqApiKey()) "Groq key encrypted in Android Keystore"
        else "Enter or paste Groq API key (gsk_…)"
    )
    private val autoDetectBusyFlow = MutableStateFlow(false)

    private var activeGenerationJob: Job? = null
    private var autoDetectJob: Job? = null
    private var lastAutoDetectedGeminiKey: String? = null
    private var lastAutoDetectedGroqKey: String? = null

    private val voiceRuntimeFlow = combine(
        isThinking,
        hasErrorState,
        speechManager.isListening,
        ttsManager.isSpeaking,
        speechManager.rmsLevel
    ) { thinking, err, listening, speaking, rms ->
        VoiceRuntime(thinking, err, listening, speaking, rms)
    }

    private val geminiMetaFlow = combine(
        hasApiKeyFlow,
        apiKeyInputFlow,
        apiStatusFlow,
        apiStatusMsgFlow,
        geminiFromBuildConfigFlow
    ) { hasKey, keyInput, status, msg, fromSecrets ->
        GeminiMeta(hasKey, keyInput, status, msg, fromSecrets)
    }

    private val groqMetaFlow = combine(
        hasGroqApiKeyFlow,
        groqApiKeyInputFlow,
        groqStatusFlow,
        groqStatusMsgFlow,
        autoDetectBusyFlow
    ) { hasGroq, groqInput, gStatus, gMsg, busy ->
        GroqMeta(hasGroq, groqInput, gStatus, gMsg, busy)
    }

    private val apiMetaFlow = combine(
        geminiMetaFlow,
        groqMetaFlow,
        ttsManager.availableVoices
    ) { gem, groq, voices ->
        ApiAndVoiceMeta(gem, groq, voices)
    }

    private val uiInputsFlow = combine(
        commandInputFlow,
        attachedImageUriFlow,
        historyQueryFlow,
        selectedCategoryFlow,
        statusBannerFlow
    ) { input, imageUri, hQuery, category, banner ->
        UiInputs(input, imageUri, hQuery, category, banner)
    }

    private val dbContentFlow = combine(
        dao.observeConversations(),
        dao.observeNotes(),
        dao.observeCustomCommands()
    ) { convEntities, noteEntities, cmdEntities ->
        DbSnapshot(
            conversations = convEntities.map { it.toDomain() },
            notes = noteEntities.map { NoteItem(it.id, it.content, it.timestampMillis, it.isCompleted) },
            customCommands = cmdEntities.map { CustomVoiceCommand(it.id, it.triggerPhrase, it.actionType, it.actionPayload) }
        )
    }

    private val serviceAndMiscFlow = combine(
        WakeWordEventBus.serviceRunning,
        WakeWordEventBus.serviceStatus,
        speechManager.partialText,
        mediaVolumeFlow,
        errorMsgFlow
    ) { fgsRunning, fgsStatus, partial, vol, errMsg ->
        ServiceMisc(fgsRunning, fgsStatus, partial, vol, errMsg)
    }

    private val turnsAndOverlaysFlow = combine(
        activeTurnFlow,
        streamingTurnFlow,
        pendingConfirmFlow,
        telemetryFlow,
        permissionsFlow,
        inAppWakeBarFlow,
        app.incomingCallCoordinator.activeCallState
    ) { arr ->
        TurnsAndDevice(
            activeTurn = arr[0] as ConversationTurn?,
            streamingTurn = arr[1] as ConversationTurn?,
            confirmTurn = arr[2] as ConversationTurn?,
            telemetry = arr[3] as DeviceTelemetry,
            perms = arr[4] as PermissionStatusSnapshot,
            showBottomWakeBar = arr[5] as Boolean,
            incomingCallState = arr[6] as IncomingCallUiState?
        )
    }

    val uiState: StateFlow<JarvisUiState> = combine(
        settingsRepo.settingsFlow,
        dbContentFlow,
        voiceRuntimeFlow,
        apiMetaFlow,
        uiInputsFlow,
        serviceAndMiscFlow,
        turnsAndOverlaysFlow
    ) { arr ->
        val settings = arr[0] as JarvisSettings
        val db = arr[1] as DbSnapshot
        val voice = arr[2] as VoiceRuntime
        val apiMeta = arr[3] as ApiAndVoiceMeta
        val inputs = arr[4] as UiInputs
        val svc = arr[5] as ServiceMisc
        val td = arr[6] as TurnsAndDevice

        val derivedState = when {
            voice.listening -> AssistantState.LISTENING
            voice.thinking -> AssistantState.THINKING
            voice.speaking -> AssistantState.SPEAKING
            voice.err -> AssistantState.ERROR
            else -> AssistantState.IDLE
        }

        val chatList = buildList {
            td.streamingTurn?.let { add(it) }
            addAll(db.conversations)
        }

        JarvisUiState(
            assistantState = derivedState,
            settings = settings,
            telemetry = td.telemetry,
            permissions = td.perms,
            activeTurn = td.streamingTurn ?: td.activeTurn ?: db.conversations.firstOrNull(),
            chatTurns = chatList,
            historyTurns = db.conversations,
            notes = db.notes,
            customCommands = db.customCommands,
            quickLaunchApps = appLauncher.getQuickLaunchTargets(),
            availableVoices = apiMeta.voices,
            hasApiKey = apiMeta.gemini.hasKey,
            apiKeyInput = apiMeta.gemini.keyInput,
            apiConnectionStatus = apiMeta.gemini.status,
            apiStatusMessage = apiMeta.gemini.msg,
            geminiKeyAutoFromSecrets = apiMeta.gemini.fromSecrets,
            hasGroqApiKey = apiMeta.groq.hasKey,
            groqApiKeyInput = apiMeta.groq.keyInput,
            groqConnectionStatus = apiMeta.groq.status,
            groqStatusMessage = apiMeta.groq.msg,
            autoDetectBusy = apiMeta.groq.autoDetectBusy,
            wakeWordServiceRunning = svc.fgsRunning,
            wakeWordServiceStatus = svc.fgsStatus,
            rmsLevel = voice.rms,
            partialTranscript = svc.partial,
            commandInput = inputs.input,
            attachedImageUri = inputs.imageUri,
            historyQuery = inputs.hQuery,
            selectedHistoryCategory = inputs.category,
            mediaVolumePercent = svc.vol,
            errorMessage = svc.errMsg,
            statusBanner = inputs.banner,
            pendingConfirmationTurn = td.confirmTurn,
            showBottomWakeBar = td.showBottomWakeBar,
            incomingCallState = td.incomingCallState
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = JarvisUiState(
            telemetry = deviceController.readTelemetry(),
            permissions = permissionManager.snapshot(),
            quickLaunchApps = appLauncher.getQuickLaunchTargets(),
            hasApiKey = geminiRepo.hasApiKey(),
            apiKeyInput = geminiRepo.getRawApiKey(),
            geminiKeyAutoFromSecrets = geminiRepo.isGeminiKeyFromBuildConfig(),
            hasGroqApiKey = geminiRepo.hasGroqApiKey(),
            groqApiKeyInput = geminiRepo.getRawGroqApiKey()
        )
    )

    init {
        viewModelScope.launch {
            while (true) {
                telemetryFlow.value = deviceController.readTelemetry()
                permissionsFlow.value = permissionManager.snapshot()
                mediaVolumeFlow.value = deviceController.getMediaVolumePercent()
                delay(12_000L)
            }
        }

        // Auto-detect configured Gemini / Groq API keys and automatically verify & set best working model
        autoFixAllAi(showUserBanner = false)

        // Listen for background wake-word events ("Hey JARVIS" / "Hey Gemini" / "Smart JARVIS")
        viewModelScope.launch {
            WakeWordEventBus.wakeWordEvents.collect { trailingCommand ->
                clearError()
                if (ttsManager.isSpeaking.value) {
                    ttsManager.stop()
                }
                // Inside MainActivity, keep the bottom navigation bar visible so it morphs into the
                // animated glowing microphone + reactive sound waves without hiding navigation.
                inAppWakeBarFlow.value = false
                if (!trailingCommand.isNullOrBlank()) {
                    submitPrompt(trailingCommand, CommandCategory.VOICE)
                } else {
                    startVoiceListening()
                }
            }
        }
    }

    fun refreshSystemStatus() {
        telemetryFlow.value = deviceController.readTelemetry()
        permissionsFlow.value = permissionManager.snapshot()
        mediaVolumeFlow.value = deviceController.getMediaVolumePercent()
        ttsManager.refreshAvailableVoices()
    }

    fun updateCommandInput(value: String) {
        commandInputFlow.value = value
    }

    fun attachImage(uri: Uri?) {
        attachedImageUriFlow.value = uri
    }

    fun updateHistoryQuery(query: String) {
        historyQueryFlow.value = query
    }

    fun selectHistoryCategory(category: CommandCategory) {
        selectedCategoryFlow.value = category
    }

    fun clearError() {
        hasErrorState.value = false
        errorMsgFlow.value = null
    }

    fun dismissBanner() {
        statusBannerFlow.value = null
    }

    fun openBottomWakeBarWithMic() {
        clearError()
        if (ttsManager.isSpeaking.value) {
            ttsManager.stop()
        }
        inAppWakeBarFlow.value = true
        if (!speechManager.isListening.value) {
            soundEffects.playMicActivateSound()
            startVoiceListening()
        }
    }

    fun dismissBottomWakeBar() {
        inAppWakeBarFlow.value = false
        if (speechManager.isListening.value) {
            speechManager.stopListening()
        }
        if (ttsManager.isSpeaking.value) {
            ttsManager.stop()
        }
        resumeWakeWordIfNeeded()
    }

    fun cycleQuickVoiceProfile() {
        val current = uiState.value.settings.voiceProfile
        val next = when (current) {
            VoiceProfile.CLASSIC_JARVIS -> VoiceProfile.MALE_NATURAL
            VoiceProfile.MALE_NATURAL -> VoiceProfile.FEMALE_NATURAL
            else -> VoiceProfile.CLASSIC_JARVIS
        }
        setVoiceProfile(next)
        showBanner("Voice switched to ${next.label}, Sir.")
    }

    fun showBanner(msg: String) {
        viewModelScope.launch {
            statusBannerFlow.value = msg
            delay(3400L)
            if (statusBannerFlow.value == msg) {
                statusBannerFlow.value = null
            }
        }
    }

    fun toggleVoiceListening() {
        clearError()
        if (ttsManager.isSpeaking.value) {
            ttsManager.stop()
        }
        if (speechManager.isListening.value) {
            speechManager.stopListening()
            if (WakeWordEventBus.serviceRunning.value) {
                WakeWordEventBus.requestPause(false)
            }
            return
        }
        soundEffects.playMicActivateSound()
        startVoiceListening()
    }

    private fun startVoiceListening() {
        if (WakeWordEventBus.serviceRunning.value) {
            WakeWordEventBus.requestPause(true)
        }
        val lang = uiState.value.settings.language
        speechManager.startListening(
            language = lang,
            suppressSystemBeeps = true,
            onResult = { transcript ->
                val lower = transcript.lowercase(Locale.ROOT).trim()
                when {
                    lower == "stop speaking" || lower == "be quiet" || lower == "stop talking" -> {
                        ttsManager.stop()
                        showBanner("Speech stopped, Sir.")
                        resumeWakeWordIfNeeded()
                    }
                    lower == "repeat" || lower == "repeat response" || lower == "say that again" -> {
                        val s = uiState.value.settings
                        ttsManager.repeatLast(s.language, s.voiceProfile, s.selectedVoiceName, s.speechPitch, s.speechRate)
                        resumeWakeWordIfNeeded()
                    }
                    else -> {
                        submitPrompt(transcript, CommandCategory.VOICE)
                    }
                }
            },
            onError = { _ -> },
            onErrorCode = { code, errMsg ->
                if (!SpeechRecognitionManager.isSilentTimeoutOrNoMatch(code)) {
                    soundEffects.playErrorPulse()
                    hasErrorState.value = true
                    errorMsgFlow.value = errMsg
                    showBanner(errMsg)
                }
                resumeWakeWordIfNeeded()
            }
        )
    }

    private fun resumeWakeWordIfNeeded() {
        val s = uiState.value.settings
        if (s.wakeWordEnabled && s.autoReturnToListening && WakeWordEventBus.serviceRunning.value) {
            WakeWordEventBus.requestPause(false)
        }
    }

    fun stopSpeaking() {
        ttsManager.stop()
    }

    fun stopGeneration() {
        activeGenerationJob?.cancel()
        geminiRepo.stopGeneration()
        isThinking.value = false
        streamingTurnFlow.value = null
    }

    fun submitPrompt(
        rawText: String = commandInputFlow.value,
        category: CommandCategory = CommandCategory.AI_CHAT
    ) {
        val trimmed = rawText.trim()
        val imageUri = attachedImageUriFlow.value
        if (trimmed.isEmpty() && imageUri == null) return

        val effectivePrompt = trimmed.ifEmpty { "Analyze this image and describe what you see, Sir." }
        commandInputFlow.value = ""
        attachedImageUriFlow.value = null
        clearError()

        activeGenerationJob?.cancel()
        activeGenerationJob = viewModelScope.launch {
            isThinking.value = true
            telemetryFlow.value = deviceController.readTelemetry()
            val settings = uiState.value.settings
            val turnId = UUID.randomUUID().toString()

            val imageBase64 = imageUri?.let { encodeImageToBase64(it) }

            val placeholderTurn = ConversationTurn(
                id = turnId,
                userText = effectivePrompt,
                jarvisReply = "",
                language = settings.language,
                personalityMode = settings.personalityMode,
                category = category,
                isStreaming = true,
                hasAttachedImage = imageBase64 != null
            )
            streamingTurnFlow.value = placeholderTurn

            geminiRepo.processPrompt(
                userPrompt = effectivePrompt,
                imageBase64 = imageBase64,
                settings = settings,
                telemetry = telemetryFlow.value,
                recentHistory = uiState.value.historyTurns,
                customCommands = uiState.value.customCommands
            ).collect { update ->
                when (update) {
                    is GeminiExecutionUpdate.Partial -> {
                        isThinking.value = false
                        streamingTurnFlow.value = placeholderTurn.copy(
                            jarvisReply = update.accumulatedText,
                            isStreaming = true
                        )
                    }
                    is GeminiExecutionUpdate.Completed -> {
                        isThinking.value = false
                        streamingTurnFlow.value = null
                        val parsed = update.parsed

                        // Persist auto-healed Gemini / Groq model IDs if fallback rediscovery switched models
                        if (update.autoFixedGeminiModel != null || update.autoFixedGroqModel != null) {
                            settingsRepo.updateSettings { cur ->
                                cur.copy(
                                    resolvedGeminiModelId = update.autoFixedGeminiModel ?: cur.resolvedGeminiModelId,
                                    geminiModel = update.autoFixedGeminiModel?.let { id ->
                                        GeminiModelOption.entries.firstOrNull { it.modelId.equals(id, ignoreCase = true) }
                                    } ?: cur.geminiModel,
                                    resolvedGroqModelId = update.autoFixedGroqModel ?: cur.resolvedGroqModelId,
                                    groqModel = update.autoFixedGroqModel?.let { id ->
                                        GroqModelOption.entries.firstOrNull { it.modelId.equals(id, ignoreCase = true) }
                                    } ?: cur.groqModel
                                )
                            }
                            update.autoFixedGeminiModel?.let { newGem ->
                                apiStatusFlow.value = ApiConnectionStatus.CONNECTED
                                apiStatusMsgFlow.value = "Auto-fixed active model -> $newGem"
                                showBanner("Auto-switched to working Gemini model: $newGem")
                            }
                            update.autoFixedGroqModel?.let { newGroq ->
                                groqStatusFlow.value = ApiConnectionStatus.CONNECTED
                                groqStatusMsgFlow.value = "Auto-fixed active model -> $newGroq"
                                showBanner("Auto-switched to working Groq model: $newGroq")
                            }
                        } else {
                            when (update.usedProvider) {
                                AiProvider.GEMINI -> {
                                    apiStatusFlow.value = ApiConnectionStatus.CONNECTED
                                }
                                AiProvider.GROQ -> {
                                    groqStatusFlow.value = ApiConnectionStatus.CONNECTED
                                }
                                else -> Unit
                            }
                        }

                        // Handle instant personality, voice profile, or language switch if requested
                        var effectiveSettings = settings
                        when (val act = parsed.action) {
                            is JarvisAction.SwitchPersonality -> {
                                setPersonalityMode(act.mode)
                                effectiveSettings = effectiveSettings.copy(personalityMode = act.mode)
                            }
                            is JarvisAction.SwitchVoice -> {
                                setVoiceProfile(act.profile)
                                effectiveSettings = effectiveSettings.copy(
                                    voiceProfile = act.profile,
                                    selectedVoiceName = null,
                                    speechPitch = act.profile.defaultPitch,
                                    speechRate = act.profile.defaultRate
                                )
                            }
                            is JarvisAction.SwitchLanguage -> {
                                settingsRepo.updateSettings { it.copy(language = act.language) }
                                effectiveSettings = effectiveSettings.copy(language = act.language)
                            }
                            is JarvisAction.SetCallerAnnouncement -> {
                                settingsRepo.updateSettings { it.copy(callerAnnouncementEnabled = act.enable) }
                                effectiveSettings = effectiveSettings.copy(callerAnnouncementEnabled = act.enable)
                            }
                            is JarvisAction.SetAutoAnswerCalls -> {
                                settingsRepo.updateSettings { it.copy(autoAnswerCallsEnabled = act.enable) }
                                effectiveSettings = effectiveSettings.copy(autoAnswerCallsEnabled = act.enable)
                            }
                            else -> Unit
                        }

                        val completedTurn = ConversationTurn(
                            id = turnId,
                            userText = effectivePrompt,
                            jarvisReply = parsed.spokenAndDisplayText,
                            language = effectiveSettings.language,
                            personalityMode = effectiveSettings.personalityMode,
                            category = if (parsed.action != null) CommandCategory.AUTOMATION else category,
                            pendingAction = parsed.action,
                            actionStatus = ActionStatus.PENDING,
                            isStreaming = false,
                            hasAttachedImage = imageBase64 != null
                        )
                        activeTurnFlow.value = completedTurn
                        dao.upsertConversation(completedTurn.toEntity())

                        // Auto-execute safe non-sensitive actions if automation is enabled
                        val action = parsed.action
                        if (action != null && effectiveSettings.automationEnabled) {
                            val needsConfirm = action.requiresConfirmation && effectiveSettings.confirmSensitiveActions
                            if (needsConfirm) {
                                pendingConfirmFlow.value = completedTurn
                            } else if (action !is JarvisAction.SwitchPersonality &&
                                action !is JarvisAction.SwitchVoice &&
                                action !is JarvisAction.SwitchLanguage &&
                                action !is JarvisAction.SetCallerAnnouncement &&
                                action !is JarvisAction.SetAutoAnswerCalls
                            ) {
                                executeTurnAction(completedTurn)
                            } else {
                                updateTurnStatus(completedTurn.id, ActionStatus.EXECUTED)
                            }
                        }

                        if (effectiveSettings.voiceResponseEnabled) {
                            ttsManager.speak(
                                text = parsed.spokenAndDisplayText,
                                language = effectiveSettings.language,
                                profile = effectiveSettings.voiceProfile,
                                customVoiceName = effectiveSettings.selectedVoiceName,
                                pitch = effectiveSettings.speechPitch,
                                rate = effectiveSettings.speechRate
                            ) {
                                if (effectiveSettings.continuousConversation && category == CommandCategory.VOICE) {
                                    startVoiceListening()
                                } else {
                                    resumeWakeWordIfNeeded()
                                }
                            }
                        } else {
                            resumeWakeWordIfNeeded()
                        }
                    }
                    is GeminiExecutionUpdate.Failed -> {
                        isThinking.value = false
                        streamingTurnFlow.value = null
                        soundEffects.playErrorPulse()
                        hasErrorState.value = true
                        errorMsgFlow.value = update.errorMessage
                        if (settings.aiProvider == AiProvider.GROQ) {
                            groqStatusFlow.value = ApiConnectionStatus.ERROR
                            groqStatusMsgFlow.value = update.errorMessage
                        } else {
                            apiStatusFlow.value = ApiConnectionStatus.ERROR
                            apiStatusMsgFlow.value = update.errorMessage
                        }
                        showBanner(update.errorMessage)
                        resumeWakeWordIfNeeded()
                    }
                }
            }
        }
    }

    fun executeTurnAction(turn: ConversationTurn) {
        val action = turn.pendingAction ?: return
        pendingConfirmFlow.value = null
        viewModelScope.launch {
            val result = commandExecutor.execute(action)
            result.onSuccess { feedback ->
                soundEffects.playActionConfirmSound()
                updateTurnStatus(turn.id, ActionStatus.EXECUTED)
                telemetryFlow.value = deviceController.readTelemetry()
                mediaVolumeFlow.value = deviceController.getMediaVolumePercent()
                showBanner(feedback)
            }.onFailure { err ->
                soundEffects.playErrorPulse()
                showBanner(err.message ?: "Unable to execute ${action.title}")
            }
        }
    }

    fun cancelTurnAction(turn: ConversationTurn) {
        pendingConfirmFlow.value = null
        viewModelScope.launch {
            updateTurnStatus(turn.id, ActionStatus.CANCELLED)
            showBanner("${turn.pendingAction?.title ?: "Action"} cancelled, Sir.")
        }
    }

    fun runDirectAutomation(action: JarvisAction) {
        viewModelScope.launch {
            val settings = uiState.value.settings
            if (action.requiresConfirmation && settings.confirmSensitiveActions) {
                val turn = ConversationTurn(
                    userText = action.title,
                    jarvisReply = "Confirmation required for ${action.title}, Sir.",
                    category = CommandCategory.AUTOMATION,
                    pendingAction = action
                )
                pendingConfirmFlow.value = turn
                return@launch
            }
            commandExecutor.execute(action).onSuccess { msg ->
                soundEffects.playActionConfirmSound()
                telemetryFlow.value = deviceController.readTelemetry()
                mediaVolumeFlow.value = deviceController.getMediaVolumePercent()
                showBanner(msg)
            }.onFailure { err ->
                soundEffects.playErrorPulse()
                showBanner(err.message ?: "Action failed")
            }
        }
    }

    fun regenerateTurn(turn: ConversationTurn) {
        submitPrompt(turn.userText, CommandCategory.AI_CHAT)
    }

    fun replayTurnVoice(turn: ConversationTurn) {
        val s = uiState.value.settings
        ttsManager.speak(
            text = turn.jarvisReply,
            language = turn.language,
            profile = s.voiceProfile,
            customVoiceName = s.selectedVoiceName,
            pitch = s.speechPitch,
            rate = s.speechRate
        )
    }

    fun previewVoice(profile: VoiceProfile) {
        val s = uiState.value.settings
        val sample = when (profile) {
            VoiceProfile.CLASSIC_JARVIS -> "Good evening, Sir. Classic JARVIS systems are online and standing by."
            VoiceProfile.FUTURISTIC_AI -> "Holographic telemetry calibrated. Futuristic AI matrix ready."
            VoiceProfile.MALE_NATURAL -> "Hello Sir, natural male voice channel is active."
            VoiceProfile.FEMALE_NATURAL -> "Hello Sir, natural female voice channel is active."
            VoiceProfile.ROBOTIC_AI -> "Synthetic robotic vocal processor online. Ready for commands."
        }
        ttsManager.speak(
            text = sample,
            language = s.language,
            profile = profile,
            customVoiceName = null,
            pitch = profile.defaultPitch,
            rate = profile.defaultRate
        )
    }

    private suspend fun updateTurnStatus(turnId: String, status: ActionStatus) {
        val cur = activeTurnFlow.value
        if (cur?.id == turnId) {
            activeTurnFlow.value = cur.copy(actionStatus = status)
        }
        dao.updateActionStatus(turnId, status.name)
    }

    // --- Dual AI Settings (Gemini + Groq) & Auto-Detection ---
    fun updateApiKeyInput(value: String) {
        val clean = SecureKeyStorage.sanitizeApiKey(value)
        val detected = SecureKeyStorage.detectProviderFromKey(clean)
        if (detected == AiProvider.GROQ) {
            groqApiKeyInputFlow.value = clean
            geminiRepo.saveGroqApiKey(clean)
            hasGroqApiKeyFlow.value = true
            apiKeyInputFlow.value = geminiRepo.getRawApiKey()
            showBanner("Detected Groq key (gsk_…) — auto-saved & detecting model!")
            viewModelScope.launch { autoDetectGroqInternal(clean, null, showBannerOnSuccess = true) }
            return
        }
        apiKeyInputFlow.value = value
        if (detected == AiProvider.GEMINI && clean.length >= 35 && clean != lastAutoDetectedGeminiKey) {
            lastAutoDetectedGeminiKey = clean
            geminiRepo.saveApiKey(clean)
            hasApiKeyFlow.value = true
            geminiFromBuildConfigFlow.value = geminiRepo.isGeminiKeyFromBuildConfig()
            viewModelScope.launch {
                autoDetectGeminiInternal(clean, uiState.value.settings.geminiModel.modelId, showBannerOnSuccess = true)
            }
        }
    }

    fun updateGroqApiKeyInput(value: String) {
        val clean = SecureKeyStorage.sanitizeApiKey(value)
        val detected = SecureKeyStorage.detectProviderFromKey(clean)
        if (detected == AiProvider.GEMINI) {
            apiKeyInputFlow.value = clean
            geminiRepo.saveApiKey(clean)
            hasApiKeyFlow.value = true
            geminiFromBuildConfigFlow.value = geminiRepo.isGeminiKeyFromBuildConfig()
            groqApiKeyInputFlow.value = geminiRepo.getRawGroqApiKey()
            showBanner("Detected Gemini key (AIza…) — auto-saved & detecting model!")
            viewModelScope.launch { autoDetectGeminiInternal(clean, null, showBannerOnSuccess = true) }
            return
        }
        groqApiKeyInputFlow.value = value
        if (detected == AiProvider.GROQ && clean.length >= 40 && clean != lastAutoDetectedGroqKey) {
            lastAutoDetectedGroqKey = clean
            geminiRepo.saveGroqApiKey(clean)
            hasGroqApiKeyFlow.value = true
            viewModelScope.launch {
                autoDetectGroqInternal(clean, uiState.value.settings.groqModel.modelId, showBannerOnSuccess = true)
            }
        }
    }

    fun saveApiKey() {
        val key = SecureKeyStorage.sanitizeApiKey(apiKeyInputFlow.value)
        if (key.isEmpty()) {
            showBanner("Please enter a valid Gemini API key")
            return
        }
        if (SecureKeyStorage.detectProviderFromKey(key) == AiProvider.GROQ) {
            groqApiKeyInputFlow.value = key
            apiKeyInputFlow.value = geminiRepo.getRawApiKey()
            saveGroqApiKey()
            return
        }
        lastAutoDetectedGeminiKey = key
        geminiRepo.saveApiKey(key)
        apiKeyInputFlow.value = key
        hasApiKeyFlow.value = true
        geminiFromBuildConfigFlow.value = geminiRepo.isGeminiKeyFromBuildConfig()
        viewModelScope.launch {
            autoDetectGeminiInternal(key, uiState.value.settings.geminiModel.modelId, showBannerOnSuccess = true)
        }
    }

    fun saveGroqApiKey() {
        val key = SecureKeyStorage.sanitizeApiKey(groqApiKeyInputFlow.value)
        if (key.isEmpty()) {
            showBanner("Please enter a valid Groq API key")
            return
        }
        if (SecureKeyStorage.detectProviderFromKey(key) == AiProvider.GEMINI) {
            apiKeyInputFlow.value = key
            groqApiKeyInputFlow.value = geminiRepo.getRawGroqApiKey()
            saveApiKey()
            return
        }
        lastAutoDetectedGroqKey = key
        geminiRepo.saveGroqApiKey(key)
        groqApiKeyInputFlow.value = key
        hasGroqApiKeyFlow.value = true
        viewModelScope.launch {
            autoDetectGroqInternal(key, uiState.value.settings.groqModel.modelId, showBannerOnSuccess = true)
        }
    }

    fun removeApiKey() {
        geminiRepo.clearApiKey()
        lastAutoDetectedGeminiKey = null
        apiKeyInputFlow.value = ""
        hasApiKeyFlow.value = false
        geminiFromBuildConfigFlow.value = false
        apiStatusFlow.value = ApiConnectionStatus.UNCONFIGURED
        apiStatusMsgFlow.value = "Gemini API key removed"
        viewModelScope.launch {
            settingsRepo.updateSettings { it.copy(resolvedGeminiModelId = null) }
        }
        showBanner("Gemini API key removed from Keystore")
    }

    fun removeGroqApiKey() {
        geminiRepo.clearGroqApiKey()
        lastAutoDetectedGroqKey = null
        groqApiKeyInputFlow.value = ""
        hasGroqApiKeyFlow.value = false
        groqStatusFlow.value = ApiConnectionStatus.UNCONFIGURED
        groqStatusMsgFlow.value = "Groq API key removed"
        viewModelScope.launch {
            settingsRepo.updateSettings { it.copy(resolvedGroqModelId = null) }
        }
        showBanner("Groq API key removed from Keystore")
    }

    fun testGeminiConnection() {
        viewModelScope.launch {
            val raw = SecureKeyStorage.sanitizeApiKey(apiKeyInputFlow.value)
            if (SecureKeyStorage.detectProviderFromKey(raw) == AiProvider.GROQ) {
                groqApiKeyInputFlow.value = raw
                apiKeyInputFlow.value = geminiRepo.getRawApiKey()
                saveGroqApiKey()
                return@launch
            }
            val preferred = uiState.value.settings.resolvedGeminiModelId ?: uiState.value.settings.geminiModel.modelId
            autoDetectGeminiInternal(raw.ifBlank { null }, preferred, showBannerOnSuccess = true)
        }
    }

    fun testGroqConnection() {
        viewModelScope.launch {
            val raw = SecureKeyStorage.sanitizeApiKey(groqApiKeyInputFlow.value)
            if (SecureKeyStorage.detectProviderFromKey(raw) == AiProvider.GEMINI) {
                apiKeyInputFlow.value = raw
                groqApiKeyInputFlow.value = geminiRepo.getRawGroqApiKey()
                saveApiKey()
                return@launch
            }
            val preferred = uiState.value.settings.resolvedGroqModelId ?: uiState.value.settings.groqModel.modelId
            autoDetectGroqInternal(raw.ifBlank { null }, preferred, showBannerOnSuccess = true)
        }
    }

    fun autoFixAllAi(showUserBanner: Boolean = true) {
        autoDetectJob?.cancel()
        autoDetectJob = viewModelScope.launch {
            autoDetectBusyFlow.value = true
            try {
                // Re-check BuildConfig / encrypted keys and fix any swapped prefixes
                var gemKey = geminiRepo.getRawApiKey()
                var groqKey = geminiRepo.getRawGroqApiKey()
                if (SecureKeyStorage.detectProviderFromKey(gemKey) == AiProvider.GROQ && groqKey.isBlank()) {
                    geminiRepo.saveGroqApiKey(gemKey)
                    geminiRepo.clearApiKey()
                    groqKey = gemKey
                    gemKey = ""
                    apiKeyInputFlow.value = ""
                    groqApiKeyInputFlow.value = groqKey
                    hasApiKeyFlow.value = false
                    hasGroqApiKeyFlow.value = true
                } else if (SecureKeyStorage.detectProviderFromKey(groqKey) == AiProvider.GEMINI && gemKey.isBlank()) {
                    geminiRepo.saveApiKey(groqKey)
                    geminiRepo.clearGroqApiKey()
                    gemKey = groqKey
                    groqKey = ""
                    apiKeyInputFlow.value = gemKey
                    groqApiKeyInputFlow.value = ""
                    hasApiKeyFlow.value = true
                    hasGroqApiKeyFlow.value = false
                }

                geminiFromBuildConfigFlow.value = geminiRepo.isGeminiKeyFromBuildConfig()
                val cur = settingsRepo.getCurrentSettings()

                var fixedAny = false
                if (gemKey.isNotBlank()) {
                    fixedAny = autoDetectGeminiInternal(
                        overrideKey = null,
                        preferredModelId = cur.resolvedGeminiModelId ?: cur.geminiModel.modelId,
                        showBannerOnSuccess = false
                    ) || fixedAny
                }
                if (groqKey.isNotBlank()) {
                    fixedAny = autoDetectGroqInternal(
                        overrideKey = null,
                        preferredModelId = cur.resolvedGroqModelId ?: cur.groqModel.modelId,
                        showBannerOnSuccess = false
                    ) || fixedAny
                }

                if (showUserBanner) {
                    when {
                        fixedAny -> showBanner("Auto-detected keys & verified working AI models, Sir!")
                        gemKey.isBlank() && groqKey.isBlank() -> showBanner("Paste your Gemini (AIza…) or Groq (gsk_…) key to auto-configure.")
                        else -> showBanner("AI diagnostics finished. Check status above.")
                    }
                }
            } finally {
                autoDetectBusyFlow.value = false
            }
        }
    }

    private suspend fun autoDetectGeminiInternal(
        overrideKey: String?,
        preferredModelId: String?,
        showBannerOnSuccess: Boolean
    ): Boolean {
        apiStatusFlow.value = ApiConnectionStatus.TESTING
        apiStatusMsgFlow.value = "Auto-detecting working Gemini model…"
        val result = geminiRepo.autoDetectAndTestGemini(overrideKey, preferredModelId)
        return result.fold(
            onSuccess = { detected ->
                if (!overrideKey.isNullOrBlank()) {
                    geminiRepo.saveApiKey(overrideKey)
                    hasApiKeyFlow.value = true
                    apiKeyInputFlow.value = SecureKeyStorage.sanitizeApiKey(overrideKey)
                    geminiFromBuildConfigFlow.value = geminiRepo.isGeminiKeyFromBuildConfig()
                }
                val matchedOption = GeminiModelOption.entries.firstOrNull {
                    it.modelId.equals(detected.workingModelId, ignoreCase = true)
                }
                settingsRepo.updateSettings { cur ->
                    cur.copy(
                        geminiModel = matchedOption ?: cur.geminiModel,
                        resolvedGeminiModelId = detected.workingModelId
                    )
                }
                clearError()
                apiStatusFlow.value = ApiConnectionStatus.CONNECTED
                apiStatusMsgFlow.value = "Active Model: ${detected.workingModelId} • ${detected.testReply}"
                if (showBannerOnSuccess) {
                    showBanner("Gemini ready! Auto-selected model: ${detected.workingModelId}")
                }
                true
            },
            onFailure = { err ->
                apiStatusFlow.value = ApiConnectionStatus.ERROR
                apiStatusMsgFlow.value = err.message ?: "Gemini connection failed"
                if (showBannerOnSuccess) {
                    showBanner(apiStatusMsgFlow.value)
                }
                false
            }
        )
    }

    private suspend fun autoDetectGroqInternal(
        overrideKey: String?,
        preferredModelId: String?,
        showBannerOnSuccess: Boolean
    ): Boolean {
        groqStatusFlow.value = ApiConnectionStatus.TESTING
        groqStatusMsgFlow.value = "Auto-detecting working Groq model…"
        val result = geminiRepo.autoDetectAndTestGroq(overrideKey, preferredModelId)
        return result.fold(
            onSuccess = { detected ->
                if (!overrideKey.isNullOrBlank()) {
                    geminiRepo.saveGroqApiKey(overrideKey)
                    hasGroqApiKeyFlow.value = true
                    groqApiKeyInputFlow.value = SecureKeyStorage.sanitizeApiKey(overrideKey)
                }
                val matchedOption = GroqModelOption.entries.firstOrNull {
                    it.modelId.equals(detected.workingModelId, ignoreCase = true)
                }
                settingsRepo.updateSettings { cur ->
                    cur.copy(
                        groqModel = matchedOption ?: cur.groqModel,
                        resolvedGroqModelId = detected.workingModelId
                    )
                }
                clearError()
                groqStatusFlow.value = ApiConnectionStatus.CONNECTED
                groqStatusMsgFlow.value = "Active Model: ${detected.workingModelId} • ${detected.testReply}"
                if (showBannerOnSuccess) {
                    showBanner("Groq ready! Auto-selected model: ${detected.workingModelId}")
                }
                true
            },
            onFailure = { err ->
                groqStatusFlow.value = ApiConnectionStatus.ERROR
                groqStatusMsgFlow.value = err.message ?: "Groq connection failed"
                if (showBannerOnSuccess) {
                    showBanner(groqStatusMsgFlow.value)
                }
                false
            }
        )
    }

    fun setAiProvider(provider: AiProvider) {
        viewModelScope.launch { settingsRepo.updateSettings { it.copy(aiProvider = provider) } }
    }

    fun setGeminiModel(model: GeminiModelOption) {
        viewModelScope.launch {
            settingsRepo.updateSettings { it.copy(geminiModel = model, resolvedGeminiModelId = model.modelId) }
        }
    }

    fun setGroqModel(model: GroqModelOption) {
        viewModelScope.launch {
            settingsRepo.updateSettings { it.copy(groqModel = model, resolvedGroqModelId = model.modelId) }
        }
    }

    fun setAutoFixAiErrors(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.updateSettings { it.copy(autoFixAiErrors = enabled) } }
    }

    fun setStreamingEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.updateSettings { it.copy(streamingEnabled = enabled) } }
    }

    fun setConversationMemory(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.updateSettings { it.copy(conversationMemoryEnabled = enabled) } }
    }

    // --- Personality & Voice Settings ---
    fun setPersonalityMode(mode: PersonalityMode) {
        viewModelScope.launch {
            settingsRepo.updateSettings { cur ->
                if (cur.pairVoiceWithMode) {
                    val pairedVoice = when (mode) {
                        PersonalityMode.CRAZY -> VoiceProfile.FUTURISTIC_AI
                        PersonalityMode.NORMAL -> VoiceProfile.CLASSIC_JARVIS
                        PersonalityMode.INTERESTING -> VoiceProfile.MALE_NATURAL
                    }
                    cur.copy(
                        personalityMode = mode,
                        voiceProfile = pairedVoice,
                        speechPitch = pairedVoice.defaultPitch,
                        speechRate = pairedVoice.defaultRate
                    )
                } else {
                    cur.copy(personalityMode = mode)
                }
            }
            showBanner("${mode.title} activated, Sir.")
        }
    }

    fun cyclePersonalityMode() {
        val modes = PersonalityMode.entries
        val next = modes[(modes.indexOf(uiState.value.settings.personalityMode) + 1) % modes.size]
        setPersonalityMode(next)
    }

    fun setVoiceProfile(profile: VoiceProfile) {
        viewModelScope.launch {
            settingsRepo.updateSettings {
                it.copy(
                    voiceProfile = profile,
                    selectedVoiceName = null,
                    speechPitch = profile.defaultPitch,
                    speechRate = profile.defaultRate
                )
            }
        }
    }

    fun setSpecificTtsVoice(voiceName: String?) {
        viewModelScope.launch {
            settingsRepo.updateSettings { it.copy(selectedVoiceName = voiceName) }
        }
    }

    fun setVoiceResponseEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.updateSettings { it.copy(voiceResponseEnabled = enabled) } }
    }

    fun setPairVoiceWithMode(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.updateSettings { it.copy(pairVoiceWithMode = enabled) } }
    }

    fun setSpeechPitch(pitch: Float) {
        viewModelScope.launch { settingsRepo.updateSettings { it.copy(speechPitch = pitch) } }
    }

    fun setSpeechRate(rate: Float) {
        viewModelScope.launch { settingsRepo.updateSettings { it.copy(speechRate = rate) } }
    }

    fun toggleLanguage() {
        viewModelScope.launch {
            settingsRepo.updateSettings {
                val next = if (it.language == AssistantLanguage.ENGLISH) AssistantLanguage.HINDI else AssistantLanguage.ENGLISH
                it.copy(language = next)
            }
        }
    }

    // --- Wake Word & Background Service ---
    fun setWakeWordEnabled(enabled: Boolean) {
        viewModelScope.launch {
            if (enabled && !permissionManager.snapshot().microphoneGranted) {
                showBanner("Grant Microphone permission first to enable Wake-Word service")
                return@launch
            }
            settingsRepo.updateSettings { it.copy(wakeWordEnabled = enabled) }
            if (enabled) {
                JarvisForegroundService.start(app)
                showBanner("Silent background wake-word service started")
            } else {
                JarvisForegroundService.stop(app)
                showBanner("Background wake-word service stopped")
            }
        }
    }

    fun setSilentWakeWord(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepo.updateSettings { it.copy(silentWakeWord = enabled) }
            showBanner(if (enabled) "Silent wake-word mode active (beep-free)" else "Standard wake-word mode active")
        }
    }

    fun setAcceptGeminiAliasWake(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepo.updateSettings { it.copy(acceptGeminiAliasWake = enabled) }
            showBanner(
                if (enabled) "JARVIS will also respond to \"Hey Gemini\" & \"Smart JARVIS\""
                else "Using primary wake phrase only"
            )
        }
    }

    fun setHomeScreenOverlayEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepo.updateSettings { it.copy(homeScreenOverlayEnabled = enabled) }
            if (enabled && !permissionManager.isOverlayPermissionGranted()) {
                showBanner("Grant 'Display over other apps' so JARVIS pops up on your Home screen")
            }
            JarvisForegroundService.syncOverlay(app)
        }
    }

    fun setHomeScreenBottomBarPinned(enabled: Boolean) {
        viewModelScope.launch {
            if (enabled && !permissionManager.isOverlayPermissionGranted()) {
                showBanner("Grant 'Display over other apps' first to pin the Home screen bottom bar")
                openOverlaySettings()
                return@launch
            }
            settingsRepo.updateSettings { it.copy(homeScreenBottomBarPinned = enabled) }
            if (enabled && !WakeWordEventBus.serviceRunning.value && permissionManager.snapshot().microphoneGranted) {
                settingsRepo.updateSettings { it.copy(wakeWordEnabled = true) }
                JarvisForegroundService.start(app)
            } else {
                JarvisForegroundService.syncOverlay(app)
            }
        }
    }

    fun setWakeWordPhrase(phrase: String) {
        viewModelScope.launch { settingsRepo.updateSettings { it.copy(wakeWordPhrase = phrase) } }
    }

    fun setWakeWordSensitivity(sensitivity: WakeWordSensitivity) {
        viewModelScope.launch { settingsRepo.updateSettings { it.copy(wakeWordSensitivity = sensitivity) } }
    }

    fun setAutoReturnToListening(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.updateSettings { it.copy(autoReturnToListening = enabled) } }
    }

    fun setContinuousConversation(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.updateSettings { it.copy(continuousConversation = enabled) } }
    }

    fun setStartOnBoot(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.updateSettings { it.copy(startOnBoot = enabled) } }
    }

    // --- Incoming Call Voice Control ---
    fun setCallerAnnouncementEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepo.updateSettings { it.copy(callerAnnouncementEnabled = enabled) }
            showBanner(
                if (enabled) "Caller announcement enabled, Sir."
                else "Caller announcement disabled, Sir."
            )
        }
    }

    fun setAutoAnswerCallsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepo.updateSettings { it.copy(autoAnswerCallsEnabled = enabled) }
            showBanner(
                if (enabled) "Automatic call answering activated, Sir."
                else "Automatic call answering deactivated, Sir."
            )
        }
    }

    fun answerIncomingCall() = app.incomingCallCoordinator.answerCurrentCallManually()
    fun rejectIncomingCall() = app.incomingCallCoordinator.rejectCurrentCallManually()
    fun silenceIncomingCall() = app.incomingCallCoordinator.silenceCurrentCallManually()
    fun createCallScreeningRoleIntent() = permissionManager.createCallScreeningRoleIntent()

    // --- Automation, Display & Data ---
    fun setAutomationEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.updateSettings { it.copy(automationEnabled = enabled) } }
    }

    fun setConfirmSensitiveActions(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.updateSettings { it.copy(confirmSensitiveActions = enabled) } }
    }

    fun setHologramEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.updateSettings { it.copy(hologramEnabled = enabled) } }
    }

    fun setThemeColor(color: HudThemeColor) {
        viewModelScope.launch { settingsRepo.updateSettings { it.copy(themeColor = color) } }
    }

    fun setDynamicWaveforms(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.updateSettings { it.copy(dynamicWaveformsEnabled = enabled) } }
    }

    fun addCustomCommand(phrase: String, actionType: String, payload: String) {
        if (phrase.isBlank()) return
        viewModelScope.launch {
            dao.upsertCustomCommand(
                CustomCommandEntity(
                    id = UUID.randomUUID().toString(),
                    triggerPhrase = phrase.trim(),
                    actionType = actionType,
                    actionPayload = payload.trim()
                )
            )
            showBanner("Custom command \"$phrase\" saved")
        }
    }

    fun deleteCustomCommand(id: String) {
        viewModelScope.launch { dao.deleteCustomCommand(id) }
    }

    fun toggleNote(id: String, currentCompleted: Boolean) {
        viewModelScope.launch { dao.setNoteCompleted(id, !currentCompleted) }
    }

    fun deleteNote(id: String) {
        viewModelScope.launch { dao.deleteNote(id) }
    }

    fun deleteConversation(id: String) {
        viewModelScope.launch { dao.deleteConversation(id) }
    }

    fun clearAllStoredData() {
        viewModelScope.launch {
            activeTurnFlow.value = null
            dao.clearConversations()
            dao.clearNotes()
            showBanner("Conversation history & notes cleared")
        }
    }

    fun resetSettingsToDefaults() {
        viewModelScope.launch {
            JarvisForegroundService.stop(app)
            settingsRepo.resetToDefaults()
            showBanner("JARVIS parameters restored to factory defaults")
        }
    }

    fun openAccessibilitySettings() = permissionManager.openAccessibilitySettings()
    fun openNotificationListenerSettings() = permissionManager.openNotificationListenerSettings()
    fun openDndSettings() = permissionManager.openDndPolicySettings()
    fun openOverlaySettings() = permissionManager.openOverlaySettings()
    fun openDefaultAssistantSettings() = permissionManager.openDefaultAssistantSettings()
    fun openBatteryOptimizationSettings() = permissionManager.openBatteryOptimizationSettings()
    fun openAppDetailsSettings() = permissionManager.openAppDetailsSettings()

    private suspend fun encodeImageToBase64(uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            app.contentResolver.openInputStream(uri)?.use { stream ->
                val bmp = BitmapFactory.decodeStream(stream) ?: return@use null
                val maxDim = 1024f
                val scale = minOf(maxDim / bmp.width, maxDim / bmp.height, 1f)
                val scaled = if (scale < 1f) {
                    Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt(), (bmp.height * scale).toInt(), true)
                } else bmp
                val baos = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, 82, baos)
                Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
            }
        }.getOrNull()
    }

    override fun onCleared() {
        super.onCleared()
        speechManager.release()
        ttsManager.release()
    }

    private fun ConversationEntity.toDomain(): ConversationTurn = ConversationTurn(
        id = id,
        userText = userText,
        jarvisReply = jarvisReply,
        timestampMillis = timestampMillis,
        language = runCatching { AssistantLanguage.valueOf(languageCode) }.getOrDefault(AssistantLanguage.ENGLISH),
        personalityMode = runCatching { PersonalityMode.valueOf(personalityName) }.getOrDefault(PersonalityMode.NORMAL),
        category = runCatching { CommandCategory.valueOf(categoryName) }.getOrDefault(CommandCategory.VOICE),
        pendingAction = if (!actionTitle.isNullOrBlank()) {
            JarvisAction.DeviceDiagnostics(title = actionTitle, subtitle = actionSubtitle.orEmpty())
        } else null,
        actionStatus = runCatching { ActionStatus.valueOf(actionStatusName) }.getOrDefault(ActionStatus.EXECUTED),
        hasAttachedImage = hasAttachedImage
    )

    private fun ConversationTurn.toEntity(): ConversationEntity = ConversationEntity(
        id = id,
        userText = userText,
        jarvisReply = jarvisReply,
        timestampMillis = timestampMillis,
        languageCode = language.name,
        personalityName = personalityMode.name,
        categoryName = category.name,
        actionTitle = pendingAction?.title,
        actionSubtitle = pendingAction?.subtitle,
        actionStatusName = actionStatus.name,
        hasAttachedImage = hasAttachedImage
    )

    private data class VoiceRuntime(
        val thinking: Boolean,
        val err: Boolean,
        val listening: Boolean,
        val speaking: Boolean,
        val rms: Float
    )

    private data class GeminiMeta(
        val hasKey: Boolean,
        val keyInput: String,
        val status: ApiConnectionStatus,
        val msg: String,
        val fromSecrets: Boolean
    )

    private data class GroqMeta(
        val hasKey: Boolean,
        val keyInput: String,
        val status: ApiConnectionStatus,
        val msg: String,
        val autoDetectBusy: Boolean
    )

    private data class ApiAndVoiceMeta(
        val gemini: GeminiMeta,
        val groq: GroqMeta,
        val voices: List<TtsVoiceInfo>
    )

    private data class UiInputs(
        val input: String,
        val imageUri: Uri?,
        val hQuery: String,
        val category: CommandCategory,
        val banner: String?
    )

    private data class DbSnapshot(
        val conversations: List<ConversationTurn>,
        val notes: List<NoteItem>,
        val customCommands: List<CustomVoiceCommand>
    )

    private data class ServiceMisc(
        val fgsRunning: Boolean,
        val fgsStatus: String,
        val partial: String,
        val vol: Int,
        val errMsg: String?
    )

    private data class TurnsAndDevice(
        val activeTurn: ConversationTurn?,
        val streamingTurn: ConversationTurn?,
        val confirmTurn: ConversationTurn?,
        val telemetry: DeviceTelemetry,
        val perms: PermissionStatusSnapshot,
        val showBottomWakeBar: Boolean,
        val incomingCallState: IncomingCallUiState?
    )
}
