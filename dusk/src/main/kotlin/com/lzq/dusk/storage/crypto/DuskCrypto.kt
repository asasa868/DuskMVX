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
import androidx.annotation.AnyThread
import com.google.crypto.tink.Aead
import com.google.crypto.tink.KeyTemplates
import com.google.crypto.tink.KeysetHandle
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.aead.AeadConfig
import com.google.crypto.tink.aead.PredefinedAeadParameters
import com.google.crypto.tink.integration.android.AndroidKeysetManager
import com.lzq.dusk.core.i18n.DuskErrorKey
import com.lzq.dusk.core.i18n.DuskErrorText
import com.lzq.dusk.core.i18n.DuskLocalizedException
import java.io.IOException
import java.security.GeneralSecurityException

private val EMPTY_CRYPTO_ARGS: Array<out Any?> = emptyArray()

/** 加密失败分类。 */
sealed class DuskCryptoException(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause), DuskLocalizedException {
    private var keyOverride: DuskErrorKey? = null
    private var formatArgs: Array<out Any?> = EMPTY_CRYPTO_ARGS
    private var messageSnapshot: String? = null

    /** 构造时文案快照；内部工厂可注入本地化结果，公共构造保留原有中文说明。 */
    override val message: String?
        get() = messageSnapshot ?: super.message

    /** 稳定资源键；由具体子类提供对应资源键。 */
    abstract override val errorKey: DuskErrorKey

    override fun localizedMessage(context: Context?): String =
        DuskErrorText.resolve(context, errorKey, *formatArgs)

    internal fun resolvedErrorKey(default: DuskErrorKey): DuskErrorKey =
        keyOverride ?: default

    internal fun applyLocalized(
        errorKey: DuskErrorKey,
        message: String,
        args: Array<out Any?> = EMPTY_CRYPTO_ARGS,
    ) {
        keyOverride = errorKey
        messageSnapshot = message
        formatArgs = args
    }

    /** 密钥集不可用，通常是 Keystore 初始化失败。 */
    class KeysetUnavailable(cause: Throwable? = null) : DuskCryptoException(PUBLIC_MESSAGE, cause) {
        @get:JvmName("getErrorKey")
        override val errorKey: DuskErrorKey
            get() = resolvedErrorKey(ERROR_KEY)

        internal companion object {
            private const val PUBLIC_MESSAGE = "加密密钥集不可用"
            private val ERROR_KEY = DuskErrorKey("dusk_error_crypto_encryption_keyset_unavailable")

            internal fun fromKey(
                errorKey: DuskErrorKey = ERROR_KEY,
                cause: Throwable? = null,
                context: Context? = null,
            ): KeysetUnavailable = KeysetUnavailable(
                cause = cause,
            ).apply {
                applyLocalized(errorKey, DuskErrorText.resolveMessage(context, errorKey))
            }
        }
    }

    /** 加密失败。 */
    class EncryptFailed(cause: Throwable? = null) : DuskCryptoException(PUBLIC_MESSAGE, cause) {
        @get:JvmName("getErrorKey")
        override val errorKey: DuskErrorKey
            get() = resolvedErrorKey(ERROR_KEY)

        internal companion object {
            private const val PUBLIC_MESSAGE = "敏感数据加密失败"
            private val ERROR_KEY = DuskErrorKey("dusk_error_crypto_failed_encrypt_sensitive_data")

            internal fun fromKey(
                errorKey: DuskErrorKey = ERROR_KEY,
                cause: Throwable? = null,
                context: Context? = null,
            ): EncryptFailed = EncryptFailed(
                cause = cause,
            ).apply {
                applyLocalized(errorKey, DuskErrorText.resolveMessage(context, errorKey))
            }
        }
    }

    /** 解密失败，通常是密钥不匹配或密文被篡改。 */
    class DecryptFailed(cause: Throwable? = null) : DuskCryptoException(PUBLIC_MESSAGE, cause) {
        @get:JvmName("getErrorKey")
        override val errorKey: DuskErrorKey
            get() = resolvedErrorKey(ERROR_KEY)

        internal companion object {
            private const val PUBLIC_MESSAGE = "敏感数据解密失败"
            private val ERROR_KEY = DuskErrorKey("dusk_error_crypto_failed_decrypt_sensitive_data")

            internal fun fromKey(
                errorKey: DuskErrorKey = ERROR_KEY,
                cause: Throwable? = null,
                context: Context? = null,
            ): DecryptFailed = DecryptFailed(
                cause = cause,
            ).apply {
                applyLocalized(errorKey, DuskErrorText.resolveMessage(context, errorKey))
            }
        }
    }

    /** 密文格式损坏，无法完成 Base64 解码。 */
    class CorruptedPayload(cause: Throwable? = null) : DuskCryptoException(PUBLIC_MESSAGE, cause) {
        @get:JvmName("getErrorKey")
        override val errorKey: DuskErrorKey
            get() = resolvedErrorKey(ERROR_KEY)

        internal companion object {
            private const val PUBLIC_MESSAGE = "敏感数据密文已损坏"
            private val ERROR_KEY = DuskErrorKey("dusk_error_crypto_encrypted_sensitive_data_corrupted")

            internal fun fromKey(
                errorKey: DuskErrorKey = ERROR_KEY,
                cause: Throwable? = null,
                context: Context? = null,
            ): CorruptedPayload = CorruptedPayload(
                cause = cause,
            ).apply {
                applyLocalized(errorKey, DuskErrorText.resolveMessage(context, errorKey))
            }
        }
    }
}

/**
 * Tink 原语工厂。
 *
 * 注册、原语构造与密钥集打开入口可跨线程调用；Tink 注册与 AndroidKeysetManager 的读取/生成
 * 由内部串行化。首次访问 Android Keystore 或 SharedPreferences 可能阻塞，阻塞敏感路径可由宿主
 * 调度到后台线程；返回的 [Aead] 与 [KeysetHandle] 可在同一进程内跨线程复用。
 */
@AnyThread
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
            throw DuskCryptoException.KeysetUnavailable.fromKey(cause = error)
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
    fun openAndroidKeyset(context: Context, keysetName: String = DEFAULT_KEYSET_NAME): KeysetHandle =
        openAndroidKeyset(context, keysetName, PREF_FILE_NAME, ANDROID_MASTER_KEY_URI)

    /**
     * 按显式偏好文件名与主密钥 URI 打开密钥集。
     *
     * 供会话层对非主进程做存储隔离；主进程仍通过公开重载使用默认常量，保持原有密钥集兼容。
     */
    internal fun openAndroidKeyset(
        context: Context,
        keysetName: String,
        prefFileName: String,
        masterKeyUri: String,
    ): KeysetHandle {
        ensureRegistered()
        return try {
            AndroidKeysetManager.Builder()
                .withSharedPref(context, keysetName, prefFileName)
                .withKeyTemplate(KeyTemplates.get("AES256_GCM"))
                .withMasterKeyUri(masterKeyUri)
                .build()
                .keysetHandle
        } catch (error: GeneralSecurityException) {
            throw DuskCryptoException.KeysetUnavailable.fromKey(cause = error, context = context)
        } catch (error: IOException) {
            throw DuskCryptoException.KeysetUnavailable.fromKey(cause = error, context = context)
        }
    }

    /** 默认密钥集名称。 */
    const val DEFAULT_KEYSET_NAME: String = "dusk_secret_keyset"

    /** 密钥集偏好文件名。 */
    const val PREF_FILE_NAME: String = "dusk_crypto_prefs"

    /** Android Keystore 主密钥 URI，指向应用私有 Keystore 条目。 */
    const val ANDROID_MASTER_KEY_URI: String = "android-keystore://dusk_master_key"
}
