/**
 * @projectName com.lzq.dusk.storage
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 22:30
 * @version 2.0.0
 * @description: 内置存储插件的运行时登记表
 *
 * `Storage` 插件安装时只冻结默认策略与安全守卫，绝不创建 DataStore、打开 SQLite；
 * 存储实例在首次取用时才创建，因此 [storeCreations] 可直接断言冷启动零打开。
 */
package com.lzq.dusk.storage.plugin

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.room.ExperimentalRoomApi
import androidx.room.RoomDatabase
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import com.lzq.dusk.storage.keyvalue.DataStoreKeyValueStore
import com.lzq.dusk.storage.keyvalue.KeyValueStore
import com.lzq.dusk.storage.room.DuskJournalMode
import com.lzq.dusk.storage.room.DuskRoomFactory
import com.lzq.dusk.storage.room.DuskRoomSafetyConfig

/**
 * 冻结后的存储策略。
 *
 * @param enforceReleaseSafety 是否启用 Release 安全守卫。
 * @param allowMainThreadQueriesInDebug 调试构建是否允许主线程查询。
 * @param defaultJournalMode 默认 Room 日志模式。
 * @param autoCloseTimeoutMillis 自动关闭超时，零表示不自动关闭。
 * @param keyValueStoreFactory 宿主自定义键值存储工厂。
 * @param dataStoreFactory 宿主自定义 DataStore 工厂。
 * @param roomBuilderFactory 宿主自定义 Room 构建器工厂。
 * @param sqliteDriverInstaller 宿主注入 SQLiteDriver 的安装器。
 */
class DuskStorageOptions(
    val enforceReleaseSafety: Boolean,
    val allowMainThreadQueriesInDebug: Boolean,
    val defaultJournalMode: DuskJournalMode,
    val autoCloseTimeoutMillis: Long,
    val keyValueStoreFactory: (() -> KeyValueStore)?,
    val dataStoreFactory: ((Context, String) -> DataStore<Preferences>)?,
    val roomBuilderFactory: ((Context, Class<*>, String) -> RoomDatabase.Builder<*>)?,
    val sqliteDriverInstaller: ((RoomDatabase.Builder<*>) -> Unit)?,
)

/** 存储能力运行时登记表。 */
object DuskStorageRuntime {
    /** 默认 DataStore 名称。 */
    const val DEFAULT_DATA_STORE_NAME: String = "dusk_preferences"

    private val lock = Any()
    private var options: DuskStorageOptions? = null
    private var cachedStore: KeyValueStore? = null
    private val dataStores = HashMap<DataStoreKey, DataStore<Preferences>>()
    private val creations = AtomicInteger(0)

    /** 是否已由插件完成策略冻结。 */
    val isInstalled: Boolean
        get() = synchronized(lock) { options != null }

    /** 已创建的键值存储实例数量，冷启动必须为零。 */
    val storeCreations: Int
        get() = creations.get()

    /** 返回冻结后的策略，未安装时为空。 */
    fun options(): DuskStorageOptions? = synchronized(lock) { options }

    /** 冻结插件配置，不创建任何存储实例。 */
    internal fun install(value: DuskStorageOptions) {
        synchronized(lock) {
            // 策略可能更换工厂，旧缓存必须丢弃，否则新配置读到的仍是旧实例。
            options = value
            cachedStore = null
            dataStores.clear()
        }
    }

    /** 返回默认键值存储，首次调用时才创建并缓存。 */
    fun keyValueStore(context: Context): KeyValueStore = synchronized(lock) {
        cachedStore ?: createStore(context).also { cachedStore = it }
    }

    /**
     * 创建或返回指定名称的 DataStore。
     *
     * 同一进程内同名只允许存在一个活跃实例：DataStore 对同一文件重复创建会在读取时
     * 抛出 `IllegalStateException`，因此按名称、宿主上下文与工厂来源缓存实例。
     */
    fun dataStore(context: Context, name: String = DEFAULT_DATA_STORE_NAME): DataStore<Preferences> {
        val host = context.applicationContext ?: context
        return synchronized(lock) {
            val factory = options?.dataStoreFactory
            val key = DataStoreKey(context = host, name = name, factoryId = factory?.let(System::identityHashCode))
            dataStores.getOrPut(key) {
                factory?.invoke(host, name) ?: createDefaultDataStore(host, name)
            }
        }
    }

    /** 创建宿主数据库的 Room 构建器，未配置工厂时给出明确错误。 */
    fun roomBuilder(context: Context, databaseClass: Class<out RoomDatabase>, name: String): RoomDatabase.Builder<*> {
        val factory = options()?.roomBuilderFactory
            ?: throw IllegalStateException("未配置 Room 构建器工厂：请在 Storage 插件中设置 roomBuilderFactory")
        return factory(context, databaseClass, name)
    }

    /**
     * 应用默认日志模式、安全守卫与 SQLiteDriver 扩展点。
     *
     * @param allowMainThreadQueries 宿主是否请求主线程查询，仅调试构建可放开。
     */
    @OptIn(ExperimentalRoomApi::class)
    fun <T : RoomDatabase> configureRoom(
        builder: RoomDatabase.Builder<T>,
        isDebug: Boolean,
        allowMainThreadQueries: Boolean = false,
        fallbackToDestructiveMigration: Boolean = false,
    ): RoomDatabase.Builder<T> {
        val current = options() ?: throw IllegalStateException("Storage 插件尚未安装")
        val mainThreadAllowed = isDebug && current.allowMainThreadQueriesInDebug && allowMainThreadQueries
        val configured = DuskRoomFactory.configure(
            builder = builder,
            config = DuskRoomSafetyConfig(
                isDebug = isDebug,
                enforceReleaseSafety = current.enforceReleaseSafety,
                allowMainThreadQueries = mainThreadAllowed,
                fallbackToDestructiveMigration = fallbackToDestructiveMigration,
                journalMode = current.defaultJournalMode,
            ),
            sqliteDriverInstaller = current.sqliteDriverInstaller,
        )
        // 自动关闭是存储插件级配置，零表示常驻；只有正数才落到 Room Builder。
        if (current.autoCloseTimeoutMillis > 0L) {
            configured.setAutoCloseTimeout(current.autoCloseTimeoutMillis, TimeUnit.MILLISECONDS)
        }
        return configured
    }

    /** 清空登记表与缓存，供插件回滚与测试隔离使用。 */
    fun reset() {
        synchronized(lock) {
            options = null
            cachedStore = null
            dataStores.clear()
            creations.set(0)
        }
    }

    private fun createStore(context: Context): KeyValueStore {
        creations.incrementAndGet()
        options?.keyValueStoreFactory?.let { return it() }
        return DataStoreKeyValueStore(dataStore(context))
    }

    /** 创建框架默认的 Preferences DataStore，文件固定在 `filesDir/dusk/<name>.preferences_pb`。 */
    private fun createDefaultDataStore(context: Context, name: String): DataStore<Preferences> {
        val file = File(File(context.filesDir, "dusk"), "$name.preferences_pb")
        file.parentFile?.mkdirs()
        return PreferenceDataStoreFactory.create { file }
    }

    /** DataStore 缓存键：名称相同但宿主或工厂不同时必须各自独立。 */
    private data class DataStoreKey(
        val context: Context,
        val name: String,
        val factoryId: Int?,
    )
}
