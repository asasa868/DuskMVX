/**
 * @projectName com.lzq.dusk.storage
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 22:14
 * @version 2.0.0
 * @description: 基于 Tink AEAD 的加密键值存储
 *
 * 在任意 [KeyValueStore] 之上加密写入、解密读取，密文以标准 Base64 文本保存；
 * 关联数据绑定键名，密文被搬运到其他键时解密必然失败。
 */
package com.lzq.dusk.storage.keyvalue

import com.google.crypto.tink.Aead
import com.google.crypto.tink.KeysetHandle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.security.GeneralSecurityException
import java.util.Base64
import com.lzq.dusk.storage.crypto.DuskCryptoException
import com.lzq.dusk.storage.crypto.DuskTink

/**
 * 加密键值存储装饰器。
 *
 * @param delegate 实际负责持久化的底层存储。
 * @param keysetHandle 密钥集，测试可直接注入内存密钥集。
 * @param associatedData 额外关联数据，默认空；键名会自动追加到关联数据中。
 */
class EncryptedKeyValueStore(
    private val delegate: KeyValueStore,
    keysetHandle: KeysetHandle,
    private val associatedData: ByteArray = ByteArray(0),
) : KeyValueStore {
    private val aead: Aead = DuskTink.createAead(keysetHandle)

    override suspend fun read(key: String): String? = delegate.read(key)?.let { decrypt(key, it) }

    override fun observe(key: String): Flow<String?> =
        delegate.observe(key).map { raw -> raw?.let { decrypt(key, it) } }

    override suspend fun write(key: String, value: String) {
        delegate.write(key, encrypt(key, value))
    }

    override suspend fun remove(key: String) {
        delegate.remove(key)
    }

    override suspend fun clear() {
        delegate.clear()
    }

    override suspend fun writeAll(values: Map<String, String>) {
        delegate.writeAll(values.mapValues { (key, value) -> encrypt(key, value) })
    }

    private fun encrypt(key: String, plaintext: String): String = try {
        val cipher = aead.encrypt(plaintext.toByteArray(Charsets.UTF_8), associatedDataFor(key))
        Base64.getEncoder().encodeToString(cipher)
    } catch (error: GeneralSecurityException) {
        throw DuskCryptoException.EncryptFailed(error)
    }

    private fun decrypt(key: String, payload: String): String {
        val cipher = try {
            Base64.getDecoder().decode(payload)
        } catch (error: IllegalArgumentException) {
            throw DuskCryptoException.CorruptedPayload(error)
        }
        val plain = try {
            aead.decrypt(cipher, associatedDataFor(key))
        } catch (error: GeneralSecurityException) {
            throw DuskCryptoException.DecryptFailed(error)
        }
        return String(plain, Charsets.UTF_8)
    }

    private fun associatedDataFor(key: String): ByteArray =
        associatedData + key.toByteArray(Charsets.UTF_8)
}
