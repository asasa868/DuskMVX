/**
 * @projectName com.lzq.dusk.session
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13 05:35
 * @version 2.4.0
 * @description: 加密 Cookie 会话工厂
 *
 * 复用 storage 的 DataStore 键值存储与 Tink 密钥集约定：会话密文落盘，
 * 密钥集由 Android Keystore 托管，密钥集名称随会话存储名称隔离。
 */
package com.lzq.dusk.session

import android.content.Context
import androidx.annotation.AnyThread
import com.google.crypto.tink.KeysetHandle
import com.lzq.dusk.core.i18n.DuskErrorText
import com.lzq.dusk.core.system.DuskProcessDetector
import com.lzq.dusk.core.system.DuskProcessIdentity
import com.lzq.dusk.session.crypto.DuskSessionKeyset
import com.lzq.dusk.storage.crypto.DuskTink
import com.lzq.dusk.storage.keyvalue.DataStoreKeyValueStore
import com.lzq.dusk.storage.keyvalue.EncryptedKeyValueStore
import com.lzq.dusk.storage.plugin.DuskStorageRuntime
import kotlinx.coroutines.CoroutineScope

/**
 * 加密 Cookie 会话入口。
 *
 * 进程边界：主进程保持原有 DataStore 路径与 `${name}_keyset` 密钥集名称；
 * 明确非主进程同时隔离 DataStore 目录、密钥集名称、偏好文件与 Keystore 主密钥别名；
 * 无法判定进程名时回退主进程。会话实例本身只在创建它的进程内共享，不提供跨进程同步。
 * 宿主自定义 DataStore 工厂时，跨进程文件隔离由宿主负责。
 *
 * 线程边界：[encrypted] 可跨线程调用，每次返回独立内存容器；首次打开 Android Keystore 与 DataStore
 * 可能阻塞，阻塞敏感路径可由宿主调度到后台线程。返回的 [DuskCookieJar] 可在同一进程内跨线程共享。
 */
@AnyThread
object DuskSession {
    /**
     * 创建默认加密会话容器。
     *
     * 底层使用独立的 Preferences DataStore（按 [name] 区分），外层包一层 Tink AEAD；
     * 密钥集沿用 storage 的 Android Keystore 托管方式，并按 [name] 派生独立密钥集名称。
     *
     * @param context 宿主上下文，内部只保留应用上下文。
     * @param scope 异步落盘使用的作用域，推荐与应用同生命周期。
     * @param name 会话存储名称，同时决定 DataStore 文件名与密钥集名称。
     */
    fun encrypted(context: Context, scope: CoroutineScope, name: String = "dusk.cookies"): DuskCookieJar {
        requireValidName(context, name)
        val application = context.applicationContext ?: context
        val processIdentity = DuskProcessDetector.resolve(application)
        val store = DataStoreKeyValueStore(
            DuskStorageRuntime.dataStoreForProcess(application, name, processIdentity),
        )
        val keysetSpec = DuskSessionKeyset.resolve(name, processIdentity)
        val keyset = DuskTink.openAndroidKeyset(
            application,
            keysetSpec.keysetName,
            keysetSpec.prefFileName,
            keysetSpec.masterKeyUri,
        )
        return DuskCookieJar(EncryptedKeyValueStore(store, keyset), scope)
    }

    /**
     * 使用注入的内存密钥集创建同路径会话，供 Robolectric 覆盖加密读写与进程路径隔离。
     *
     * Android Keystore 在 Robolectric 中不可用，生产入口仍固定使用 Android Keystore。
     */
    internal fun encryptedWithKeyset(
        context: Context,
        scope: CoroutineScope,
        name: String,
        processIdentity: DuskProcessIdentity,
        keyset: KeysetHandle,
    ): DuskCookieJar {
        requireValidName(context, name)
        val application = context.applicationContext ?: context
        val store = DataStoreKeyValueStore(
            DuskStorageRuntime.dataStoreForProcess(application, name, processIdentity),
        )
        return DuskCookieJar(EncryptedKeyValueStore(store, keyset), scope)
    }

    private fun requireValidName(context: Context, name: String) {
        require(name.isNotBlank()) {
            DuskErrorText.resolveKey(context, "dusk_error_session_storage_name_must_not_blank")
        }
    }
}
