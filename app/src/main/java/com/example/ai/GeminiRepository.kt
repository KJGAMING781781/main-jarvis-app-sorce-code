package com.example.ai

import com.example.model.AiProvider
import com.example.model.AssistantLanguage
import com.example.model.ConversationTurn
import com.example.model.CustomVoiceCommand
import com.example.model.DeviceTelemetry
import com.example.model.JarvisSettings
import com.example.security.SecureKeyStorage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import java.util.Locale

sealed class GeminiExecutionUpdate {
    data class Partial(val accumulatedText: String) : GeminiExecutionUpdate()
    data class Completed(
        val parsed: ParsedAssistantResponse,
        val usedProvider: AiProvider? = null,
        val autoFixedGeminiModel: String? = null,
        val autoFixedGroqModel: String? = null
    ) : GeminiExecutionUpdate()
    data class Failed(val errorMessage: String) : GeminiExecutionUpdate()
}

class GeminiRepository(
    private val secureKeyStorage: SecureKeyStorage,
    private val geminiClient: GeminiClient = GeminiClient(),
    private val groqClient: GroqClient = GroqClient(),
    private val parser: AIResponseParser = AIResponseParser()
) {

    fun hasApiKey(): Boolean = secureKeyStorage.hasGeminiApiKey()
    fun hasGroqApiKey(): Boolean = secureKeyStorage.hasGroqApiKey()
    fun hasAnyAiKey(): Boolean = hasApiKey() || hasGroqApiKey()

    fun getRawApiKey(): String = secureKeyStorage.getGeminiApiKey().orEmpty()
    fun getRawGroqApiKey(): String = secureKeyStorage.getGroqApiKey().orEmpty()

    fun isGeminiKeyFromBuildConfig(): Boolean = secureKeyStorage.isGeminiKeyFromBuildConfig()

    fun saveApiKey(key: String) = secureKeyStorage.saveGeminiApiKey(key)
    fun saveGroqApiKey(key: String) = secureKeyStorage.saveGroqApiKey(key)

    fun clearApiKey() = secureKeyStorage.clearGeminiApiKey()
    fun clearGroqApiKey() = secureKeyStorage.clearGroqApiKey()

    fun stopGeneration() {
        geminiClient.cancelActiveRequest()
        groqClient.cancelActiveRequest()
    }

    suspend fun autoDetectAndTestGemini(
        apiKeyOverride: String? = null,
        preferredModelId: String? = null
    ): Result<GeminiAutoDetectResult> {
        val raw = apiKeyOverride?.trim()?.takeIf { it.isNotEmpty() } ?: secureKeyStorage.getGeminiApiKey()
        if (raw.isNullOrBlank()) {
            return Result.failure(IllegalStateException("Please enter your Gemini API key first."))
        }
        if (SecureKeyStorage.detectProviderFromKey(raw) == AiProvider.GROQ) {
            return Result.failure(IllegalStateException("Detected a Groq key (gsk_…). Moved or save it in Groq API Key."))
        }
        return geminiClient.autoDetectBestModel(raw, preferredModelId)
    }

    suspend fun autoDetectAndTestGroq(
        apiKeyOverride: String? = null,
        preferredModelId: String? = null
    ): Result<GroqAutoDetectResult> {
        val raw = apiKeyOverride?.trim()?.takeIf { it.isNotEmpty() } ?: secureKeyStorage.getGroqApiKey()
        if (raw.isNullOrBlank()) {
            return Result.failure(IllegalStateException("Please enter your Groq API key first."))
        }
        if (SecureKeyStorage.detectProviderFromKey(raw) == AiProvider.GEMINI) {
            return Result.failure(IllegalStateException("Detected a Gemini key (AIza…). Save it in Gemini API Key."))
        }
        return groqClient.autoDetectBestModel(raw, preferredModelId)
    }

    suspend fun testConnection(apiKeyOverride: String? = null, modelId: String): Result<String> {
        val res = autoDetectAndTestGemini(apiKeyOverride, modelId)
        return res.map { "${it.workingModelId}: ${it.testReply}" }
    }

    suspend fun testGroqConnection(apiKeyOverride: String? = null, modelId: String): Result<String> {
        val res = autoDetectAndTestGroq(apiKeyOverride, modelId)
        return res.map { "${it.workingModelId}: ${it.testReply}" }
    }

    fun processPrompt(
        userPrompt: String,
        imageBase64: String?,
        settings: JarvisSettings,
        telemetry: DeviceTelemetry,
        recentHistory: List<ConversationTurn>,
        customCommands: List<CustomVoiceCommand>
    ): Flow<GeminiExecutionUpdate> = flow {
        // 1. Always evaluate mandatory creator identity, mode switching, and local commands first
        if (imageBase64 == null) {
            val localMatch = parser.checkDeterministicIdentityOrLocalCommand(
                rawInput = userPrompt,
                mode = settings.personalityMode,
                language = settings.language,
                telemetry = telemetry,
                customCommands = customCommands
            )
            if (localMatch != null) {
                emit(GeminiExecutionUpdate.Completed(localMatch))
                return@flow
            }
        }

        // 2. Gather keys (even tolerating if a user saved a gsk_ / AIza key in the opposite slot)
        var geminiKey = secureKeyStorage.getGeminiApiKey()
        var groqKey = secureKeyStorage.getGroqApiKey()

        if (!geminiKey.isNullOrBlank() && SecureKeyStorage.detectProviderFromKey(geminiKey) == AiProvider.GROQ && groqKey.isNullOrBlank()) {
            groqKey = geminiKey
            geminiKey = null
        } else if (!groqKey.isNullOrBlank() && SecureKeyStorage.detectProviderFromKey(groqKey) == AiProvider.GEMINI && geminiKey.isNullOrBlank()) {
            geminiKey = groqKey
            groqKey = null
        }

        if (geminiKey.isNullOrBlank() && groqKey.isNullOrBlank()) {
            val msg = if (settings.language == AssistantLanguage.HINDI) {
                "सर, सामान्य AI वार्तालाप के लिए कृपया Settings -> AI Configuration में अपनी Gemini या Groq API कुंजी जोड़ें। स्थानीय डिवाइस कमांड बिना कुंजी के भी काम करते हैं।"
            } else {
                "Sir, to unlock full AI reasoning and vision, please add your Gemini or Groq API key in Settings -> AI Configuration. Local device controls, alarms, math, and app launching work right now."
            }
            emit(GeminiExecutionUpdate.Completed(ParsedAssistantResponse(spokenAndDisplayText = msg, handledLocally = true)))
            return@flow
        }

        // 3. Build conversation context turns (last 6 non-empty turns)
        val historyTurns = buildList {
            if (settings.conversationMemoryEnabled) {
                recentHistory.take(6).reversed().forEach { prev ->
                    if (prev.userText.isNotBlank() && prev.jarvisReply.isNotBlank()) {
                        add(GeminiMessageTurn(role = "user", text = prev.userText))
                        add(GeminiMessageTurn(role = "model", text = prev.jarvisReply))
                    }
                }
            }
            add(GeminiMessageTurn(role = "user", text = userPrompt, imageBase64 = imageBase64))
        }

        val systemPrompt = BehaviorPrompt.buildSystemInstruction(
            mode = settings.personalityMode,
            language = settings.language,
            telemetry = telemetry
        )

        // 4. Determine provider execution order
        val providerOrder: List<AiProvider> = when (settings.aiProvider) {
            AiProvider.GEMINI -> buildList {
                if (!geminiKey.isNullOrBlank()) add(AiProvider.GEMINI)
                if (settings.autoFixAiErrors && !groqKey.isNullOrBlank()) add(AiProvider.GROQ)
            }
            AiProvider.GROQ -> buildList {
                if (!groqKey.isNullOrBlank()) add(AiProvider.GROQ)
                if (settings.autoFixAiErrors && !geminiKey.isNullOrBlank()) add(AiProvider.GEMINI)
            }
            AiProvider.AUTO -> buildList {
                if (imageBase64 != null) {
                    if (!geminiKey.isNullOrBlank()) add(AiProvider.GEMINI)
                    if (!groqKey.isNullOrBlank()) add(AiProvider.GROQ)
                } else {
                    if (!geminiKey.isNullOrBlank()) add(AiProvider.GEMINI)
                    if (!groqKey.isNullOrBlank()) add(AiProvider.GROQ)
                }
            }
        }

        var lastError: String? = null

        for (provider in providerOrder) {
            if (provider == AiProvider.GEMINI && !geminiKey.isNullOrBlank()) {
                val activeGeminiModel = settings.resolvedGeminiModelId
                    ?.takeIf { settings.geminiModel.modelId == it || settings.autoFixAiErrors }
                    ?: settings.geminiModel.modelId

                val outcome = runGeminiWithAutoFix(
                    apiKey = geminiKey,
                    initialModelId = activeGeminiModel,
                    systemPrompt = systemPrompt,
                    historyTurns = historyTurns,
                    streaming = settings.streamingEnabled,
                    autoFix = settings.autoFixAiErrors,
                    onPartial = { emit(GeminiExecutionUpdate.Partial(it)) }
                )
                if (outcome.isSuccess) {
                    val ok = outcome.getOrThrow()
                    emit(
                        GeminiExecutionUpdate.Completed(
                            parsed = parser.parseGeminiRawOutput(ok.rawText),
                            usedProvider = AiProvider.GEMINI,
                            autoFixedGeminiModel = ok.resolvedModelIfChanged
                        )
                    )
                    return@flow
                } else {
                    lastError = outcome.exceptionOrNull()?.message
                }
            }

            if (provider == AiProvider.GROQ && !groqKey.isNullOrBlank()) {
                val preferredGroqModel = if (imageBase64 != null) {
                    "meta-llama/llama-4-scout-17b-16e-instruct"
                } else {
                    settings.resolvedGroqModelId
                        ?.takeIf { settings.groqModel.modelId == it || settings.autoFixAiErrors }
                        ?: settings.groqModel.modelId
                }

                val outcome = runGroqWithAutoFix(
                    apiKey = groqKey,
                    initialModelId = preferredGroqModel,
                    systemPrompt = systemPrompt,
                    historyTurns = historyTurns,
                    streaming = settings.streamingEnabled,
                    autoFix = settings.autoFixAiErrors,
                    onPartial = { emit(GeminiExecutionUpdate.Partial(it)) }
                )
                if (outcome.isSuccess) {
                    val ok = outcome.getOrThrow()
                    emit(
                        GeminiExecutionUpdate.Completed(
                            parsed = parser.parseGeminiRawOutput(ok.rawText),
                            usedProvider = AiProvider.GROQ,
                            autoFixedGroqModel = ok.resolvedModelIfChanged
                        )
                    )
                    return@flow
                } else {
                    lastError = outcome.exceptionOrNull()?.message
                }
            }
        }

        val friendlyErr = buildFriendlyError(lastError, telemetry.isNetworkConnected)
        emit(GeminiExecutionUpdate.Failed(friendlyErr))
    }

    private suspend fun runGeminiWithAutoFix(
        apiKey: String,
        initialModelId: String,
        systemPrompt: String,
        historyTurns: List<GeminiMessageTurn>,
        streaming: Boolean,
        autoFix: Boolean,
        onPartial: suspend (String) -> Unit
    ): Result<ProviderOutcome> {
        var currentError: Throwable? = null
        val accumulated = StringBuilder()

        // Attempt 1: Streaming if enabled
        if (streaming) {
            geminiClient.streamGenerate(
                apiKey = apiKey,
                modelId = initialModelId,
                systemInstruction = systemPrompt,
                history = historyTurns
            ).collect { result ->
                result.onSuccess { delta ->
                    accumulated.append(delta)
                    val clean = accumulated.toString().substringBefore("[JARVIS_ACTION]").trim()
                    if (clean.isNotEmpty()) onPartial(clean)
                }.onFailure { err ->
                    currentError = err
                }
            }
            if (accumulated.isNotBlank()) {
                return Result.success(ProviderOutcome(accumulated.toString(), null))
            }
        }

        // Attempt 2: Non-streaming on same model (automatically recovers from SSE hiccups)
        val onceRes = geminiClient.generateOnce(apiKey, initialModelId, systemPrompt, historyTurns)
        if (onceRes.isSuccess) {
            return Result.success(ProviderOutcome(onceRes.getOrThrow(), null))
        }
        currentError = onceRes.exceptionOrNull()

        // Attempt 3: Auto-detect a working Gemini model & retry automatically if enabled
        if (autoFix) {
            val errMsg = currentError?.message.orEmpty().lowercase(Locale.ROOT)
            val isBadKeyOnly = errMsg.contains("api_key_invalid") || errMsg.contains("api key not valid")
            if (!isBadKeyOnly) {
                val detected = geminiClient.autoDetectBestModel(apiKey, preferredModelId = null)
                val workingModel = detected.getOrNull()?.workingModelId
                if (!workingModel.isNullOrBlank() && workingModel != initialModelId) {
                    val retryRes = geminiClient.generateOnce(apiKey, workingModel, systemPrompt, historyTurns)
                    if (retryRes.isSuccess) {
                        return Result.success(ProviderOutcome(retryRes.getOrThrow(), workingModel))
                    }
                    currentError = retryRes.exceptionOrNull() ?: currentError
                }
            }
        }

        return Result.failure(currentError ?: IllegalStateException("Gemini request failed."))
    }

    private suspend fun runGroqWithAutoFix(
        apiKey: String,
        initialModelId: String,
        systemPrompt: String,
        historyTurns: List<GeminiMessageTurn>,
        streaming: Boolean,
        autoFix: Boolean,
        onPartial: suspend (String) -> Unit
    ): Result<ProviderOutcome> {
        var currentError: Throwable? = null
        val accumulated = StringBuilder()

        if (streaming) {
            groqClient.streamGenerate(
                apiKey = apiKey,
                modelId = initialModelId,
                systemInstruction = systemPrompt,
                history = historyTurns
            ).collect { result ->
                result.onSuccess { delta ->
                    accumulated.append(delta)
                    val clean = accumulated.toString().substringBefore("[JARVIS_ACTION]").trim()
                    if (clean.isNotEmpty()) onPartial(clean)
                }.onFailure { err ->
                    currentError = err
                }
            }
            if (accumulated.isNotBlank()) {
                return Result.success(ProviderOutcome(accumulated.toString(), null))
            }
        }

        val onceRes = groqClient.generateOnce(apiKey, initialModelId, systemPrompt, historyTurns)
        if (onceRes.isSuccess) {
            return Result.success(ProviderOutcome(onceRes.getOrThrow(), null))
        }
        currentError = onceRes.exceptionOrNull()

        if (autoFix) {
            val detected = groqClient.autoDetectBestModel(apiKey, preferredModelId = null)
            val workingModel = detected.getOrNull()?.workingModelId
            if (!workingModel.isNullOrBlank() && workingModel != initialModelId) {
                val retryRes = groqClient.generateOnce(apiKey, workingModel, systemPrompt, historyTurns)
                if (retryRes.isSuccess) {
                    return Result.success(ProviderOutcome(retryRes.getOrThrow(), workingModel))
                }
                currentError = retryRes.exceptionOrNull() ?: currentError
            }
        }

        return Result.failure(currentError ?: IllegalStateException("Groq request failed."))
    }

    private fun buildFriendlyError(raw: String?, networkConnected: Boolean): String {
        if (raw.isNullOrBlank()) {
            return if (!networkConnected) {
                "Internet connection appears offline, Sir. Local commands remain ready."
            } else {
                "Unable to contact AI engine, Sir. Check your Gemini or Groq API key in Settings."
            }
        }
        val lower = raw.lowercase(Locale.ROOT)
        return when {
            lower.contains("unable to resolve host") || lower.contains("failed to connect") || lower.contains("timeout") ->
                "Network connection failed while reaching AI servers, Sir ($raw)."
            else -> raw
        }
    }

    private data class ProviderOutcome(
        val rawText: String,
        val resolvedModelIfChanged: String?
    )
}
