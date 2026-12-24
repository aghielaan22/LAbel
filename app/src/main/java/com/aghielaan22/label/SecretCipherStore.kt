package com.aghielaan22.label

import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Authenticated AES-GCM secret encryption helper with an injectable key provider
 * so roundtrip, tamper detection, and plaintext migration are directly unit-testable.
 */
interface SecretKeyProvider {
    fun getOrCreateKey(): SecretKey
    fun resetKey()
}

interface SecretBackingStore {
    fun getString(key: String): String?
    fun putString(key: String, value: String): Boolean
    fun remove(key: String)
}

sealed class SecretReadResult {
    data class Value(val plaintext: String) : SecretReadResult()
    data object Missing : SecretReadResult()
    data class Corrupted(val reason: String) : SecretReadResult()
}

class SecretCipherStore(
    private val keyProvider: SecretKeyProvider,
    private val backing: SecretBackingStore,
    private val random: SecureRandom = SecureRandom()
) {
    fun putSecret(key: String, plaintext: String): Boolean {
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            val iv = ByteArray(IV_BYTES).also { random.nextBytes(it) }
            cipher.init(Cipher.ENCRYPT_MODE, keyProvider.getOrCreateKey(), GCMParameterSpec(TAG_BITS, iv))
            val encrypted = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
            val ivB64 = Base64.getEncoder().encodeToString(iv)
            val ctB64 = Base64.getEncoder().encodeToString(encrypted)
            backing.putString(encKey(key), "$PREFIX$ivB64:$ctB64")
        } catch (_: Exception) {
            false
        }
    }

    fun getSecret(key: String): SecretReadResult {
        val raw = backing.getString(encKey(key)) ?: return SecretReadResult.Missing
        if (!raw.startsWith(PREFIX)) return SecretReadResult.Corrupted("Unexpected envelope format")
        val parts = raw.removePrefix(PREFIX).split(':')
        if (parts.size != 2) return SecretReadResult.Corrupted("Malformed envelope")
        return try {
            val iv = Base64.getDecoder().decode(parts[0])
            val ct = Base64.getDecoder().decode(parts[1])
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, keyProvider.getOrCreateKey(), GCMParameterSpec(TAG_BITS, iv))
            val plain = cipher.doFinal(ct).toString(Charsets.UTF_8)
            SecretReadResult.Value(plain)
        } catch (e: Exception) {
            // Gracefully clear undecryptable entries (e.g. invalidated Keystore key) instead of crashing.
            backing.remove(encKey(key))
            SecretReadResult.Corrupted(e.javaClass.simpleName)
        }
    }

    fun removeSecret(key: String) {
        backing.remove(encKey(key))
    }

    /**
     * Migrates a legacy plaintext key into encrypted storage.
     * Deletes the plaintext entry ONLY after the encrypted write succeeds.
     */
    fun migrateFromPlaintext(key: String): Boolean {
        if (backing.getString(encKey(key)) != null) {
            backing.remove(key)
            return true
        }
        val legacy = backing.getString(key) ?: return false
        val saved = putSecret(key, legacy)
        if (saved) {
            backing.remove(key)
        }
        return saved
    }

    private fun encKey(key: String) = "enc_v1_$key"

    private companion object {
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val PREFIX = "v1:"
        const val IV_BYTES = 12
        const val TAG_BITS = 128
    }
}
