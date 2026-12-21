package com.example.data.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class BinanceCredentials(
    val apiKey: String,
    val apiSecret: String,
    val useTestnet: Boolean
) {
    val isValid: Boolean get() = apiKey.length >= 16 && apiSecret.length >= 16
    val maskedKey: String
        get() = if (apiKey.length > 8) "${apiKey.take(4)}••••${apiKey.takeLast(4)}" else "••••"
}

/**
 * Stores user-provided Binance API credentials ONLY on this device,
 * encrypted with an Android Keystore-backed AES-256-GCM key.
 * All Keystore access is defensively guarded against emulator/OS quirks.
 */
class SecureCredentialStore(context: Context) {

    private val prefs = try {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    } catch (_: Exception) {
        null
    }

    fun save(apiKey: String, apiSecret: String, useTestnet: Boolean): Boolean {
        val p = prefs ?: return false
        val cleanKey = apiKey.trim()
        val cleanSecret = apiSecret.trim()
        if (cleanKey.isEmpty() || cleanSecret.isEmpty()) return false

        return try {
            val encKey = encrypt(cleanKey)
            val encSecret = encrypt(cleanSecret)
            p.edit()
                .putString(KEY_API_KEY, encKey)
                .putString(KEY_API_SECRET, encSecret)
                .putBoolean(KEY_USE_TESTNET, useTestnet)
                .apply()
            true
        } catch (_: Exception) {
            false
        }
    }

    fun load(): BinanceCredentials? {
        val p = prefs ?: return null
        return try {
            val encKey = p.getString(KEY_API_KEY, null) ?: return null
            val encSecret = p.getString(KEY_API_SECRET, null) ?: return null
            val testnet = p.getBoolean(KEY_USE_TESTNET, false)
            val apiKey = decrypt(encKey)
            val apiSecret = decrypt(encSecret)
            if (apiKey.isBlank() || apiSecret.isBlank()) null
            else BinanceCredentials(apiKey, apiSecret, testnet)
        } catch (_: Exception) {
            null
        }
    }

    fun hasKeys(): Boolean = load()?.isValid == true

    fun clear() {
        try {
            prefs?.edit()?.clear()?.apply()
        } catch (_: Exception) {
        }
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry
        if (existing != null) return existing.secretKey

        val keyGenerator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEYSTORE
        )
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

    private fun encrypt(plainText: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plainText.toByteArray(StandardCharsets.UTF_8))
        val combined = ByteArray(iv.size + ciphertext.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(ciphertext, 0, combined, iv.size, ciphertext.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun decrypt(encoded: String): String {
        val combined = Base64.decode(encoded, Base64.NO_WRAP)
        val iv = combined.copyOfRange(0, GCM_IV_LENGTH)
        val ciphertext = combined.copyOfRange(GCM_IV_LENGTH, combined.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        val spec = GCMParameterSpec(128, iv)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), spec)
        return String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8)
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "rajon_rs_binance_aes_key"
        private const val PREFS_NAME = "rajon_secure_creds"
        private const val KEY_API_KEY = "enc_api_key"
        private const val KEY_API_SECRET = "enc_api_secret"
        private const val KEY_USE_TESTNET = "use_testnet"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_IV_LENGTH = 12
    }
}
