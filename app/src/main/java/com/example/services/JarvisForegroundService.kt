package com.example.services

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.telephony.PhoneStateListener
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.JarvisApplication
import com.example.MainActivity
import com.example.R
import com.example.ai.GeminiExecutionUpdate
import com.example.data.ConversationEntity
import com.example.model.ActionStatus
import com.example.model.AssistantState
import com.example.model.CommandCategory
import com.example.model.ConversationTurn
import com.example.model.JarvisAction
import com.example.model.JarvisSettings
import com.example.ui.overlay.JarvisAssistActivity
import com.example.ui.overlay.OverlaySheetState
import com.example.voice.SoundEffectsManager
import com.example.voice.SpeechRecognitionManager
import com.example.voice.TextToSpeechManager
import com.example.voice.WakeWordManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID

object WakeWordEventBus {
    private val _serviceRunning = MutableStateFlow(false)
    val serviceRunning: StateFlow<Boolean> = _serviceRunning.asStateFlow()

    private val _serviceStatus = MutableStateFlow("Inactive")
    val serviceStatus: StateFlow<String> = _serviceStatus.asStateFlow()

    private val _isAppInForeground = MutableStateFlow(false)
    val isAppInForeground: StateFlow<Boolean> = _isAppInForeground.asStateFlow()

    private val _liveRmsLevel = MutableStateFlow(0f)
    val liveRmsLevel: StateFlow<Float> = _liveRmsLevel.asStateFlow()

    private val _overlayState = MutableStateFlow(OverlaySheetState())
    val overlayState: StateFlow<OverlaySheetState> = _overlayState.asStateFlow()

    private val _wakeWordEvents = MutableSharedFlow<String?>(extraBufferCapacity = 4)
    val wakeWordEvents: SharedFlow<String?> = _wakeWordEvents.asSharedFlow()

    private val _pauseRequests = MutableSharedFlow<Boolean>(extraBufferCapacity = 4)
    val pauseRequests: SharedFlow<Boolean> = _pauseRequests.asSharedFlow()

    fun setRunning(running: Boolean, status: String) {
        _serviceRunning.value = running
        _serviceStatus.value = status
    }

    fun setAppInForeground(inForeground: Boolean) {
        _isAppInForeground.value = inForeground
    }

    fun updateLiveRms(rms: Float) {
        _liveRmsLevel.value = rms
    }

    fun updateOverlayState(transform: (OverlaySheetState) -> OverlaySheetState) {
        _overlayState.value = transform(_overlayState.value)
    }

    fun emitWakeDetected(trailingCommand: String?) {
        _wakeWordEvents.tryEmit(trailingCommand)
    }

    fun requestPause(pause: Boolean) {
        _pauseRequests.tryEmit(pause)
    }
}

class JarvisForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var app: JarvisApplication
    private lateinit var wakeWordManager: WakeWordManager
    private lateinit var soundEffects: SoundEffectsManager
    private lateinit var speechManager: SpeechRecognitionManager
    private lateinit var ttsManager: TextToSpeechManager
    private lateinit var overlayController: JarvisOverlayController

    private var activeOverlayTurnId: String? = null
    private var activeOverlayAction: JarvisAction? = null
    private var overlayQueryJob: Job? = null
    private var telephonyCallback: Any? = null
    @Suppress("DEPRECATION")
    private var legacyPhoneListener: PhoneStateListener? = null

    override fun onCreate() {
        super.onCreate()
        app = application as JarvisApplication
        createNotificationChannel()
        registerTelephonyMonitor()
        soundEffects = SoundEffectsManager()
        speechManager = SpeechRecognitionManager(applicationContext)
        ttsManager = TextToSpeechManager(applicationContext)

        overlayController = JarvisOverlayController(
            context = applicationContext,
            stateFlow = WakeWordEventBus.overlayState,
            onSubmitText = { text -> processOverlayPrompt(text) },
            onMicClick = { toggleOverlayListening() },
            onStopSpeaking = {
                ttsManager.stop()
                WakeWordEventBus.updateOverlayState { it.copy(assistantState = AssistantState.IDLE) }
            },
            onReplayVoice = {
                val reply = WakeWordEventBus.overlayState.value.jarvisReply
                if (reply.isNotBlank()) {
                    serviceScope.launch {
                        val s = app.settingsRepository.getCurrentSettings()
                        speakInOverlay(reply, s)
                    }
                }
            },
            onRunPendingAction = { executePendingOverlayAction() },
            onCancelPendingAction = { cancelPendingOverlayAction() },
            onExpandPinnedBar = { expandOverlayFromPinnedBar() },
            onCycleVoiceProfile = { cycleOverlayVoiceProfile() },
            onDismissSheet = { dismissOverlaySheet() }
        )

        wakeWordManager = WakeWordManager(
            context = applicationContext,
            onWakeWordDetected = { trailing ->
                handleWakeWordTriggered(trailing)
            },
            onStatusChanged = { status ->
                WakeWordEventBus.setRunning(true, status)
                updateNotification(status)
            },
            onRmsUpdate = { rms ->
                WakeWordEventBus.updateLiveRms(rms)
                if (WakeWordEventBus.overlayState.value.showPinnedBar && !WakeWordEventBus.overlayState.value.isVisible) {
                    WakeWordEventBus.updateOverlayState { it.copy(rmsLevel = rms) }
                }
            }
        )

        // Observe settings to dynamically adjust wake-word & pinned home-screen bottom bar
        serviceScope.launch {
            app.settingsRepository.settingsFlow.collect { settings ->
                wakeWordManager.updateConfig(
                    phrase = settings.wakeWordPhrase,
                    sensitivityLevel = settings.wakeWordSensitivity,
                    silent = settings.silentWakeWord,
                    geminiAlias = settings.acceptGeminiAliasWake
                )
                syncOverlayControllerWithState(settings)
            }
        }

        // Observe app foreground state so pinned handle hides inside MainActivity and shows on Home Screen
        serviceScope.launch {
            WakeWordEventBus.isAppInForeground.collect { inForeground ->
                val settings = app.settingsRepository.getCurrentSettings()
                if (inForeground && WakeWordEventBus.overlayState.value.isVisible) {
                    dismissOverlaySheet()
                } else {
                    syncOverlayControllerWithState(settings)
                }
            }
        }

        // Observe overlay state changes (e.g., sheet visible/dismissed)
        serviceScope.launch {
            WakeWordEventBus.overlayState.collect { st ->
                overlayController.syncVisibility(
                    showExpanded = st.isVisible,
                    showPinnedBar = st.showPinnedBar && !st.isVisible && !WakeWordEventBus.isAppInForeground.value
                )
            }
        }

        // Observe SpeechManager partial text & RMS for live Gemini-style overlay waveform
        serviceScope.launch {
            speechManager.rmsLevel.collect { rms ->
                if (WakeWordEventBus.overlayState.value.isVisible) {
                    WakeWordEventBus.updateOverlayState { it.copy(rmsLevel = rms) }
                }
            }
        }
        serviceScope.launch {
            speechManager.partialText.collect { partial ->
                if (WakeWordEventBus.overlayState.value.isVisible && partial.isNotBlank()) {
                    WakeWordEventBus.updateOverlayState { it.copy(partialTranscript = partial) }
                }
            }
        }

        serviceScope.launch {
            WakeWordEventBus.pauseRequests.collect { pause ->
                if (pause) wakeWordManager.pauseForActiveCommand()
                else wakeWordManager.resumeAfterCommand()
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopSelfCleanly()
                return START_NOT_STICKY
            }
            ACTION_SYNC_OVERLAY -> {
                serviceScope.launch {
                    val s = app.settingsRepository.getCurrentSettings()
                    syncOverlayControllerWithState(s)
                }
                return START_STICKY
            }
        }

        val hasMicPerm = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasMicPerm) {
            WakeWordEventBus.setRunning(false, "Microphone permission required")
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = buildNotification("Silent wake-word monitoring active")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                } else {
                    0
                }
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        serviceScope.launch {
            val settings = app.settingsRepository.getCurrentSettings()
            WakeWordEventBus.setRunning(true, "Silent listening for \"${settings.wakeWordPhrase}\"")
            wakeWordManager.start(
                phrase = settings.wakeWordPhrase,
                sensitivityLevel = settings.wakeWordSensitivity,
                silent = settings.silentWakeWord,
                geminiAlias = settings.acceptGeminiAliasWake
            )
            syncOverlayControllerWithState(settings)
        }

        return START_STICKY
    }

    private fun handleWakeWordTriggered(trailingCommand: String?) {
        // Play subtle activation chime once when wake word triggers
        soundEffects.playSubtleActivationTone()

        // If user is already inside JARVIS MainActivity, expand/activate the in-app mic UI directly
        if (WakeWordEventBus.isAppInForeground.value) {
            WakeWordEventBus.emitWakeDetected(trailingCommand)
            return
        }

        // Otherwise, show Gemini-style Home-Screen Bottom Sheet Overlay if granted
        serviceScope.launch {
            val settings = app.settingsRepository.getCurrentSettings()
            if (settings.homeScreenOverlayEnabled && overlayController.canDrawOverlays()) {
                WakeWordEventBus.updateOverlayState {
                    OverlaySheetState(
                        isVisible = true,
                        showPinnedBar = settings.homeScreenBottomBarPinned,
                        assistantState = if (trailingCommand.isNullOrBlank()) AssistantState.LISTENING else AssistantState.THINKING,
                        wakePhrase = settings.wakeWordPhrase,
                        silentMode = settings.silentWakeWord,
                        partialTranscript = trailingCommand.orEmpty(),
                        themeColor = settings.themeColor,
                        personalityMode = settings.personalityMode,
                        voiceProfile = settings.voiceProfile
                    )
                }
                if (!trailingCommand.isNullOrBlank()) {
                    processOverlayPrompt(trailingCommand)
                } else {
                    startOverlayVoiceCapture(settings)
                }
            } else {
                // Fallback to translucent Assist Bottom Sheet Activity
                val assistIntent = Intent(this@JarvisForegroundService, JarvisAssistActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    if (!trailingCommand.isNullOrBlank()) {
                        putExtra(JarvisAssistActivity.EXTRA_TRAILING_COMMAND, trailingCommand)
                    }
                }
                runCatching { startActivity(assistIntent) }
            }
        }
    }

    private fun expandOverlayFromPinnedBar() {
        serviceScope.launch {
            val settings = app.settingsRepository.getCurrentSettings()
            wakeWordManager.pauseForActiveCommand()
            soundEffects.playSubtleActivationTone()
            WakeWordEventBus.updateOverlayState {
                it.copy(
                    isVisible = true,
                    assistantState = AssistantState.LISTENING,
                    wakePhrase = settings.wakeWordPhrase,
                    themeColor = settings.themeColor,
                    personalityMode = settings.personalityMode,
                    voiceProfile = settings.voiceProfile,
                    partialTranscript = ""
                )
            }
            startOverlayVoiceCapture(settings)
        }
    }

    private fun toggleOverlayListening() {
        serviceScope.launch {
            val settings = app.settingsRepository.getCurrentSettings()
            if (ttsManager.isSpeaking.value) {
                ttsManager.stop()
            }
            if (speechManager.isListening.value) {
                speechManager.stopListening()
                WakeWordEventBus.updateOverlayState {
                    it.copy(assistantState = AssistantState.IDLE, rmsLevel = 0f)
                }
                resumeWakeWordIfConfigured(settings)
            } else {
                wakeWordManager.pauseForActiveCommand()
                soundEffects.playMicActivateSound()
                startOverlayVoiceCapture(settings)
            }
        }
    }

    private fun startOverlayVoiceCapture(settings: JarvisSettings) {
        WakeWordEventBus.updateOverlayState {
            it.copy(
                isVisible = true,
                assistantState = AssistantState.LISTENING,
                partialTranscript = "",
                statusHint = "Listening, Sir…"
            )
        }

        speechManager.startListening(
            language = settings.language,
            suppressSystemBeeps = true,
            onResult = { transcript ->
                val lower = transcript.lowercase(Locale.ROOT).trim()
                if (lower == "stop speaking" || lower == "be quiet" || lower == "dismiss" || lower == "close") {
                    ttsManager.stop()
                    dismissOverlaySheet()
                } else {
                    processOverlayPrompt(transcript)
                }
            },
            onError = { _ -> },
            onErrorCode = { code, errMsg ->
                if (!SpeechRecognitionManager.isSilentTimeoutOrNoMatch(code)) {
                    soundEffects.playErrorPulse()
                }
                WakeWordEventBus.updateOverlayState {
                    it.copy(
                        assistantState = AssistantState.ERROR,
                        statusHint = errMsg,
                        rmsLevel = 0f
                    )
                }
                resumeWakeWordIfConfigured(settings)
            }
        )
    }

    private fun processOverlayPrompt(prompt: String) {
        val trimmed = prompt.trim()
        if (trimmed.isEmpty()) return

        overlayQueryJob?.cancel()
        overlayQueryJob = serviceScope.launch {
            val settings = app.settingsRepository.getCurrentSettings()
            val telemetry = app.deviceController.readTelemetry()
            val dao = app.database.conversationDao()
            val recentHistory = dao.observeConversations().first().take(8).map { entity ->
                ConversationTurn(
                    id = entity.id,
                    userText = entity.userText,
                    jarvisReply = entity.jarvisReply,
                    timestampMillis = entity.timestampMillis
                )
            }
            val customCommands = dao.observeCustomCommands().first().map {
                com.example.model.CustomVoiceCommand(it.id, it.triggerPhrase, it.actionType, it.actionPayload)
            }

            val turnId = UUID.randomUUID().toString()
            activeOverlayTurnId = turnId
            activeOverlayAction = null

            WakeWordEventBus.updateOverlayState {
                it.copy(
                    isVisible = true,
                    assistantState = AssistantState.THINKING,
                    userQuery = trimmed,
                    jarvisReply = "",
                    partialTranscript = "",
                    pendingAction = null,
                    statusHint = null
                )
            }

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
                        WakeWordEventBus.updateOverlayState {
                            it.copy(
                                assistantState = AssistantState.THINKING,
                                jarvisReply = update.accumulatedText
                            )
                        }
                    }
                    is GeminiExecutionUpdate.Completed -> {
                        val parsed = update.parsed
                        val action = parsed.action
                        activeOverlayAction = action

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
                                val execResult = app.commandExecutor.execute(action)
                                actionStatus = if (execResult.isSuccess) ActionStatus.EXECUTED else ActionStatus.PENDING
                                if (execResult.isSuccess) soundEffects.playActionConfirmSound()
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

                        WakeWordEventBus.updateOverlayState {
                            it.copy(
                                assistantState = if (effectiveSettings.voiceResponseEnabled) AssistantState.SPEAKING else AssistantState.IDLE,
                                jarvisReply = parsed.spokenAndDisplayText,
                                pendingAction = action,
                                actionStatus = actionStatus,
                                voiceProfile = effectiveSettings.voiceProfile,
                                personalityMode = effectiveSettings.personalityMode
                            )
                        }

                        if (effectiveSettings.voiceResponseEnabled) {
                            speakInOverlay(parsed.spokenAndDisplayText, effectiveSettings) {
                                WakeWordEventBus.updateOverlayState { st ->
                                    if (st.assistantState == AssistantState.SPEAKING) st.copy(assistantState = AssistantState.IDLE) else st
                                }
                                resumeWakeWordIfConfigured(effectiveSettings)
                            }
                        } else {
                            resumeWakeWordIfConfigured(effectiveSettings)
                        }
                    }
                    is GeminiExecutionUpdate.Failed -> {
                        soundEffects.playErrorPulse()
                        WakeWordEventBus.updateOverlayState {
                            it.copy(
                                assistantState = AssistantState.ERROR,
                                statusHint = update.errorMessage
                            )
                        }
                        resumeWakeWordIfConfigured(settings)
                    }
                }
            }
        }
    }

    private fun speakInOverlay(
        text: String,
        settings: JarvisSettings,
        onComplete: suspend () -> Unit = {}
    ) {
        WakeWordEventBus.updateOverlayState { it.copy(assistantState = AssistantState.SPEAKING) }
        ttsManager.speak(
            text = text,
            language = settings.language,
            profile = settings.voiceProfile,
            customVoiceName = settings.selectedVoiceName,
            pitch = settings.speechPitch,
            rate = settings.speechRate,
            onComplete = {
                serviceScope.launch {
                    WakeWordEventBus.updateOverlayState { st ->
                        if (st.assistantState == AssistantState.SPEAKING) st.copy(assistantState = AssistantState.IDLE) else st
                    }
                    onComplete()
                }
            }
        )
    }

    private fun executePendingOverlayAction() {
        val action = activeOverlayAction ?: return
        val turnId = activeOverlayTurnId
        serviceScope.launch {
            app.commandExecutor.execute(action).onSuccess { msg ->
                soundEffects.playActionConfirmSound()
                if (turnId != null) {
                    app.database.conversationDao().updateActionStatus(turnId, ActionStatus.EXECUTED.name)
                }
                WakeWordEventBus.updateOverlayState {
                    it.copy(actionStatus = ActionStatus.EXECUTED, statusHint = msg)
                }
            }.onFailure { err ->
                soundEffects.playErrorPulse()
                WakeWordEventBus.updateOverlayState {
                    it.copy(statusHint = err.message ?: "Action failed")
                }
            }
        }
    }

    private fun cancelPendingOverlayAction() {
        val turnId = activeOverlayTurnId
        serviceScope.launch {
            if (turnId != null) {
                app.database.conversationDao().updateActionStatus(turnId, ActionStatus.CANCELLED.name)
            }
            WakeWordEventBus.updateOverlayState {
                it.copy(actionStatus = ActionStatus.CANCELLED, statusHint = "Cancelled, Sir.")
            }
        }
    }

    private fun cycleOverlayVoiceProfile() {
        serviceScope.launch {
            val current = app.settingsRepository.getCurrentSettings()
            val next = when (current.voiceProfile) {
                com.example.model.VoiceProfile.CLASSIC_JARVIS -> com.example.model.VoiceProfile.MALE_NATURAL
                com.example.model.VoiceProfile.MALE_NATURAL -> com.example.model.VoiceProfile.FEMALE_NATURAL
                else -> com.example.model.VoiceProfile.CLASSIC_JARVIS
            }
            app.settingsRepository.updateSettings {
                it.copy(
                    voiceProfile = next,
                    selectedVoiceName = null,
                    speechPitch = next.defaultPitch,
                    speechRate = next.defaultRate
                )
            }
            WakeWordEventBus.updateOverlayState {
                it.copy(
                    voiceProfile = next,
                    statusHint = "Switched voice to ${next.label}, Sir."
                )
            }
        }
    }

    private fun dismissOverlaySheet() {
        overlayQueryJob?.cancel()
        speechManager.stopListening()
        ttsManager.stop()
        serviceScope.launch {
            val settings = app.settingsRepository.getCurrentSettings()
            WakeWordEventBus.updateOverlayState {
                it.copy(
                    isVisible = false,
                    assistantState = AssistantState.IDLE,
                    rmsLevel = 0f,
                    partialTranscript = ""
                )
            }
            resumeWakeWordIfConfigured(settings)
        }
    }

    private fun resumeWakeWordIfConfigured(settings: JarvisSettings) {
        if (settings.wakeWordEnabled && settings.autoReturnToListening) {
            wakeWordManager.resumeAfterCommand()
        }
    }

    private fun syncOverlayControllerWithState(settings: JarvisSettings) {
        val showPinned = settings.homeScreenBottomBarPinned &&
            overlayController.canDrawOverlays() &&
            !WakeWordEventBus.isAppInForeground.value
        WakeWordEventBus.updateOverlayState {
            it.copy(
                showPinnedBar = showPinned,
                wakePhrase = settings.wakeWordPhrase,
                silentMode = settings.silentWakeWord,
                themeColor = settings.themeColor,
                personalityMode = settings.personalityMode,
                voiceProfile = settings.voiceProfile
            )
        }
    }

    private fun stopSelfCleanly() {
        overlayQueryJob?.cancel()
        speechManager.stopListening()
        ttsManager.stop()
        wakeWordManager.stop()
        overlayController.destroy()
        WakeWordEventBus.updateOverlayState { OverlaySheetState() }
        WakeWordEventBus.setRunning(false, "Stopped by user")
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        unregisterTelephonyMonitor()
        overlayQueryJob?.cancel()
        speechManager.release()
        ttsManager.release()
        wakeWordManager.release()
        overlayController.destroy()
        WakeWordEventBus.updateOverlayState { OverlaySheetState() }
        WakeWordEventBus.setRunning(false, "Inactive")
        serviceScope.cancel()
        super.onDestroy()
    }

    @Suppress("DEPRECATION")
    private fun registerTelephonyMonitor() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) {
            return
        }
        val tm = getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val cb = object : TelephonyCallback(), TelephonyCallback.CallStateListener {
                    override fun onCallStateChanged(state: Int) {
                        handleTelephonyStateChange(state, null)
                    }
                }
                tm.registerTelephonyCallback(mainExecutor, cb)
                telephonyCallback = cb
            } else {
                val listener = object : PhoneStateListener() {
                    @Deprecated("Deprecated in Java")
                    override fun onCallStateChanged(state: Int, phoneNumber: String?) {
                        handleTelephonyStateChange(state, phoneNumber)
                    }
                }
                tm.listen(listener, PhoneStateListener.LISTEN_CALL_STATE)
                legacyPhoneListener = listener
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun unregisterTelephonyMonitor() {
        val tm = getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (telephonyCallback as? TelephonyCallback)?.let { tm.unregisterTelephonyCallback(it) }
                telephonyCallback = null
            }
            legacyPhoneListener?.let { tm.listen(it, PhoneStateListener.LISTEN_NONE) }
            legacyPhoneListener = null
        }
    }

    private fun handleTelephonyStateChange(state: Int, phoneNumber: String?) {
        when (state) {
            TelephonyManager.CALL_STATE_RINGING -> {
                app.incomingCallCoordinator.onCallRingingDetected(
                    source = "telephony_service",
                    rawPhoneNumber = phoneNumber,
                    fallbackDisplayName = null
                )
            }
            TelephonyManager.CALL_STATE_OFFHOOK -> {
                app.incomingCallCoordinator.onCallOffHookOrAnsweredExternally()
            }
            TelephonyManager.CALL_STATE_IDLE -> {
                app.incomingCallCoordinator.onCallEndedOrIdle()
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.fgs_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.fgs_channel_desc)
                setShowBadge(false)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }
    }

    private fun updateNotification(statusText: String) {
        val nm = getSystemService(NotificationManager::class.java)
        nm.notify(NOTIFICATION_ID, buildNotification(statusText))
    }

    private fun buildNotification(statusText: String): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, JarvisForegroundService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("JARVIS Voice Engine Active")
            .setContentText(statusText)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setOngoing(true)
            .setContentIntent(openAppIntent)
            .addAction(0, "Stop Listening", stopIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "jarvis_wakeword_channel"
        private const val NOTIFICATION_ID = 4201
        const val ACTION_STOP = "com.example.jarvis.ACTION_STOP_FGS"
        const val ACTION_SYNC_OVERLAY = "com.example.jarvis.ACTION_SYNC_OVERLAY"

        fun start(context: Context) {
            val intent = Intent(context, JarvisForegroundService::class.java)
            ContextCompat.startForegroundService(context, intent)
        }

        fun syncOverlay(context: Context) {
            if (!WakeWordEventBus.serviceRunning.value) return
            val intent = Intent(context, JarvisForegroundService::class.java).apply {
                action = ACTION_SYNC_OVERLAY
            }
            runCatching { context.startService(intent) }
        }

        fun stop(context: Context) {
            val intent = Intent(context, JarvisForegroundService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.startService(intent) }
        }
    }
}
