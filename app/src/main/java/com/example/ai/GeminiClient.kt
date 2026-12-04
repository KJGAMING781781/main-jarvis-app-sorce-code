package com.example.ai

import com.example.security.SecureKeyStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.util.Locale
import java.util.concurrent.TimeUnit

data class GeminiMessageTurn(
    val role: String, // "user" or "model"
    val text: String,
    val imageBase64: String? = null
)

data class GeminiAutoDetectResult(
    val workingModelId: String,
    val availableModels: List<String>,
    val testReply: String
)

class GeminiClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    @Volatile
    private var activeCall: Call? = null

    fun cancelActiveRequest() {
        activeCall?.cancel()
        activeCall = null
    }

    suspend fun listAvailableModels(apiKey: String): Result<List<String>> = withContext(Dispatchers.IO) {
        val cleanKey = SecureKeyStorage.sanitizeApiKey(apiKey)
        if (cleanKey.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Gemini API key is empty."))
        }
        runCatching {
            val request = Request.Builder()
                .url("https://generativelanguage.googleapis.com/v1beta/models?pageSize=100")
                .addHeader("x-goog-api-key", cleanKey)
                .get()
                .build()

            client.newCall(request).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException(extractApiError(raw, resp.code))
                }
                val root = JSONObject(raw)
                val modelsArr = root.optJSONArray("models") ?: return@use emptyList()
                val usable = mutableListOf<String>()
                for (i in 0 until modelsArr.length()) {
                    val obj = modelsArr.getJSONObject(i)
                    val fullName = obj.optString("name") // e.g. "models/gemini-2.5-flash"
                    val shortName = fullName.removePrefix("models/").trim()
                    val methods = obj.optJSONArray("supportedGenerationMethods")
                    var supportsGenerate = false
                    if (methods != null) {
                        for (m in 0 until methods.length()) {
                            if (methods.optString(m) == "generateContent") {
                                supportsGenerate = true
                                break
                            }
                        }
                    }
                    val lower = shortName.lowercase(Locale.ROOT)
                    if (supportsGenerate &&
                        lower.contains("gemini") &&
                        !lower.contains("embedding") &&
                        !lower.contains("aqa") &&
                        !lower.contains("imagen") &&
                        !lower.contains("tts") &&
                        !lower.contains("native-audio") &&
                        !lower.contains("robotics")
                    ) {
                        usable.add(shortName)
                    }
                }
                usable
            }
        }
    }

    /**
     * Queries the user's Gemini API key against /v1beta/models, ranks candidate models,
     * and tests them automatically until a working model responds.
     */
    suspend fun autoDetectBestModel(
        apiKey: String,
        preferredModelId: String? = null
    ): Result<GeminiAutoDetectResult> = withContext(Dispatchers.IO) {
        val cleanKey = SecureKeyStorage.sanitizeApiKey(apiKey)
        if (cleanKey.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Please enter your Gemini API key first."))
        }

        val discovered = listAvailableModels(cleanKey).getOrNull().orEmpty()
        val orderedCandidates = buildCandidateOrder(preferredModelId, discovered)

        var lastError: Throwable? = null
        for (candidate in orderedCandidates.take(6)) {
            val ping = testConnection(cleanKey, candidate)
            if (ping.isSuccess) {
                return@withContext Result.success(
                    GeminiAutoDetectResult(
                        workingModelId = candidate,
                        availableModels = if (discovered.isNotEmpty()) discovered else orderedCandidates,
                        testReply = ping.getOrNull().orEmpty().ifBlank { "Online ($candidate)" }
                    )
                )
            } else {
                val err = ping.exceptionOrNull()
                lastError = err
                val msg = err?.message.orEmpty().lowercase(Locale.ROOT)
                // If key itself is invalid/unauthorized, stop probing more models immediately
                if (msg.contains("api key not valid") || msg.contains("api_key_invalid") || msg.contains("unauthorized (http 403)")) {
                    break
                }
            }
        }

        Result.failure(lastError ?: IllegalStateException("Unable to verify any Gemini model for this key."))
    }

    suspend fun testConnection(apiKey: String, modelId: String): Result<String> = withContext(Dispatchers.IO) {
        val cleanKey = SecureKeyStorage.sanitizeApiKey(apiKey)
        val cleanModel = normalizeModelId(modelId)
        runCatching {
            val url = "https://generativelanguage.googleapis.com/v1beta/models/$cleanModel:generateContent"
            val bodyJson = JSONObject().apply {
                put(
                    "contents",
                    JSONArray().put(
                        JSONObject().apply {
                            put("role", "user")
                            put("parts", JSONArray().put(JSONObject().put("text", "Reply with: Online, Sir.")))
                        }
                    )
                )
                put(
                    "generationConfig",
                    JSONObject().apply {
                        put("maxOutputTokens", 32)
                    }
                )
            }
            val request = Request.Builder()
                .url(url)
                .addHeader("x-goog-api-key", cleanKey)
                .post(bodyJson.toString().toRequestBody(jsonMediaType))
                .build()

            client.newCall(request).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException(extractApiError(raw, resp.code))
                }
                val text = extractTextFromResponse(raw)
                if (text.isBlank()) "Connected ($cleanModel)" else text.trim()
            }
        }
    }

    suspend fun generateOnce(
        apiKey: String,
        modelId: String,
        systemInstruction: String,
        history: List<GeminiMessageTurn>
    ): Result<String> = withContext(Dispatchers.IO) {
        val cleanKey = SecureKeyStorage.sanitizeApiKey(apiKey)
        val cleanModel = normalizeModelId(modelId)
        val sanitizedHistory = sanitizeHistory(history)

        // Disable hidden thinking on 2.5 Flash/Lite so output tokens aren't wasted; auto-retry without it on HTTP 400
        val tryDisableThinking = cleanModel.contains("2.5") && !cleanModel.contains("pro")
        val firstAttempt = executeGenerateOnce(cleanKey, cleanModel, systemInstruction, sanitizedHistory, tryDisableThinking)
        if (firstAttempt.isFailure && tryDisableThinking) {
            val msg = firstAttempt.exceptionOrNull()?.message.orEmpty().lowercase(Locale.ROOT)
            if (msg.contains("400") || msg.contains("thinking") || msg.contains("unknown name")) {
                return@withContext executeGenerateOnce(cleanKey, cleanModel, systemInstruction, sanitizedHistory, false)
            }
        }
        firstAttempt
    }

    private fun executeGenerateOnce(
        cleanKey: String,
        cleanModel: String,
        systemInstruction: String,
        history: List<GeminiMessageTurn>,
        disableThinking: Boolean
    ): Result<String> = runCatching {
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$cleanModel:generateContent"
        val bodyJson = buildPayload(systemInstruction, history, disableThinking)
        val request = Request.Builder()
            .url(url)
            .addHeader("x-goog-api-key", cleanKey)
            .post(bodyJson.toString().toRequestBody(jsonMediaType))
            .build()

        val call = client.newCall(request)
        activeCall = call
        call.execute().use { resp ->
            activeCall = null
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException(extractApiError(raw, resp.code))
            }
            val blockReason = extractBlockReason(raw)
            if (blockReason != null) {
                throw IllegalStateException("Gemini blocked this prompt ($blockReason).")
            }
            extractTextFromResponse(raw).ifBlank {
                throw IllegalStateException("Empty response from Gemini ($cleanModel).")
            }
        }
    }

    fun streamGenerate(
        apiKey: String,
        modelId: String,
        systemInstruction: String,
        history: List<GeminiMessageTurn>
    ): Flow<Result<String>> = callbackFlow {
        val cleanKey = SecureKeyStorage.sanitizeApiKey(apiKey)
        val cleanModel = normalizeModelId(modelId)
        val sanitizedHistory = sanitizeHistory(history)
        val tryDisableThinking = cleanModel.contains("2.5") && !cleanModel.contains("pro")

        var url = "https://generativelanguage.googleapis.com/v1beta/models/$cleanModel:streamGenerateContent?alt=sse"
        var bodyJson = buildPayload(systemInstruction, sanitizedHistory, tryDisableThinking)
        var request = Request.Builder()
            .url(url)
            .addHeader("x-goog-api-key", cleanKey)
            .post(bodyJson.toString().toRequestBody(jsonMediaType))
            .build()

        var call = client.newCall(request)
        activeCall = call

        try {
            var resp = call.execute()
            if (!resp.isSuccessful && tryDisableThinking && resp.code == 400) {
                val errBody = resp.body?.string().orEmpty()
                resp.close()
                if (errBody.lowercase(Locale.ROOT).let { it.contains("thinking") || it.contains("unknown name") }) {
                    bodyJson = buildPayload(systemInstruction, sanitizedHistory, false)
                    request = Request.Builder()
                        .url(url)
                        .addHeader("x-goog-api-key", cleanKey)
                        .post(bodyJson.toString().toRequestBody(jsonMediaType))
                        .build()
                    call = client.newCall(request)
                    activeCall = call
                    resp = call.execute()
                } else {
                    trySend(Result.failure(IllegalStateException(extractApiError(errBody, 400))))
                    close()
                    return@callbackFlow
                }
            }

            resp.use { r ->
                if (!r.isSuccessful) {
                    val errBody = r.body?.string().orEmpty()
                    trySend(Result.failure(IllegalStateException(extractApiError(errBody, r.code))))
                    close()
                    return@callbackFlow
                }

                val reader: BufferedReader? = r.body?.byteStream()?.bufferedReader()
                var emittedAny = false
                var inlineError: String? = null
                reader?.use { br ->
                    var line: String?
                    while (br.readLine().also { line = it } != null) {
                        val trimmed = line?.trim().orEmpty()
                        if (trimmed.startsWith("data:")) {
                            val jsonStr = trimmed.removePrefix("data:").trim()
                            if (jsonStr == "[DONE]" || jsonStr.isEmpty()) continue
                            val errInChunk = extractInlineJsonError(jsonStr)
                            if (errInChunk != null) {
                                inlineError = errInChunk
                                continue
                            }
                            val chunk = extractTextFromResponse(jsonStr)
                            if (chunk.isNotEmpty()) {
                                emittedAny = true
                                trySend(Result.success(chunk))
                            }
                        }
                    }
                }
                if (!emittedAny) {
                    trySend(
                        Result.failure(
                            IllegalStateException(inlineError ?: "No response received from Gemini stream ($cleanModel).")
                        )
                    )
                }
            }
        } catch (t: Throwable) {
            if (!call.isCanceled()) {
                trySend(Result.failure(t))
            }
        } finally {
            activeCall = null
            close()
        }

        awaitClose {
            call.cancel()
        }
    }.flowOn(Dispatchers.IO)

    private fun sanitizeHistory(history: List<GeminiMessageTurn>): List<GeminiMessageTurn> {
        val cleaned = mutableListOf<GeminiMessageTurn>()
        for (turn in history) {
            val trimmedText = turn.text.trim()
            if (trimmedText.isEmpty() && turn.imageBase64 == null) continue
            val role = if (turn.role.equals("model", ignoreCase = true) || turn.role.equals("assistant", ignoreCase = true)) {
                "model"
            } else {
                "user"
            }
            // Gemini requires contents to begin with a "user" turn
            if (cleaned.isEmpty() && role != "user") continue

            val last = cleaned.lastOrNull()
            if (last != null && last.role == role) {
                val mergedText = listOf(last.text, trimmedText).filter { it.isNotBlank() }.joinToString("\n")
                cleaned[cleaned.lastIndex] = last.copy(
                    text = mergedText,
                    imageBase64 = turn.imageBase64 ?: last.imageBase64
                )
            } else {
                cleaned.add(GeminiMessageTurn(role = role, text = trimmedText, imageBase64 = turn.imageBase64))
            }
        }
        // Fallback guarantee: at least one user turn
        if (cleaned.isEmpty()) {
            cleaned.add(GeminiMessageTurn(role = "user", text = "Hello JARVIS"))
        }
        return cleaned
    }

    private fun buildPayload(
        systemInstruction: String,
        history: List<GeminiMessageTurn>,
        disableThinking: Boolean
    ): JSONObject {
        val contents = JSONArray()
        history.forEach { turn ->
            val parts = JSONArray()
            if (!turn.imageBase64.isNullOrBlank()) {
                parts.put(
                    JSONObject().apply {
                        put(
                            "inlineData",
                            JSONObject().apply {
                                put("mimeType", "image/jpeg")
                                put("data", turn.imageBase64)
                            }
                        )
                    }
                )
            }
            val textVal = turn.text.trim().ifEmpty {
                if (!turn.imageBase64.isNullOrBlank()) "Analyze this image." else ""
            }
            if (textVal.isNotEmpty()) {
                parts.put(JSONObject().put("text", textVal))
            }
            if (parts.length() > 0) {
                contents.put(
                    JSONObject().apply {
                        put("role", turn.role)
                        put("parts", parts)
                    }
                )
            }
        }

        val genConfig = JSONObject().apply {
            put("temperature", 0.7)
            put("maxOutputTokens", 2048)
            if (disableThinking) {
                put("thinkingConfig", JSONObject().put("thinkingBudget", 0))
            }
        }

        return JSONObject().apply {
            if (systemInstruction.isNotBlank()) {
                put(
                    "systemInstruction",
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", systemInstruction))
                    )
                )
            }
            put("contents", contents)
            put("generationConfig", genConfig)
        }
    }

    private fun buildCandidateOrder(preferred: String?, discovered: List<String>): List<String> {
        val defaults = listOf(
            "gemini-2.5-flash",
            "gemini-2.5-flash-lite",
            "gemini-2.0-flash",
            "gemini-2.0-flash-lite",
            "gemini-1.5-flash",
            "gemini-2.5-pro"
        )
        val combined = linkedSetOf<String>()
        if (!preferred.isNullOrBlank()) {
            val cleanPref = normalizeModelId(preferred)
            if (discovered.isEmpty() || discovered.contains(cleanPref)) {
                combined.add(cleanPref)
            }
        }
        defaults.forEach { def ->
            if (discovered.isEmpty() || discovered.contains(def)) {
                combined.add(def)
            }
        }
        discovered.forEach { combined.add(it) }
        defaults.forEach { combined.add(it) }
        return combined.toList()
    }

    private fun normalizeModelId(modelId: String): String =
        modelId.trim().removePrefix("models/").ifBlank { "gemini-2.5-flash" }

    private fun extractTextFromResponse(rawJson: String): String {
        return runCatching {
            val root = JSONObject(rawJson)
            val candidates = root.optJSONArray("candidates") ?: return ""
            if (candidates.length() == 0) return ""
            val content = candidates.getJSONObject(0).optJSONObject("content") ?: return ""
            val parts = content.optJSONArray("parts") ?: return ""
            buildString {
                for (i in 0 until parts.length()) {
                    val part = parts.getJSONObject(i)
                    // Skip internal Gemini 2.5 "thought" traces if present
                    if (part.optBoolean("thought", false)) continue
                    val t = part.optString("text", "")
                    if (t.isNotEmpty()) append(t)
                }
            }
        }.getOrDefault("")
    }

    private fun extractBlockReason(rawJson: String): String? = runCatching {
        val root = JSONObject(rawJson)
        val promptBlock = root.optJSONObject("promptFeedback")?.optString("blockReason")
        if (!promptBlock.isNullOrBlank()) return promptBlock
        val finish = root.optJSONArray("candidates")?.optJSONObject(0)?.optString("finishReason")
        if (finish == "SAFETY" || finish == "PROHIBITED_CONTENT") finish else null
    }.getOrNull()

    private fun extractInlineJsonError(rawJson: String): String? = runCatching {
        val msg = JSONObject(rawJson).optJSONObject("error")?.optString("message")
        msg?.takeIf { it.isNotBlank() }
    }.getOrNull()

    private fun extractApiError(rawBody: String, code: Int): String {
        val parsed = runCatching {
            JSONObject(rawBody).optJSONObject("error")?.optString("message")
        }.getOrNull()
        return when {
            !parsed.isNullOrBlank() -> "Gemini API ($code): $parsed"
            code == 400 || code == 403 -> "Invalid or unauthorized Gemini API key (HTTP $code)."
            code == 404 -> "Selected Gemini model not found (HTTP 404)."
            code == 429 -> "Gemini API rate limit exceeded (HTTP 429)."
            else -> "Gemini API request failed (HTTP $code)."
        }
    }
}
