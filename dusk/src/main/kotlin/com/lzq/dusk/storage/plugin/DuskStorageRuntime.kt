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

import android.app.Application
import android.content.Context
import androidx.annotation.AnyThread
import androidx.annotation.WorkerThread
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.room.ExperimentalRoomApi
import androidx.room.RoomDatabase
import com.lzq.dusk.core.i18n.DuskErrorText
import com.lzq.dusk.core.plugin.builtin.DuskLog
import com.lzq.dusk.core.system.DuskProcessDetector
import com.lzq.dusk.core.system.DuskProcessIdentity
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import com.lzq.dusk.storage.keyvalue.DataStoreKeyValueStore
import com.lzq.dusk.storage.keyvalue.KeyValueStore
import com.lzq.dusk.storage.room.DuskJournalMode
import com.lzq.dusk.storage.room.DuskRoomFactory
import com.lzq.dusk.storage.room.DuskRoomSafetyConfig

/**
 * 冻结后的存储策略。
 *
 * 构造后不可变，可跨线程读取；安装时由 [StoragePlugin] 生成并交由运行时冻结。
 *
 * @param enforceReleaseSafety 是否启用 Release 安全守卫。
 * @param allowMainThreadQueriesInDebug 调试构建是否允许主线程查询。
 * @param defaultJournalMode 默认 Room 日志模式。
 * @param autoCloseTimeoutMillis 自动关闭超时，零表示不自动关闭。
 * @param keyValueStoreFactory 宿主自定义键值存储工厂；框架不重写其进程路径隔离。
 * @param dataStoreFactory 宿主自定义 DataStore 工厂；名称原样传入，跨进程隔离由宿主负责。
 * @param roomBuilderFactory 宿主自定义 Room 构建器工厂；跨进程访问与多实例失效由宿主负责。
 * @param sqliteDriverInstaller 宿主注入 SQLiteDriver 的安装器。
 */
@AnyThread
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

/**
 * 存储能力运行时登记表。
 *
 * 线程边界：实例缓存、登记表与关闭屏障在进程内串行协调，公开查询、获取与重置入口可跨线程调用；
 * DataStore 写入由各自内部作用域执行。Room Builder 不是线程安全对象，[roomBuilder] 的返回值与
 * [configureRoom] 的入参必须由单一线程串行持有；[debugTables] 与 [debugRows] 同步读取 Room，要求后台线程。
 * 进程边界：默认存储按当前进程隔离，主进程沿用 `filesDir/dusk/<name>.preferences_pb`；
 * 明确非主进程使用 `filesDir/dusk/process-<sanitized>/<name>.preferences_pb`；
 * 无法识别进程名时回退主进程路径。宿主自定义工厂不会被框架重写。
 */
object DuskStorageRuntime {
    /** 默认 DataStore 名称。 */
    const val DEFAULT_DATA_STORE_NAME: String = "dusk_preferences"

    /** 旧调试读取单个文本单元格的最大字符数。 */
    internal const val DEBUG_CELL_MAX_CHARS: Int = 1024

    private const val DATA_STORE_CLOSE_TIMEOUT_MILLIS: Long = 2_000L
    private const val DATA_STORE_DIRECTORY: String = "dusk"
    private const val TAG_LOG: String = "DuskStorageRuntime"

    private val lock = Any()
    private val cleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var options: DuskStorageOptions? = null
    private var cachedStore: KeyValueStore? = null
    private val dataStores = HashMap<DataStoreKey, DataStore<Preferences>>()
    private val defaultStoreScopes = HashMap<DataStoreKey, CoroutineScope>()
    private val closingStores = HashMap<DataStoreKey, CompletableDeferred<Unit>>()
    private val databases = LinkedHashMap<String, RoomDatabase>()
    private val creations = AtomicInteger(0)
    private var configurationGeneration: Long = 0L
    private var processIdentity: DuskProcessIdentity? = null

    /** 是否已由插件完成策略冻结。 */
    @get:AnyThread
    val isInstalled: Boolean
        get() = synchronized(lock) { options != null }

    /** 已创建的键值存储实例数量，冷启动必须为零。 */
    @get:AnyThread
    val storeCreations: Int
        get() = creations.get()

    /** 返回冻结后的策略，未安装时为空。 */
    @AnyThread
    fun options(): DuskStorageOptions? = synchronized(lock) { options }

    /**
     * 冻结插件配置，不创建任何存储实例。
     *
     * @param value 冻结后的存储策略。
     * @param application 宿主应用上下文，用于识别当前进程。
     * @param processIdentity 显式进程判定，供内部测试与受控装配覆盖。
     */
    @AnyThread
    internal fun install(
        value: DuskStorageOptions,
        application: Application? = null,
        processIdentity: DuskProcessIdentity? = null,
    ) {
        val resolvedIdentity = processIdentity ?: application?.let(DuskProcessDetector::resolve)
        val closing = synchronized(lock) {
            // 策略可能更换工厂，旧缓存必须丢弃，否则新配置读到的仍是旧实例；
            // 框架创建的默认 DataStore 要先取消内部作用域，释放同名文件占用。
            val pending = closeDefaultDataStoresLocked()
            options = value
            this.processIdentity = resolvedIdentity
            cachedStore = null
            dataStores.clear()
            configurationGeneration += 1
            pending
        }
        closing.forEach(::scheduleClose)
    }

    /**
     * 返回默认键值存储，首次调用时才创建并缓存。
     *
     * 可跨线程调用；首次创建可能在调用线程初始化 DataStore 目录，阻塞敏感路径可由宿主放到后台线程。
     */
    @AnyThread
    fun keyValueStore(context: Context): KeyValueStore = synchronized(lock) {
        cachedStore ?: createStore(context).also { cachedStore = it }
    }

    /**
     * 创建或返回指定名称的 DataStore。
     *
     * 同一进程内同名只允许存在一个活跃实例：DataStore 对同一文件重复创建会在读取时
     * 抛出 `IllegalStateException`，因此按名称、宿主上下文、工厂来源与进程隔离段缓存实例。
     * 主进程默认文件保持 `filesDir/dusk/<name>.preferences_pb`，非主进程自动切到独立子目录。
     * 可跨线程调用；首次创建可能触碰文件目录，之后读写由 DataStore 内部作用域调度。
     */
    @AnyThread
    fun dataStore(context: Context, name: String = DEFAULT_DATA_STORE_NAME): DataStore<Preferences> =
        dataStoreInternal(context, name, currentProcessIdentity(context))

    /** 按显式进程判定创建 DataStore，供会话装配与进程隔离测试复用。 */
    @AnyThread
    internal fun dataStoreForProcess(
        context: Context,
        name: String,
        processIdentity: DuskProcessIdentity,
    ): DataStore<Preferences> = dataStoreInternal(context, name, processIdentity)

    /** 返回默认 DataStore 的最终文件路径；主进程与未知回退保持旧路径。 */
    @AnyThread
    internal fun defaultDataStoreFile(
        context: Context,
        name: String,
        processIdentity: DuskProcessIdentity,
    ): File {
        val root = File(context.filesDir, DATA_STORE_DIRECTORY)
        val parent = if (processIdentity.isMainProcess) {
            root
        } else {
            File(root, DuskProcessDetector.sanitizedProcessDirectoryName(processIdentity.processName))
        }
        return File(parent, "$name.preferences_pb")
    }

    private fun dataStoreInternal(
        context: Context,
        name: String,
        processIdentity: DuskProcessIdentity,
    ): DataStore<Preferences> {
        val host = context.applicationContext ?: context
        return synchronized(lock) {
            val factory = options?.dataStoreFactory
            val key = DataStoreKey(
                context = host,
                name = name,
                factoryId = factory?.let(System::identityHashCode),
                processScope = processIdentity.isolationKey,
            )
            dataStores.getOrPut(key) {
                if (factory != null) {
                    factory.invoke(host, name)
                } else {
                    val closing = closingStores[key]
                    if (closing == null) {
                        createDefaultDataStore(host, name, processIdentity, key)
                    } else {
                        val expectedGeneration = configurationGeneration
                        AwaitingDefaultDataStore(closing) {
                            createDefaultDataStore(host, name, processIdentity, key, expectedGeneration)
                        }
                    }
                }
            }
        }
    }

    private fun currentProcessIdentity(context: Context): DuskProcessIdentity =
        synchronized(lock) { processIdentity } ?: DuskProcessDetector.resolve(context)

    /**
     * 登记一个已打开的数据库，调试能力据此枚举表与行。
     *
     * 持有强引用，避免调试期间数据库被回收；[reset] 时统一清空。
     * 同名重复登记以最后一次为准。
     */
    @AnyThread
    fun registerDatabase(name: String, database: RoomDatabase) {
        require(name.isNotBlank()) { DuskErrorText.resolveKey("dusk_error_storage_database_name_must_not_blank") }
        synchronized(lock) { databases[name] = database }
    }

    /** 已创建的 DataStore 只读快照：名称 → 实例，供调试枚举；不会触发新实例创建。 */
    @AnyThread
    internal fun dataStoreSnapshot(): Map<String, DataStore<Preferences>> = synchronized(lock) {
        dataStores.entries
            .sortedBy { it.key.name }
            .associate { (key, store) -> key.name to store }
    }

    /** 已登记数据库的只读快照：名称 → 实例，按名称排序。 */
    @AnyThread
    internal fun databaseSnapshot(): Map<String, RoomDatabase> = synchronized(lock) {
        databases.toSortedMap()
    }

    /**
     * 调试用：枚举已登记数据库的业务表。
     *
     * Room 类型只出现在存储侧，调试包只消费字符串结果，公开 API 不暴露 `androidx.room`。
     */
    @WorkerThread
    internal fun debugTables(name: String): List<String> {
        val database = databaseSnapshot()[name] ?: return emptyList()
        // 已关闭的数据库不重开，避免只读观测触发建库或迁移。
        if (!database.isOpen) return emptyList()
        return queryBusinessTables(database)
    }

    /**
     * 调试用：读取指定表的前 [limit] 行，BLOB 只返回字节数，NULL 返回 `null` 文本。
     *
     * 只读读取已打开实例；超长文本在 SQL 侧截断到 [DEBUG_CELL_MAX_CHARS] 个字符，
     * 避免把大字段整块装入内存。
     */
    @WorkerThread
    internal fun debugRows(name: String, table: String, limit: Int): List<Map<String, String?>> {
        val database = databaseSnapshot()[name] ?: return emptyList()
        if (!database.isOpen) return emptyList()
        val bounded = limit.coerceIn(1, 500)
        if (table !in queryBusinessTables(database)) return emptyList()
        val identifier = quoteIdentifier(table)
        val columns = queryColumns(database, identifier)
        if (columns.isEmpty()) return emptyList()
        // 在数据库侧计算 BLOB 长度并截断文本，游标窗口只承载有界字符串。
        val projection = columns.joinToString(", ") { column ->
            val quoted = quoteIdentifier(column)
            "CASE WHEN typeof($quoted) = 'blob' THEN '<BLOB ' || length($quoted) || ' bytes>'" +
                " ELSE substr(CAST($quoted AS TEXT), 1, ${DEBUG_CELL_MAX_CHARS + 1}) END AS $quoted"
        }
        return database.openHelper.readableDatabase
            .query("SELECT $projection FROM $identifier LIMIT $bounded")
            .use { cursor ->
                val names = cursor.columnNames
                buildList {
                    while (cursor.moveToNext()) {
                        add(
                            names.associateWith { column ->
                                val index = cursor.getColumnIndexOrThrow(column)
                                if (cursor.isNull(index)) "null" else clipCell(cursor.getString(index))
                            },
                        )
                    }
                }
            }
    }

    private fun queryBusinessTables(database: RoomDatabase): List<String> =
        database.openHelper.readableDatabase
            .query(
                "SELECT name FROM sqlite_master WHERE type='table'" +
                    " AND name NOT LIKE 'sqlite_%' AND name NOT LIKE 'room_%' ORDER BY name",
            )
            .use { cursor ->
                buildList {
                    while (cursor.moveToNext()) add(cursor.getString(0))
                }
            }

    private fun queryColumns(database: RoomDatabase, identifier: String): List<String> =
        database.openHelper.readableDatabase
            .query("SELECT * FROM $identifier LIMIT 0")
            .use { it.columnNames.toList() }

    private fun clipCell(value: String?): String {
        val text = value ?: return "null"
        return if (text.length > DEBUG_CELL_MAX_CHARS) text.take(DEBUG_CELL_MAX_CHARS) else text
    }

    private fun quoteIdentifier(name: String): String = "\"" + name.replace("\"", "\"\"") + "\""

    /**
     * 创建宿主数据库的 Room 构建器，未配置工厂时给出明确错误。
     *
     * 本方法可跨线程读取冻结策略；返回的 Builder 不是线程安全对象，必须由单一线程串行使用。
     */
    @AnyThread
    fun roomBuilder(context: Context, databaseClass: Class<out RoomDatabase>, name: String): RoomDatabase.Builder<*> {
        val factory = options()?.roomBuilderFactory
            ?: throw IllegalStateException(
                DuskErrorText.resolveKey(context, "dusk_error_storage_room_builder_not_configured"),
            )
        return factory(context, databaseClass, name)
    }

    /**
     * 应用默认日志模式、安全守卫与 SQLiteDriver 扩展点。
     *
     * 本方法可跨线程读取冻结策略；入参与返回的 Room Builder 不是线程安全对象，必须由单一线程串行配置。
     *
     * @param allowMainThreadQueries 宿主是否请求主线程查询，仅调试构建可放开。
     */
    @OptIn(ExperimentalRoomApi::class)
    @AnyThread
    fun <T : RoomDatabase> configureRoom(
        builder: RoomDatabase.Builder<T>,
        isDebug: Boolean,
        allowMainThreadQueries: Boolean = false,
        fallbackToDestructiveMigration: Boolean = false,
    ): RoomDatabase.Builder<T> {
        val current = options()
            ?: throw IllegalStateException(DuskErrorText.resolveKey("dusk_error_storage_plugin_not_installed"))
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

    /**
     * 清空登记表与缓存，供插件回滚与测试隔离使用。
     *
     * 框架创建的默认 DataStore 会连同内部作用域一起取消，关闭等待在后台完成；
     * 同名文件重开时先等待关闭，避免两个活跃实例冲突。宿主自定义工厂返回的实例由宿主自行管理生命周期。
     */
    @AnyThread
    fun reset() {
        val closing = synchronized(lock) {
            val pending = closeDefaultDataStoresLocked()
            options = null
            processIdentity = null
            cachedStore = null
            dataStores.clear()
            databases.clear()
            creations.set(0)
            configurationGeneration += 1
            pending
        }
        closing.forEach(::scheduleClose)
    }

    /** 取消默认 DataStore 作用域并登记关闭屏障；真正的等待交给后台收口。 */
    private fun closeDefaultDataStoresLocked(): List<PendingStoreClose> {
        if (defaultStoreScopes.isEmpty()) return emptyList()
        val pending = defaultStoreScopes.map { (key, scope) ->
            val completion = CompletableDeferred<Unit>()
            closingStores[key] = completion
            PendingStoreClose(key, scope, completion)
        }
        defaultStoreScopes.clear()
        pending.forEach { it.scope.cancel() }
        return pending
    }

    private fun scheduleClose(close: PendingStoreClose) {
        cleanupScope.launch {
            val result = runCatching {
                joinDefaultStoreScopes(listOf(close.scope), DATA_STORE_CLOSE_TIMEOUT_MILLIS).getOrThrow()
            }
            if (result.isSuccess) {
                close.completion.complete(Unit)
                synchronized(lock) {
                    if (closingStores[close.key] === close.completion) closingStores.remove(close.key)
                }
            } else {
                val error = result.exceptionOrNull()
                    ?: IllegalStateException(
                        DuskErrorText.resolveKey(
                            close.key.context,
                            "dusk_error_storage_default_datastore_close_failed",
                        ),
                    )
                DuskLog.w(TAG_LOG, "默认 DataStore 关闭失败，保留关闭屏障：${error.javaClass.simpleName}", error)
                close.completion.completeExceptionally(error)
            }
        }
    }

    /** 仅测试等待后台关闭；生产路径由同文件重开时的等待式 DataStore 自动衔接。 */
    internal suspend fun awaitPendingClosures() {
        val pending = synchronized(lock) { closingStores.values.toList() }
        pending.forEach { it.await() }
    }

    private fun createStore(context: Context): KeyValueStore {
        creations.incrementAndGet()
        options?.keyValueStoreFactory?.let { return it() }
        return DataStoreKeyValueStore(dataStore(context))
    }

    /** 创建框架默认的 Preferences DataStore，按进程判定落到主进程或隔离子目录。 */
    private fun createDefaultDataStore(
        context: Context,
        name: String,
        processIdentity: DuskProcessIdentity,
        key: DataStoreKey,
        expectedGeneration: Long? = null,
    ): DataStore<Preferences> {
        val file = defaultDataStoreFile(context, name, processIdentity)
        file.parentFile?.mkdirs()
        // 使用可控作用域，重装/重置时取消旧实例，避免同名文件被判为多个活跃 DataStore。
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        synchronized(lock) {
            if (expectedGeneration != null && expectedGeneration != configurationGeneration) {
                scope.cancel()
                throw IllegalStateException(
                    DuskErrorText.resolveKey(
                        context,
                        "dusk_error_storage_configuration_reset_discard_stale_datastore",
                    ),
                )
            }
            defaultStoreScopes[key] = scope
        }
        return try {
            PreferenceDataStoreFactory.create(scope = scope) { file }
        } catch (error: Throwable) {
            synchronized(lock) {
                if (defaultStoreScopes[key] === scope) defaultStoreScopes.remove(key)
            }
            scope.cancel()
            throw error
        }
    }

    /** DataStore 缓存键：名称相同但宿主、工厂或进程隔离段不同时必须各自独立。 */
    private data class DataStoreKey(
        val context: Context,
        val name: String,
        val factoryId: Int?,
        val processScope: String?,
    )

    private class PendingStoreClose(
        val key: DataStoreKey,
        val scope: CoroutineScope,
        val completion: CompletableDeferred<Unit>,
    )
}

/** 等待同名默认 DataStore 关闭后，再在首次访问时创建替代实例；内部以互斥量协调，可跨线程访问。 */
@AnyThread
internal class AwaitingDefaultDataStore(
    private val ready: Deferred<Unit>,
    private val create: () -> DataStore<Preferences>,
) : DataStore<Preferences> {
    private val mutex = Mutex()

    @Volatile
    private var delegate: DataStore<Preferences>? = null

    override val data: Flow<Preferences> = flow {
        emitAll(delegate().data)
    }

    override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
        delegate().updateData(transform)

    private suspend fun delegate(): DataStore<Preferences> {
        delegate?.let { return it }
        return mutex.withLock {
            delegate ?: ready.await().let { create() }.also { delegate = it }
        }
    }
}

/** 等待默认 DataStore 作用域完整关闭；超时向调用方返回失败，不能静默放行同文件重开。 */
internal suspend fun joinDefaultStoreScopes(scopes: List<CoroutineScope>, timeoutMillis: Long): Result<Unit> {
    scopes.forEach { it.cancel() }
    val completed = withTimeoutOrNull(timeoutMillis) {
        scopes.forEach { scope -> scope.coroutineContext[Job]?.cancelAndJoin() }
        Unit
    }
    return if (completed == null) {
        Result.failure(
            IllegalStateException(
                DuskErrorText.resolveKey("dusk_error_storage_default_datastore_close_timed_out"),
            ),
        )
    } else {
        Result.success(Unit)
    }
}
