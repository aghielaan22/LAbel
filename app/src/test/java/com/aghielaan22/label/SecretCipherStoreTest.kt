package com.aghielaan22.label

import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SecretCipherStoreTest {
    private class InMemoryKeyProvider : SecretKeyProvider {
        private var key: SecretKey = generate()
        override fun getOrCreateKey(): SecretKey = key
        override fun resetKey() { key = generate() }
        private fun generate(): SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    }

    private class InMemoryBacking(var failWrites: Boolean = false) : SecretBackingStore {
        val map = mutableMapOf<String, String>()
        override fun getString(key: String): String? = map[key]
        override fun putString(key: String, value: String): Boolean {
            if (failWrites) return false
            map[key] = value
            return true
        }
        override fun remove(key: String) { map.remove(key) }
    }

    @Test
    fun encryptDecryptRoundtripWorks() {
        val backing = InMemoryBacking()
        val store = SecretCipherStore(InMemoryKeyProvider(), backing)
        assertTrue(store.putSecret("token", "lb-secret-123"))
        assertNull(backing.getString("token"))
        val res = store.getSecret("token")
        assertTrue(res is SecretReadResult.Value)
        assertEquals("lb-secret-123", (res as SecretReadResult.Value).plaintext)
    }

    @Test
    fun detectsTamperingAndClearsEntryGracefully() {
        val backing = InMemoryBacking()
        val store = SecretCipherStore(InMemoryKeyProvider(), backing)
        assertTrue(store.putSecret("token", "super-secret"))
        val stored = backing.getString("enc_v1_token")!!
        val tampered = stored.dropLast(2) + if (stored.endsWith("AA")) "BB" else "AA"
        backing.putString("enc_v1_token", tampered)

        val res = store.getSecret("token")
        assertTrue(res is SecretReadResult.Corrupted)
        assertNull(backing.getString("enc_v1_token"))
    }

    @Test
    fun migratesPlaintextAndPreservesOnWriteFailure() {
        val backing = InMemoryBacking(failWrites = true)
        backing.map["recovery_key"] = "abcdef"
        val store = SecretCipherStore(InMemoryKeyProvider(), backing)

        assertFalse(store.migrateFromPlaintext("recovery_key"))
        assertEquals("abcdef", backing.getString("recovery_key"))

        backing.failWrites = false
        assertTrue(store.migrateFromPlaintext("recovery_key"))
        assertNull(backing.getString("recovery_key"))
        assertNotNull(backing.getString("enc_v1_recovery_key"))
        assertEquals("abcdef", (store.getSecret("recovery_key") as SecretReadResult.Value).plaintext)
    }
}
