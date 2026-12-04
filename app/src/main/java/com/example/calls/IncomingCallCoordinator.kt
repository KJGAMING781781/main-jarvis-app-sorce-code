package com.example.calls

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.example.data.SettingsRepository
import com.example.model.JarvisSettings
import com.example.services.JarvisNotificationListener
import com.example.services.WakeWordEventBus
import com.example.voice.SpeechRecognitionManager
import com.example.voice.TextToSpeechManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class IncomingCallPhase {
    RINGING_ANNOUNCING,
    RINGING_LISTENING,
    RINGING_SILENCED,
    ACTION_EXECUTED
}

data class IncomingCallUiState(
    val callerLabel: String,
    val phoneNumber: String?,
    val spokenAnnouncement: String,
    val lastCommandTranscript: String = "",
    val phase: IncomingCallPhase = IncomingCallPhase.RINGING_ANNOUNCING,
    val isListeningForCommand: Boolean = false
)

/**
 * Coordinates the full Incoming Call Voice Control lifecycle:
 * 1. Deduplicates simultaneous triggers from BroadcastReceiver, CallScreeningService, TelephonyCallback, and NotificationListener.
 * 2. Resolves caller name from real phone contacts (or speaks "an unknown number").
 * 3. Ducks ringtone cleanly and speaks exact dialogue:
 *    "Sir, you have a call from [Caller Name]. Do you want to receive the call?"
 * 4. Listens for voice commands ("Receive the call", "Answer the call", "Yes", "Reject the call", "Decline the call", "No", "Wait", "Silence the call", "Who is calling?").
 * 5. Executes real call action FIRST, then immediately speaks exact confirmation dialogue:
 *    - "The call has been answered, sir."
 *    - "The call has been rejected, sir."
 * 6. Restores audio & wake-word monitoring immediately when the call ends or is handled.
 */
class IncomingCallCoordinator(
    private val context: Context,
    private val settingsRepository: SettingsRepository
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val callController = CallController(context.applicationContext)
    private val ttsManager = TextToSpeechManager(context.applicationContext)
    private val speechManager = SpeechRecognitionManager(context.applicationContext)

    private val _activeCallState = MutableStateFlow<IncomingCallUiState?>(null)
    val activeCallState: StateFlow<IncomingCallUiState?> = _activeCallState.asStateFlow()

    private var isRingingActive = false
    private var currentCallSessionId = 0L
    private var currentCallerLabel = "an unknown number"
    private var currentRawNumber: String? = null
    private var hasAskedClarification = false
    private var handledByJarvisAction = false

    private var announceJob: Job? = null
    private var listenRetryJob: Job? = null

    fun onCallRingingDetected(
        source: String,
        rawPhoneNumber: String?,
        fallbackDisplayName: String?
    ) {
        scope.launch {
            val cleanNumber = rawPhoneNumber?.trim()?.takeIf { it.isNotEmpty() }
            val resolvedContact = if (!cleanNumber.isNullOrEmpty()) {
                ContactLookupHelper.lookupContactName(context, cleanNumber)
            } else {
                null
            }
            val candidateName = resolvedContact
                ?: fallbackDisplayName?.trim()?.takeIf {
                    it.isNotEmpty() && !ContactLookupHelper.isHiddenOrUnknownNumber(it)
                }

            val resolvedLabel = candidateName ?: "an unknown number"

            if (isRingingActive) {
                // Already handling this ringing call: enrich caller label if a later callback had better Caller ID
                // before speech starts, without restarting or duplicating announcement.
                if (currentCallerLabel == "an unknown number" && resolvedLabel != "an unknown number") {
                    currentCallerLabel = resolvedLabel
                    if (!cleanNumber.isNullOrEmpty()) currentRawNumber = cleanNumber
                    _activeCallState.value = _activeCallState.value?.copy(
                        callerLabel = resolvedLabel,
                        phoneNumber = currentRawNumber ?: cleanNumber,
                        spokenAnnouncement = ContactLookupHelper.buildIncomingCallAnnouncement(resolvedLabel)
                    )
                }
                return@launch
            }

            val settings = settingsRepository.getCurrentSettings()
            if (!settings.callerAnnouncementEnabled && !settings.autoAnswerCallsEnabled) {
                return@launch
            }

            isRingingActive = true
            handledByJarvisAction = false
            hasAskedClarification = false
            currentCallSessionId = System.currentTimeMillis()
            val sessionId = currentCallSessionId
            currentRawNumber = cleanNumber
            currentCallerLabel = resolvedLabel

            // Pause wake-word engine cleanly so microphone is freed for call command capture
            if (WakeWordEventBus.serviceRunning.value) {
                WakeWordEventBus.requestPause(true)
            }

            // Brief coalesce window (180ms) so CallScreeningService / NotificationListener can enrich caller name
            // before speaking the first word, preventing double announcements or missing names on OEM phones.
            announceJob?.cancel()
            announceJob = scope.launch {
                delay(180L)
                if (!isRingingActive || currentCallSessionId != sessionId) return@launch

                val announcement = ContactLookupHelper.buildIncomingCallAnnouncement(currentCallerLabel)
                _activeCallState.value = IncomingCallUiState(
                    callerLabel = currentCallerLabel,
                    phoneNumber = currentRawNumber,
                    spokenAnnouncement = announcement,
                    phase = IncomingCallPhase.RINGING_ANNOUNCING,
                    isListeningForCommand = false
                )

                callController.prepareAudioForAnnouncement()

                if (settings.autoAnswerCallsEnabled) {
                    val intro = if (currentCallerLabel == "an unknown number") {
                        "Sir, you have a call from an unknown number."
                    } else {
                        "Sir, you have a call from $currentCallerLabel."
                    }
                    speakWithSettings(intro, settings) {
                        if (!isRingingActive || currentCallSessionId != sessionId) return@speakWithSettings
                        executeAnswerFlow(settings, sessionId)
                    }
                } else if (settings.callerAnnouncementEnabled) {
                    speakAndListenForCommand(announcement, settings, sessionId)
                }
            }
        }
    }

    fun answerCurrentCallManually() {
        scope.launch {
            if (!isRingingActive) return@launch
            val settings = settingsRepository.getCurrentSettings()
            executeAnswerFlow(settings, currentCallSessionId)
        }
    }

    fun rejectCurrentCallManually() {
        scope.launch {
            if (!isRingingActive) return@launch
            val settings = settingsRepository.getCurrentSettings()
            executeRejectFlow(settings, currentCallSessionId)
        }
    }

    fun silenceCurrentCallManually() {
        scope.launch {
            if (!isRingingActive) return@launch
            callController.silenceCall()
            _activeCallState.value = _activeCallState.value?.copy(
                phase = IncomingCallPhase.RINGING_SILENCED
            )
        }
    }

    fun onCallOffHookOrAnsweredExternally() {
        scope.launch {
            if (!isRingingActive && _activeCallState.value == null) return@launch
            cleanupRingingCapture(cancelTts = !handledByJarvisAction)
        }
    }

    fun onCallEndedOrIdle() {
        scope.launch {
            if (!isRingingActive && _activeCallState.value == null) return@launch
            cleanupRingingCapture(cancelTts = !handledByJarvisAction)
        }
    }

    private fun speakAndListenForCommand(
        dialogue: String,
        settings: JarvisSettings,
        sessionId: Long
    ) {
        if (!isRingingActive || currentCallSessionId != sessionId) return
        _activeCallState.value = _activeCallState.value?.copy(
            phase = IncomingCallPhase.RINGING_ANNOUNCING,
            isListeningForCommand = false
        )
        speakWithSettings(dialogue, settings) {
            if (!isRingingActive || currentCallSessionId != sessionId) return@speakWithSettings
            startCallCommandListening(settings, sessionId)
        }
    }

    private fun startCallCommandListening(
        settings: JarvisSettings,
        sessionId: Long
    ) {
        if (!isRingingActive || currentCallSessionId != sessionId) return

        val hasMic = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMic || !speechManager.isAvailable) {
            return
        }

        _activeCallState.value = _activeCallState.value?.copy(
            phase = IncomingCallPhase.RINGING_LISTENING,
            isListeningForCommand = true
        )

        speechManager.startListening(
            language = settings.language,
            suppressSystemBeeps = true,
            onResult = { transcript ->
                if (!isRingingActive || currentCallSessionId != sessionId) return@startListening
                _activeCallState.value = _activeCallState.value?.copy(
                    lastCommandTranscript = transcript,
                    isListeningForCommand = false
                )
                handleVoiceCommand(transcript, settings, sessionId)
            },
            onError = { _ -> },
            onErrorCode = { code, _ ->
                if (!isRingingActive || currentCallSessionId != sessionId) return@startListening
                _activeCallState.value = _activeCallState.value?.copy(isListeningForCommand = false)
                if (SpeechRecognitionManager.isSilentTimeoutOrNoMatch(code)) {
                    // Gently re-arm once after silent no-match while call is still ringing
                    scheduleRelisten(delayMs = 800L, settings = settings, sessionId = sessionId)
                }
            }
        )
    }

    private fun handleVoiceCommand(
        transcript: String,
        settings: JarvisSettings,
        sessionId: Long
    ) {
        when (IncomingCallCommandParser.parse(transcript)) {
            CallVoiceIntent.ANSWER -> {
                executeAnswerFlow(settings, sessionId)
            }
            CallVoiceIntent.REJECT -> {
                executeRejectFlow(settings, sessionId)
            }
            CallVoiceIntent.WAIT -> {
                _activeCallState.value = _activeCallState.value?.copy(isListeningForCommand = false)
                speakWithSettings("Standing by, Sir.", settings) {
                    scheduleRelisten(delayMs = 2400L, settings = settings, sessionId = sessionId)
                }
            }
            CallVoiceIntent.SILENCE -> {
                callController.silenceCall()
                _activeCallState.value = _activeCallState.value?.copy(
                    phase = IncomingCallPhase.RINGING_SILENCED,
                    isListeningForCommand = false
                )
                speakWithSettings("Ringtone silenced, Sir.", settings) {
                    scheduleRelisten(delayMs = 500L, settings = settings, sessionId = sessionId)
                }
            }
            CallVoiceIntent.WHO_IS_CALLING -> {
                val repeatDialogue = ContactLookupHelper.buildIncomingCallAnnouncement(currentCallerLabel)
                speakAndListenForCommand(repeatDialogue, settings, sessionId)
            }
            CallVoiceIntent.UNCLEAR -> {
                // Ignore casual background chatter after at most one polite clarification
                if (!hasAskedClarification) {
                    hasAskedClarification = true
                    speakWithSettings("Sir, should I receive or reject the call?", settings) {
                        scheduleRelisten(delayMs = 300L, settings = settings, sessionId = sessionId)
                    }
                } else {
                    scheduleRelisten(delayMs = 1500L, settings = settings, sessionId = sessionId)
                }
            }
        }
    }

    private fun executeAnswerFlow(settings: JarvisSettings, sessionId: Long) {
        if (!isRingingActive || currentCallSessionId != sessionId) return
        handledByJarvisAction = true
        speechManager.stopListening()
        listenRetryJob?.cancel()
        callController.restoreAudioAfterCall()

        val result = callController.answerCall()
        cleanupStateOnly()

        result.onSuccess {
            speakWithSettings("The call has been answered, sir.", settings) {
                resumeWakeWordIfConfigured()
            }
        }.onFailure { err ->
            speakWithSettings(err.message ?: "Unable to answer the call, Sir.", settings) {
                resumeWakeWordIfConfigured()
            }
        }
    }

    private fun executeRejectFlow(settings: JarvisSettings, sessionId: Long) {
        if (!isRingingActive || currentCallSessionId != sessionId) return
        handledByJarvisAction = true
        speechManager.stopListening()
        listenRetryJob?.cancel()

        val result = callController.rejectCall()
        callController.restoreAudioAfterCall()
        cleanupStateOnly()

        result.onSuccess {
            speakWithSettings("The call has been rejected, sir.", settings) {
                resumeWakeWordIfConfigured()
            }
        }.onFailure { err ->
            speakWithSettings(err.message ?: "Unable to reject the call, Sir.", settings) {
                resumeWakeWordIfConfigured()
            }
        }
    }

    private fun scheduleRelisten(
        delayMs: Long,
        settings: JarvisSettings,
        sessionId: Long
    ) {
        listenRetryJob?.cancel()
        listenRetryJob = scope.launch {
            delay(delayMs)
            if (isRingingActive && currentCallSessionId == sessionId) {
                startCallCommandListening(settings, sessionId)
            }
        }
    }

    private fun speakWithSettings(
        text: String,
        settings: JarvisSettings,
        onComplete: () -> Unit = {}
    ) {
        ttsManager.speak(
            text = text,
            language = settings.language,
            profile = settings.voiceProfile,
            customVoiceName = settings.selectedVoiceName,
            pitch = settings.speechPitch,
            rate = settings.speechRate,
            onComplete = {
                scope.launch { onComplete() }
            }
        )
    }

    private fun cleanupRingingCapture(cancelTts: Boolean) {
        announceJob?.cancel()
        listenRetryJob?.cancel()
        speechManager.stopListening()
        if (cancelTts) {
            ttsManager.stop()
        }
        callController.restoreAudioAfterCall()
        cleanupStateOnly()
        resumeWakeWordIfConfigured()
    }

    private fun cleanupStateOnly() {
        isRingingActive = false
        hasAskedClarification = false
        _activeCallState.value = null
        JarvisNotificationListener.clearCachedCallActions()
    }

    private fun resumeWakeWordIfConfigured() {
        scope.launch {
            val settings = settingsRepository.getCurrentSettings()
            if (settings.wakeWordEnabled && settings.autoReturnToListening && WakeWordEventBus.serviceRunning.value) {
                WakeWordEventBus.requestPause(false)
            }
        }
    }
}
