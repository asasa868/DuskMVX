/**
 * @projectName com.lzq.dusk.storage
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 23:00
 * @version 2.0.0
 * @description: Tink 加密键值存储测试
 *
 * 使用内存密钥集验证加解密往返、密文不可读、关联数据绑定与失败分类，
 * 不依赖 Android Keystore，可在纯 JVM 单测中稳定运行。
 */
package com.lzq.dusk.storage.keyvalue

import com.google.crypto.tink.KeysetHandle
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import com.lzq.dusk.storage.crypto.DuskCryptoException
import com.lzq.dusk.storage.crypto.DuskTink

class EncryptedKeyValueStoreTest {
    private fun keyset(): KeysetHandle = DuskTink.generateTestKeysetHandle()

    @Test
    fun encryptsAtRestAndDecryptsRoundTrip() = runBlocking {
        val delegate = MemoryKeyValueStore()
        val store = EncryptedKeyValueStore(delegate, keyset())

        store.write("token", "super-secret")

        assertEquals("super-secret", store.read("token"))
        val ciphertext = delegate.read("token")!!
        assertNotEquals("super-secret", ciphertext)
        assertFalse("密文不得包含明文", ciphertext.contains("super-secret"))
    }

    @Test
    fun ciphertextIsBoundToItsKeyName() = runBlocking {
        val delegate = MemoryKeyValueStore()
        val store = EncryptedKeyValueStore(delegate, keyset())
        store.write("a", "value")
        val ciphertext = delegate.read("a")!!

        delegate.write("b", ciphertext)

        val error = assertThrows(DuskCryptoException.DecryptFailed::class.java) {
            runBlocking { store.read("b") }
        }
        assertEquals("dusk_error_crypto_failed_decrypt_sensitive_data", error.errorKey.value)
        assertEquals("dusk_error_crypto_failed_decrypt_sensitive_data", error.message)
    }

    @Test
    fun malformedCiphertextIsClassifiedAsCorruptedPayload() = runBlocking {
        val delegate = MemoryKeyValueStore(mapOf("broken" to "%%%not-base64%%%"))
        val store = EncryptedKeyValueStore(delegate, keyset())

        assertThrows(DuskCryptoException.CorruptedPayload::class.java) {
            runBlocking { store.read("broken") }
        }
        Unit
    }

    @Test
    fun wrongKeysetIsClassifiedAsDecryptFailure() = runBlocking {
        val delegate = MemoryKeyValueStore()
        EncryptedKeyValueStore(delegate, keyset()).write("k", "v")

        val other = EncryptedKeyValueStore(delegate, keyset())

        assertThrows(DuskCryptoException.DecryptFailed::class.java) {
            runBlocking { other.read("k") }
        }
        Unit
    }

    @Test
    fun batchWriteEncryptsEveryEntryAndObserveDecrypts() = runBlocking {
        val delegate = MemoryKeyValueStore()
        val store = EncryptedKeyValueStore(delegate, keyset())

        store.writeAll(mapOf("a" to "1", "b" to "2"))

        assertEquals("1", store.read("a"))
        assertEquals("2", store.read("b"))
        assertFalse(delegate.snapshot.value.values.any { it == "1" || it == "2" })
        assertEquals("1", store.observe("a").first())
    }

    @Test
    fun removeAndClearDelegateToUnderlyingStore() = runBlocking {
        val delegate = MemoryKeyValueStore()
        val store = EncryptedKeyValueStore(delegate, keyset())
        store.write("a", "1")
        store.write("b", "2")

        store.remove("a")
        assertEquals(null, store.read("a"))
        store.clear()
        assertEquals(null, store.read("b"))
    }
}
