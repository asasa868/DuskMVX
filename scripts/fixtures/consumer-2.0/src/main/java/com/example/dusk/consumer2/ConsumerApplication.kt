/**
 * @projectName com.example.dusk.consumer2
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 10:00
 * @version 2.0.0
 * @description: 外部消费夹具应用入口
 *
 * 演示 1.x 三层 Application 叠层迁移为单层 `DuskApplication`：只增量覆盖需要的插件，
 * 其余内置能力保留框架安全默认值；会话键值存储走 DataStore + Google Tink 加密装饰器。
 */
package com.example.dusk.consumer2

import com.lzq.dusk.Dusk
import com.lzq.dusk.DuskApplication
import com.lzq.dusk.core.plugin.DuskConfiguration
import com.lzq.dusk.core.plugin.builtin.LogLevel
import com.lzq.dusk.core.plugin.builtin.LoggingPlugin
import com.lzq.dusk.put
import com.lzq.dusk.storage.plugin.DuskStorageRuntime
import com.lzq.dusk.storage.crypto.DuskTink
import com.lzq.dusk.storage.keyvalue.EncryptedKeyValueStore
import com.lzq.dusk.storage.keyvalue.KeyValueStore
import kotlinx.coroutines.runBlocking

/** 单层应用入口：不写任何 `install` 也会装载全部内置插件。 */
class ConsumerApplication : DuskApplication() {
    // region snippet:migration.application
    /**
     * 只覆盖日志插件，Core / Crash / Network / Storage / WebView 全部沿用默认值。
     *
     * 1.x 的 `RootApplication`、`BaseApplication` 与 `DawnBridge.init` 已全部移除。
     */
    override fun configureDusk(builder: DuskConfiguration.Builder) {
        builder.apply {
            install(LoggingPlugin) {
                enabled = false
                globalTag = "DuskConsumer"
                minLevel = LogLevel.INFO
            }
        }
    }
    // endregion

    /** 加密会话存储，供页面装配依赖使用。 */
    lateinit var sessionStore: KeyValueStore
        private set

    override fun onCreate() {
        super.onCreate()
        // region snippet:migration.storage-tink
        // DataStore 提供明文键值存储，Tink 装饰器负责加解密；二者都由 Storage 插件按需创建。
        val plainStore = DuskStorageRuntime.keyValueStore(this)
        val encryptedStore = EncryptedKeyValueStore(
            delegate = plainStore,
            keysetHandle = DuskTink.openAndroidKeyset(this, "consumer_session"),
        )
        runBlocking { encryptedStore.write("session", "demo-token") }
        // endregion
        sessionStore = encryptedStore
        Dusk.put<KeyValueStore>(encryptedStore)
    }
}
