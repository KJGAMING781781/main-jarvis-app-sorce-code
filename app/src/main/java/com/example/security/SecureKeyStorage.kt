package com.example.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.example.BuildConfig
import com.example.model.AiProvider
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Hardware-backed Android Keystore AES-256-GCM encrypted storage for Gemini & Groq API keys,
 * with automatic BuildConfig secret auto-detection and provider key classification.
 */
class SecureKeyStorage(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun saveGeminiApiKey(apiKey: String) {
        val cleaned = sanitizeApiKey(apiKey)
        if (cleaned.isEmpty()) {
            clearGeminiApiKey()
            return
        }
        prefs.edit()
            .putString(KEY_ENCRYPTED_GEMINI_API, encryptString(cleaned))
            .putBoolean(KEY_USER_CLEARED_GEMINI_ENV, false)
            .apply()
    }

    fun getGeminiApiKey(): String? {
        val decrypted = prefs.getString(KEY_ENCRYPTED_GEMINI_API, null)?.let { decryptString(it) }?.let { sanitizeApiKey(it) }
        if (!decrypted.isNullOrBlank()) return decrypted

        // Auto-detect from BuildConfig if user didn't explicitly remove it
        if (!prefs.getBoolean(KEY_USER_CLEARED_GEMINI_ENV, false)) {
            val envKey = getBuildConfigGeminiKey()
            if (!envKey.isNullOrBlank()) {
                saveGeminiApiKey(envKey)
                return envKey
            }
        }
        return null
    }

    fun hasGeminiApiKey(): Boolean = !getGeminiApiKey().isNullOrBlank()

    fun isGeminiKeyFromBuildConfig(): Boolean {
        val envKey = getBuildConfigGeminiKey() ?: return false
        return getGeminiApiKey() == envKey
    }

    fun clearGeminiApiKey() {
        prefs.edit()
            .remove(KEY_ENCRYPTED_GEMINI_API)
            .putBoolean(KEY_USER_CLEARED_GEMINI_ENV, true)
            .apply()
    }

    fun saveGroqApiKey(apiKey: String) {
        val cleaned = sanitizeApiKey(apiKey)
        if (cleaned.isEmpty()) {
            clearGroqApiKey()
            return
        }
        prefs.edit()
            .putString(KEY_ENCRYPTED_GROQ_API, encryptString(cleaned))
            .putBoolean(KEY_USER_CLEARED_GROQ_ENV, false)
            .apply()
    }

    fun getGroqApiKey(): String? {
        val decrypted = prefs.getString(KEY_ENCRYPTED_GROQ_API, null)?.let { decryptString(it) }?.let { sanitizeApiKey(it) }
        if (!decrypted.isNullOrBlank()) return decrypted

        if (!prefs.getBoolean(KEY_USER_CLEARED_GROQ_ENV, false)) {
            val envKey = getBuildConfigGroqKey()
            if (!envKey.isNullOrBlank()) {
                saveGroqApiKey(envKey)
                return envKey
            }
        }
        return null
    }

    fun hasGroqApiKey(): Boolean = !getGroqApiKey().isNullOrBlank()

    fun clearGroqApiKey() {
        prefs.edit()
            .remove(KEY_ENCRYPTED_GROQ_API)
            .putBoolean(KEY_USER_CLEARED_GROQ_ENV, true)
            .apply()
    }

    fun getBuildConfigGeminiKey(): String? {
        val raw = runCatching {
            val field = BuildConfig::class.java.getField("GEMINI_API_KEY")
            field.get(null) as? String
        }.getOrNull() ?: return null
        val cleaned = sanitizeApiKey(raw)
        return cleaned.takeIf { it.isNotBlank() && it != PLACEHOLDER_GEMINI && !it.startsWith("YOUR_") }
    }

    fun getBuildConfigGroqKey(): String? {
        val raw = runCatching {
            val field = BuildConfig::class.java.getField("GROQ_API_KEY")
            field.get(null) as? String
        }.getOrNull() ?: return null
        val cleaned = sanitizeApiKey(raw)
        return cleaned.takeIf { it.isNotBlank() && it != PLACEHOLDER_GROQ && !it.startsWith("YOUR_") }
    }

    private fun encryptString(plain: String): String {
        val secretKey = getOrCreateSecretKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey)
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return "${Base64.encodeToString(iv, Base64.NO_WRAP)}:${Base64.encodeToString(encrypted, Base64.NO_WRAP)}"
    }

    private fun decryptString(payload: String): String? {
        val parts = payload.split(":")
        if (parts.size != 2) return null
        return runCatching {
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val encrypted = Base64.decode(parts[1], Base64.NO_WRAP)
            val secretKey = getOrCreateSecretKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_LENGTH, iv))
            String(cipher.doFinal(encrypted), Charsets.UTF_8)
        }.getOrNull()
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existingKey = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existingKey != null) return existingKey

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "jarvis_gemini_master_key_v1"
        private const val PREFS_NAME = "jarvis_secure_keystore_prefs"
        private const val KEY_ENCRYPTED_GEMINI_API = "encrypted_gemini_api_key"
        private const val KEY_ENCRYPTED_GROQ_API = "encrypted_groq_api_key"
        private const val KEY_USER_CLEARED_GEMINI_ENV = "user_cleared_build_gemini_key"
        private const val KEY_USER_CLEARED_GROQ_ENV = "user_cleared_build_groq_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_LENGTH = 128
        private const val PLACEHOLDER_GEMINI = "MY_GEMINI_API_KEY"
        private const val PLACEHOLDER_GROQ = "MY_GROQ_API_KEY"

        fun sanitizeApiKey(raw: String): String {
            return raw.trim()
                .removePrefix("\"")
                .removeSuffix("\"")
                .removePrefix("'")
                .removeSuffix("'")
                .replace("\\s+".toRegex(), "")
        }

        fun detectProviderFromKey(raw: String): AiProvider? {
            val key = sanitizeApiKey(raw)
            return when {
                key.startsWith("AIza") && key.length >= 25 -> AiProvider.GEMINI
                key.startsWith("gsk_") && key.length >= 25 -> AiProvider.GROQ
                else -> null
            }
        }
    }
}
