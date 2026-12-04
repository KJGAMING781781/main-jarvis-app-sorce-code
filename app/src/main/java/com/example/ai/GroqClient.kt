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

data class GroqAutoDetectResult(
    val workingModelId: String,
    val availableModels: List<String>,
    val testReply: String
)

class GroqClient {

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
            return@withContext Result.failure(IllegalStateException("Groq API key is empty."))
        }
        runCatching {
            val request = Request.Builder()
                .url("https://api.groq.com/openai/v1/models")
                .addHeader("Authorization", "Bearer $cleanKey")
                .get()
                .build()

            client.newCall(request).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException(extractApiError(raw, resp.code))
                }
                val data = JSONObject(raw).optJSONArray("data") ?: return@use emptyList()
                val ids = mutableListOf<String>()
                for (i in 0 until data.length()) {
                    val obj = data.getJSONObject(i)
                    val id = obj.optString("id").trim()
                    val lower = id.lowercase(Locale.ROOT)
                    val active = obj.optBoolean("active", true)
                    if (active &&
                        id.isNotBlank() &&
                        !lower.contains("whisper") &&
                        !lower.contains("tts") &&
                        !lower.contains("guard") &&
                        !lower.contains("safeguard")
                    ) {
                        ids.add(id)
                    }
                }
                ids
            }
        }
    }

    suspend fun autoDetectBestModel(
        apiKey: String,
        preferredModelId: String? = null
    ): Result<GroqAutoDetectResult> = withContext(Dispatchers.IO) {
        val cleanKey = SecureKeyStorage.sanitizeApiKey(apiKey)
        if (cleanKey.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Please enter your Groq API key first."))
        }
        val discovered = listAvailableModels(cleanKey).getOrNull().orEmpty()
        val ordered = buildCandidateOrder(preferredModelId, discovered)
        var lastError: Throwable? = null
        for (candidate in ordered.take(6)) {
            val ping = testConnection(cleanKey, candidate)
            if (ping.isSuccess) {
                return@withContext Result.success(
                    GroqAutoDetectResult(
                        workingModelId = candidate,
                        availableModels = if (discovered.isNotEmpty()) discovered else ordered,
                        testReply = ping.getOrNull().orEmpty().ifBlank { "Online ($candidate)" }
                    )
                )
            } else {
                lastError = ping.exceptionOrNull()
                val msg = lastError?.message.orEmpty().lowercase(Locale.ROOT)
                if (msg.contains("invalid api key") || msg.contains("http 401")) {
                    break
                }
            }
        }
        Result.failure(lastError ?: IllegalStateException("Unable to verify any Groq model for this key."))
    }

    suspend fun testConnection(apiKey: String, modelId: String): Result<String> = withContext(Dispatchers.IO) {
        val cleanKey = SecureKeyStorage.sanitizeApiKey(apiKey)
        val cleanModel = modelId.trim().ifBlank { "llama-3.3-70b-versatile" }
        runCatching {
            val bodyJson = JSONObject().apply {
                put("model", cleanModel)
                put(
                    "messages",
                    JSONArray().put(
                        JSONObject().apply {
                            put("role", "user")
                            put("content", "Reply with: Online, Sir.")
                        }
                    )
                )
                put("max_tokens", 24)
            }
            val request = Request.Builder()
                .url("https://api.groq.com/openai/v1/chat/completions")
                .addHeader("Authorization", "Bearer $cleanKey")
                .post(bodyJson.toString().toRequestBody(jsonMediaType))
                .build()

            client.newCall(request).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException(extractApiError(raw, resp.code))
                }
                extractCompletionText(raw).ifBlank { "Connected ($cleanModel)" }.trim()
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
        val cleanModel = modelId.trim().ifBlank { "llama-3.3-70b-versatile" }
        runCatching {
            val bodyJson = buildPayload(cleanModel, systemInstruction, history, stream = false)
            val request = Request.Builder()
                .url("https://api.groq.com/openai/v1/chat/completions")
                .addHeader("Authorization", "Bearer $cleanKey")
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
                extractCompletionText(raw).ifBlank {
                    throw IllegalStateException("Empty response from Groq ($cleanModel).")
                }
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
        val cleanModel = modelId.trim().ifBlank { "llama-3.3-70b-versatile" }
        val bodyJson = buildPayload(cleanModel, systemInstruction, history, stream = true)
        val request = Request.Builder()
            .url("https://api.groq.com/openai/v1/chat/completions")
            .addHeader("Authorization", "Bearer $cleanKey")
            .post(bodyJson.toString().toRequestBody(jsonMediaType))
            .build()

        val call = client.newCall(request)
        activeCall = call

        try {
            call.execute().use { resp ->
                if (!resp.isSuccessful) {
                    val errBody = resp.body?.string().orEmpty()
                    trySend(Result.failure(IllegalStateException(extractApiError(errBody, resp.code))))
                    close()
                    return@callbackFlow
                }

                val reader: BufferedReader? = resp.body?.byteStream()?.bufferedReader()
                var emittedAny = false
                reader?.use { r ->
                    var line: String?
                    while (r.readLine().also { line = it } != null) {
                        val trimmed = line?.trim().orEmpty()
                        if (trimmed.startsWith("data:")) {
                            val jsonStr = trimmed.removePrefix("data:").trim()
                            if (jsonStr == "[DONE]" || jsonStr.isEmpty()) continue
                            val delta = extractStreamDeltaText(jsonStr)
                            if (delta.isNotEmpty()) {
                                emittedAny = true
                                trySend(Result.success(delta))
                            }
                        }
                    }
                }
                if (!emittedAny) {
                    trySend(Result.failure(IllegalStateException("No response received from Groq stream ($cleanModel).")))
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

    private fun buildPayload(
        modelId: String,
        systemInstruction: String,
        history: List<GeminiMessageTurn>,
        stream: Boolean
    ): JSONObject {
        val messages = JSONArray()
        if (systemInstruction.isNotBlank()) {
            messages.put(
                JSONObject().apply {
                    put("role", "system")
                    put("content", systemInstruction)
                }
            )
        }
        history.forEach { turn ->
            val role = if (turn.role == "model" || turn.role == "assistant") "assistant" else "user"
            val text = turn.text.trim()
            if (turn.imageBase64 != null && role == "user") {
                val contentArr = JSONArray().apply {
                    put(
                        JSONObject().apply {
                            put("type", "text")
                            put("text", text.ifEmpty { "Analyze this image." })
                        }
                    )
                    put(
                        JSONObject().apply {
                            put("type", "image_url")
                            put(
                                "image_url",
                                JSONObject().put("url", "data:image/jpeg;base64,${turn.imageBase64}")
                            )
                        }
                    )
                }
                messages.put(
                    JSONObject().apply {
                        put("role", role)
                        put("content", contentArr)
                    }
                )
            } else if (text.isNotEmpty()) {
                messages.put(
                    JSONObject().apply {
                        put("role", role)
                        put("content", text)
                    }
                )
            }
        }

        return JSONObject().apply {
            put("model", modelId)
            put("messages", messages)
            put("temperature", 0.7)
            put("max_tokens", 1024)
            put("stream", stream)
        }
    }

    private fun buildCandidateOrder(preferred: String?, discovered: List<String>): List<String> {
        val defaults = listOf(
            "llama-3.3-70b-versatile",
            "llama-3.1-8b-instant",
            "meta-llama/llama-4-scout-17b-16e-instruct",
            "qwen/qwen3-32b",
            "openai/gpt-oss-120b"
        )
        val combined = linkedSetOf<String>()
        if (!preferred.isNullOrBlank()) {
            val clean = preferred.trim()
            if (discovered.isEmpty() || discovered.contains(clean)) {
                combined.add(clean)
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

    private fun extractCompletionText(rawJson: String): String = runCatching {
        val choices = JSONObject(rawJson).optJSONArray("choices") ?: return ""
        if (choices.length() == 0) return ""
        choices.getJSONObject(0).optJSONObject("message")?.optString("content", "").orEmpty()
    }.getOrDefault("")

    private fun extractStreamDeltaText(rawJson: String): String = runCatching {
        val choices = JSONObject(rawJson).optJSONArray("choices") ?: return ""
        if (choices.length() == 0) return ""
        choices.getJSONObject(0).optJSONObject("delta")?.optString("content", "").orEmpty()
    }.getOrDefault("")

    private fun extractApiError(rawBody: String, code: Int): String {
        val parsed = runCatching {
            JSONObject(rawBody).optJSONObject("error")?.optString("message")
        }.getOrNull()
        return when {
            !parsed.isNullOrBlank() -> "Groq API ($code): $parsed"
            code == 401 || code == 403 -> "Invalid or unauthorized Groq API key (HTTP $code)."
            code == 429 -> "Groq API rate limit exceeded (HTTP 429)."
            else -> "Groq API request failed (HTTP $code)."
        }
    }
}
