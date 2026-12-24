/**
 * @projectName com.lzq.dusk.storage
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 22:06
 * @version 2.0.0
 * @description: Tink 加密基础设施
 *
 * 使用 Google Tink 的 AEAD 原语替代已废弃的 `EncryptedSharedPreferences`；
 * 密钥集既可由 Android Keystore 托管，也可在测试中直接注入内存密钥集。
 */
package com.lzq.dusk.storage.crypto

import android.content.Context
import com.google.crypto.tink.Aead
import com.google.crypto.tink.KeyTemplates
import com.google.crypto.tink.KeysetHandle
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.aead.AeadConfig
import com.google.crypto.tink.aead.PredefinedAeadParameters
import com.google.crypto.tink.integration.android.AndroidKeysetManager
import java.io.IOException
import java.security.GeneralSecurityException

/** 加密失败分类。 */
sealed class DuskCryptoException(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause) {
    /** 密钥集不可用，通常是 Keystore 初始化失败。 */
    class KeysetUnavailable(cause: Throwable? = null) : DuskCryptoException("加密密钥集不可用", cause)

    /** 加密失败。 */
    class EncryptFailed(cause: Throwable? = null) : DuskCryptoException("敏感数据加密失败", cause)

    /** 解密失败，通常是密钥不匹配或密文被篡改。 */
    class DecryptFailed(cause: Throwable? = null) : DuskCryptoException("敏感数据解密失败", cause)

    /** 密文格式损坏，无法完成 Base64 解码。 */
    class CorruptedPayload(cause: Throwable? = null) : DuskCryptoException("敏感数据密文已损坏", cause)
}

/** Tink 原语工厂。 */
object DuskTink {
    @Volatile
    private var registered = false

    /** 幂等注册 AEAD 配置，必须在生成或读取密钥集之前调用。 */
    fun ensureRegistered() {
        if (registered) return
        synchronized(this) {
            if (registered) return
            AeadConfig.register()
            registered = true
        }
    }

    /** 从密钥集创建 AEAD 原语。 */
    fun createAead(keysetHandle: KeysetHandle): Aead {
        ensureRegistered()
        return try {
            keysetHandle.getPrimitive(RegistryConfiguration.get(), Aead::class.java)
        } catch (error: GeneralSecurityException) {
            throw DuskCryptoException.KeysetUnavailable(error)
        }
    }

    /** 生成仅用于测试的内存密钥集。 */
    fun generateTestKeysetHandle(): KeysetHandle {
        ensureRegistered()
        return KeysetHandle.generateNew(PredefinedAeadParameters.AES256_GCM, RegistryConfiguration.get())
    }

    /**
     * 打开由 Android Keystore 托管的密钥集。
     *
     * @param context 宿主上下文。
     * @param keysetName 密钥集名称，同一应用内应保持稳定。
     */
    fun openAndroidKeyset(context: Context, keysetName: String = DEFAULT_KEYSET_NAME): KeysetHandle {
        ensureRegistered()
        return try {
            AndroidKeysetManager.Builder()
                .withSharedPref(context, keysetName, PREF_FILE_NAME)
                .withKeyTemplate(KeyTemplates.get("AES256_GCM"))
                .withMasterKeyUri(ANDROID_MASTER_KEY_URI)
                .build()
                .keysetHandle
        } catch (error: GeneralSecurityException) {
            throw DuskCryptoException.KeysetUnavailable(error)
        } catch (error: IOException) {
            throw DuskCryptoException.KeysetUnavailable(error)
        }
    }

    /** 默认密钥集名称。 */
    const val DEFAULT_KEYSET_NAME: String = "dusk_secret_keyset"

    /** 密钥集偏好文件名。 */
    const val PREF_FILE_NAME: String = "dusk_crypto_prefs"

    /** Android Keystore 主密钥 URI，指向应用私有 Keystore 条目。 */
    const val ANDROID_MASTER_KEY_URI: String = "android-keystore://dusk_master_key"
}
