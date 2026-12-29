/**
 * @projectName com.lzq.dusk.storage
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 22:38
 * @version 2.0.0
 * @description: 存储内置懒插件
 *
 * 默认随 `STARTUP` 阶段登记，安装动作只冻结默认策略与安全守卫，
 * 不打开 DataStore、不创建 Room、不触碰磁盘，满足「冷启 0 次磁盘/SQLite 打开」。
 */
package com.lzq.dusk.storage.plugin

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.room.RoomDatabase
import com.lzq.dusk.core.i18n.DuskErrorText
import com.lzq.dusk.core.plugin.BuiltInPluginIds
import com.lzq.dusk.core.plugin.DuskPlugin
import com.lzq.dusk.core.plugin.DuskPluginContext
import com.lzq.dusk.storage.keyvalue.KeyValueStore
import com.lzq.dusk.storage.room.DuskJournalMode

/**
 * 存储插件配置。
 *
 * 配置对象不是线程安全对象，安装前只能在单一线程串行修改；安装时复制为不可变的
 * [DuskStorageOptions]，之后修改不会影响运行时。
 */
class StorageConfig {
    /** 是否启用 Release 安全守卫，空值表示跟随 `Core.debug` 自动推导。 */
    var enforceReleaseSafety: Boolean? = null

    /** 调试构建是否允许主线程查询，默认允许。 */
    var allowMainThreadQueriesInDebug: Boolean = true

    /** 默认 Room 日志模式。 */
    var defaultJournalMode: DuskJournalMode = DuskJournalMode.WAL

    /** 自动关闭超时毫秒数，零表示不自动关闭。 */
    var autoCloseTimeoutMillis: Long = 0L

    /** 宿主自定义键值存储工厂；框架不会重写其跨进程路径与锁策略。 */
    var keyValueStoreFactory: (() -> KeyValueStore)? = null

    /** 宿主自定义 DataStore 工厂；名称原样传入，跨进程隔离由宿主负责。 */
    var dataStoreFactory: ((Context, String) -> DataStore<Preferences>)? = null

    /** 宿主自定义 Room 构建器工厂；多进程访问模型由宿主负责。 */
    var roomBuilderFactory: ((Context, Class<*>, String) -> RoomDatabase.Builder<*>)? = null

    /** 宿主注入 SQLiteDriver 的安装器。 */
    var sqliteDriverInstaller: ((RoomDatabase.Builder<*>) -> Unit)? = null

    /** 冻结为不可变策略。 */
    internal fun snapshot(enforceSafety: Boolean): DuskStorageOptions {
        require(autoCloseTimeoutMillis >= 0L) {
            DuskErrorText.resolveKey("dusk_error_storage_auto_close_timeout_must_not_negative")
        }
        return DuskStorageOptions(
            enforceReleaseSafety = enforceSafety,
            allowMainThreadQueriesInDebug = allowMainThreadQueriesInDebug,
            defaultJournalMode = defaultJournalMode,
            autoCloseTimeoutMillis = autoCloseTimeoutMillis,
            keyValueStoreFactory = keyValueStoreFactory,
            dataStoreFactory = dataStoreFactory,
            roomBuilderFactory = roomBuilderFactory,
            sqliteDriverInstaller = sqliteDriverInstaller,
        )
    }
}

/** 内置存储插件；遵循 [DuskPlugin] 的跨线程安装契约，安装时只冻结策略，不打开 DataStore 或 Room。 */
object StoragePlugin : DuskPlugin<StorageConfig> {
    override val id: String = BuiltInPluginIds.STORAGE

    override val dependencies: Set<String> = setOf(BuiltInPluginIds.CORE)

    override fun createConfig(): StorageConfig = StorageConfig()

    override fun install(context: DuskPluginContext, config: StorageConfig) {
        val enforceSafety = config.enforceReleaseSafety ?: !context.container.isDebug
        DuskStorageRuntime.install(config.snapshot(enforceSafety), context.application)
        context.onRollback { DuskStorageRuntime.reset() }
    }
}
