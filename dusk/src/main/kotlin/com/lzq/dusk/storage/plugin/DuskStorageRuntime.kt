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
import androidx.room.RoomDatabase
import java.io.File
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
            options = value
            cachedStore = null
        }
    }

    /** 返回默认键值存储，首次调用时才创建并缓存。 */
    fun keyValueStore(context: Context): KeyValueStore = synchronized(lock) {
        cachedStore ?: createStore(context).also { cachedStore = it }
    }

    /** 创建或返回指定名称的 DataStore。 */
    fun dataStore(context: Context, name: String = DEFAULT_DATA_STORE_NAME): DataStore<Preferences> {
        val current = options()
        current?.dataStoreFactory?.let { return it(context, name) }
        val file = File(File(context.filesDir, "dusk"), "$name.preferences_pb")
        file.parentFile?.mkdirs()
        return PreferenceDataStoreFactory.create { file }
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
    fun <T : RoomDatabase> configureRoom(
        builder: RoomDatabase.Builder<T>,
        isDebug: Boolean,
        allowMainThreadQueries: Boolean = false,
        fallbackToDestructiveMigration: Boolean = false,
    ): RoomDatabase.Builder<T> {
        val current = options() ?: throw IllegalStateException("Storage 插件尚未安装")
        val mainThreadAllowed = isDebug && current.allowMainThreadQueriesInDebug && allowMainThreadQueries
        return DuskRoomFactory.configure(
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
    }

    /** 清空登记表与缓存，供插件回滚与测试隔离使用。 */
    fun reset() {
        synchronized(lock) {
            options = null
            cachedStore = null
            creations.set(0)
        }
    }

    private fun createStore(context: Context): KeyValueStore {
        creations.incrementAndGet()
        options?.keyValueStoreFactory?.let { return it() }
        return DataStoreKeyValueStore(dataStore(context))
    }
}
