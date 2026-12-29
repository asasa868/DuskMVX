/**
 * @projectName com.lzq.dusk.work
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 19:26
 * @version 2.1.0
 * @description: 后台能力的运行时登记表
 *
 * `Work` 插件安装时只冻结选项与宿主上下文，不创建 `WorkManager`；
 * 实例在首次入队、取消或读取队列时才按需初始化，因此可以用
 * [workManagerCreations] 直接断言「安装后为零、首次使用才创建」。
 * 唯一例外是进程重建后的系统任务路径：磁盘已有持久化任务时，
 * [initializeForSystemProcess] 会在系统服务启动前完成初始化，该路径不计入创建次数。
 */
package com.lzq.dusk.work.runtime

import android.content.Context
import android.content.pm.ApplicationInfo
import android.util.Log
import androidx.annotation.AnyThread
import androidx.work.Configuration
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.lzq.dusk.core.i18n.DuskErrorKey
import com.lzq.dusk.core.i18n.DuskErrorText
import com.lzq.dusk.core.plugin.DuskCapabilityResetRegistry
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.plugin.builtin.DuskLog
import com.lzq.dusk.work.DuskWork
import com.lzq.dusk.work.operation.DuskOperationHandler
import com.lzq.dusk.work.operation.DuskPendingOperation
import com.lzq.dusk.work.operation.DuskWorkState
import com.lzq.dusk.work.plugin.WorkPlugin
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** 后台能力运行时登记表。 */
@AnyThread
object DuskWorkRuntime {
    private val lock = Any()
    private var options: DuskWorkOptions? = null
    private var disabled: Boolean = false
    private var application: Context? = null
    private var workManager: WorkManager? = null
    private val creations = AtomicInteger(0)
    private val handlers = ConcurrentHashMap<String, DuskOperationHandler>()
    private var scope: CoroutineScope? = null
    private var pendingFlow: MutableStateFlow<List<DuskPendingOperation>>? = null

    /** 是否已由插件完成选项冻结。 */
    val isInstalled: Boolean
        get() = synchronized(lock) { options != null }

    /** 插件是否因宿主显式关闭配置而未登记；用于区分「配置关闭」与「尚未初始化」。 */
    internal val isDisabled: Boolean
        get() = synchronized(lock) { disabled }

    /** 已经创建的 `WorkManager` 实例数量，安装后未使用前必须为零。 */
    val workManagerCreations: Int
        get() = creations.get()

    /** 冻结插件选项，只保存上下文，不创建 `WorkManager`、不建通知渠道。 */
    internal fun install(value: DuskWorkOptions, context: Context) {
        synchronized(lock) {
            options = value
            disabled = false
            application = context.applicationContext ?: context
            workManager = null
            creations.set(0)
            handlers.clear()
            DuskCapabilityResetRegistry.register(this, ::reset)
        }
    }

    /** 记录宿主显式关闭后台能力，Worker 据此把任务判为永久失败而不是无限重试。 */
    internal fun markDisabled() {
        synchronized(lock) {
            options = null
            disabled = true
            application = null
            workManager = null
            creations.set(0)
            handlers.clear()
            DuskCapabilityResetRegistry.register(this, ::reset)
        }
    }

    /** 返回冻结后的选项，未安装时为空。 */
    internal fun options(): DuskWorkOptions? = synchronized(lock) { options }

    /** 返回冻结后的选项，未安装时抛出明确异常。 */
    internal fun requireOptions(): DuskWorkOptions =
        options() ?: throw DuskWorkException.fromKey(WORK_NOT_INSTALLED_ERROR_KEY, context = application)

    /**
     * 返回按需初始化的 `WorkManager`。
     *
     * 首次调用会尝试复用既有实例；宿主未实现 `Configuration.Provider` 且实例不存在时，
     * 用框架默认配置完成初始化，因此移除清单里的自动初始化后门面依然可用。
     */
    internal fun workManager(): WorkManager = synchronized(lock) {
        workManager?.let { return it }
        val context = application ?: throw DuskWorkException.fromKey(WORK_NOT_INSTALLED_ERROR_KEY)
        val manager = obtain(context)
        workManager = manager
        creations.incrementAndGet()
        manager
    }

    /** 注册离线操作处理器，同标识后注册者覆盖先注册者。 */
    internal fun registerHandler(handlerId: String, handler: DuskOperationHandler) {
        require(handlerId.isNotBlank()) {
            DuskErrorText.resolveKey(application, "dusk_error_work_operation_handler_id_must_not_blank")
        }
        if (!isInstalled) throw DuskWorkException.fromKey(WORK_NOT_INSTALLED_ERROR_KEY, context = application)
        handlers[handlerId] = handler
    }

    /** 按标识取出已注册的处理器，未注册时返回空值。 */
    internal fun handler(handlerId: String): DuskOperationHandler? = handlers[handlerId]

    /**
     * 返回离线队列的实时快照。
     *
     * 首次访问才创建 `WorkManager` 与观察协程；后续数据库变化由
     * `WorkManager` 的 Flow 查询推送到同一个 [StateFlow]，宿主可直接 `collect`。
     */
    internal fun pendingOperations(): StateFlow<List<DuskPendingOperation>> {
        synchronized(lock) {
            pendingFlow?.let { return it }
            val manager = workManager()
            val state = MutableStateFlow<List<DuskPendingOperation>>(emptyList())
            val observer = CoroutineScope(SupervisorJob() + Dispatchers.Default)
            scope = observer
            observer.launch {
                observePendingOperations(state) {
                    manager.getWorkInfosByTagFlow(TAG_OPERATION)
                        .map { infos -> infos.mapNotNull(::toPendingOperation).sortedBy { it.id.toString() } }
                }
            }
            pendingFlow = state
            return state
        }
    }

    /** 清空运行时登记与观察协程，供插件回滚与测试隔离使用。 */
    fun reset() {
        val observer: CoroutineScope?
        synchronized(lock) {
            options = null
            disabled = false
            application = null
            workManager = null
            creations.set(0)
            handlers.clear()
            DuskCapabilityResetRegistry.unregister(this)
            observer = scope
            scope = null
            pendingFlow = null
        }
        observer?.cancel()
    }

    /**
     * 系统任务路径（JobScheduler 拉起 `SystemJobService`）的进程级初始化。
     *
     * 宿主未实现 `Configuration.Provider` 且未手动初始化时，`SystemJobService.onCreate`
     * 直接调用 `WorkManager.getInstance` 会抛 `IllegalStateException` 导致后台进程崩溃。
     * 这里只在「磁盘上已经存在 WorkManager 数据库」时初始化：
     * 从未使用过后台能力的冷启动进程仍然零 `WorkManager` 实例，而进程重建后的
     * 已入队任务可以在系统服务启动前拿到可用实例。
     *
     * 只在主进程执行：后台任务的系统服务只运行在主进程，次进程不应初始化 `WorkManager`。
     *
     * @param mainProcess 当前进程是否为主进程。
     * @return 本次调用是否完成了框架侧初始化。
     */
    internal fun initializeForSystemProcess(context: Context, mainProcess: Boolean = true): Boolean {
        if (!mainProcess) return false
        val appContext = context.applicationContext ?: context
        // 宿主实现 Configuration.Provider 时由 WorkManager 在首次访问时按宿主配置初始化，框架不抢先。
        if (appContext is Configuration.Provider) return false
        if (existingWorkManager(appContext) != null) return false
        if (!hasPersistedWorkDatabase(appContext)) return false
        return try {
            WorkManager.initialize(appContext, configuration(appContext))
            true
        } catch (error: Throwable) {
            // 并发初始化失败时若实例已经可用则视为成功，其它错误记录后交给后续访问暴露。
            if (existingWorkManager(appContext) != null) {
                true
            } else {
                DuskLog.w(TAG_LOG, "系统任务进程按需初始化 WorkManager 失败", error)
                false
            }
        }
    }

    /** 是否已经有持久化的 WorkManager 状态（数据库文件存在）。 */
    private fun hasPersistedWorkDatabase(context: Context): Boolean {
        if (context.getDatabasePath(WORK_DATABASE_NAME).exists()) return true
        return File(context.noBackupFilesDir, WORK_DATABASE_NAME).exists()
    }

    /** 取得或初始化 `WorkManager`；宿主实现了 `Configuration.Provider` 时完全交给宿主。 */
    private fun obtain(context: Context): WorkManager {
        existingWorkManager(context)?.let { return it }
        val appContext = context.applicationContext ?: context
        if (appContext !is Configuration.Provider) {
            WorkManager.initialize(appContext, buildConfiguration())
        }
        return WorkManager.getInstance(appContext)
    }

    /**
     * 尝试读取已经存在的实例。
     *
     * 未初始化时 `WorkManager.getInstance` 抛出 [IllegalStateException]，
     * 这里只把「尚未初始化」当作可继续初始化的信号，其余状态交给后续调用暴露。
     */
    private fun existingWorkManager(context: Context): WorkManager? = try {
        WorkManager.getInstance(context)
    } catch (ignored: IllegalStateException) {
        null
    }

    /**
     * 返回框架默认配置，供宿主在 `Configuration.Provider` 中委托。
     *
     * @param context 可选的应用上下文；进程启动最早期（框架尚未初始化）传入时可据调试标记决定日志级别。
     */
    internal fun configuration(context: Context? = null): Configuration = buildConfiguration(context)

    /** 构建框架默认配置；调试构建打开 `WorkManager` 的调试日志。 */
    private fun buildConfiguration(context: Context? = null): Configuration {
        // Provider 阶段框架尚未装配，isDebug 仍为默认值，此时回退到应用的 debuggable 标记。
        val debuggable = context?.applicationInfo?.flags?.let { it and ApplicationInfo.FLAG_DEBUGGABLE != 0 } == true
        val isDebug = DuskContainer.current().isDebug || debuggable
        return Configuration.Builder()
            .setMinimumLoggingLevel(if (isDebug) Log.DEBUG else Log.INFO)
            .build()
    }

    /** 把 `WorkInfo` 收敛为框架快照，缺少幂等键标记的记录直接跳过。 */
    internal fun toPendingOperation(info: WorkInfo): DuskPendingOperation? {
        val key = info.tags.firstOrNull { it.startsWith(OPERATION_KEY_TAG_PREFIX) }
            ?.removePrefix(OPERATION_KEY_TAG_PREFIX)
            ?: return null
        return DuskPendingOperation(
            id = info.id,
            idempotencyKey = key,
            state = info.state.toDuskState(),
            attemptCount = info.runAttemptCount,
        )
    }

    /** 把 `WorkInfo.State` 映射为框架自有状态。 */
    private fun WorkInfo.State.toDuskState(): DuskWorkState = when (this) {
        WorkInfo.State.ENQUEUED -> DuskWorkState.ENQUEUED
        WorkInfo.State.RUNNING -> DuskWorkState.RUNNING
        WorkInfo.State.SUCCEEDED -> DuskWorkState.SUCCEEDED
        WorkInfo.State.FAILED -> DuskWorkState.FAILED
        WorkInfo.State.BLOCKED -> DuskWorkState.BLOCKED
        WorkInfo.State.CANCELLED -> DuskWorkState.CANCELLED
    }
}

/** 下载任务的公共标签。 */
internal const val TAG_DOWNLOAD: String = "dusk-work-download"

/** 离线队列的公共标签。 */
internal const val TAG_OPERATION: String = "dusk-work-operation"

/** 幂等键标签前缀，用于从 `WorkInfo` 反查幂等键。 */
internal const val OPERATION_KEY_TAG_PREFIX: String = "dusk-op-"

/** 离线队列的唯一工作名前缀。 */
internal const val OPERATION_UNIQUE_NAME_PREFIX: String = "dusk-op-"

/** Work 插件未安装时使用的稳定资源键。 */
internal const val WORK_NOT_INSTALLED_KEY: String = "dusk_error_work_not_installed"

/** Work 插件未安装时使用的稳定错误键。 */
internal val WORK_NOT_INSTALLED_ERROR_KEY: DuskErrorKey = DuskErrorKey(WORK_NOT_INSTALLED_KEY)

/**
 * 运行时尚未初始化时允许的最大重试次数。
 *
 * 进程重建后宿主可能推迟初始化，Worker 先重试等待插件就绪；
 * 超过该次数仍不可用说明插件确实不会安装，转为失败避免任务无限重试。
 */
internal const val NOT_INITIALIZED_RETRY_LIMIT: Int = 10

/** 日志标签。 */
internal const val TAG_LOG: String = "DuskWork"

/** 离线队列查询失败后的首次重试间隔。 */
private const val PENDING_RETRY_INITIAL_MILLIS: Long = 1_000L

/** 离线队列查询失败后的重试间隔上限。 */
private const val PENDING_RETRY_MAX_MILLIS: Long = 30_000L

/** WorkManager 默认数据库文件名，用于判断进程重启前是否已有持久化任务。 */
private const val WORK_DATABASE_NAME: String = "androidx.work.workdb"

/**
 * 持续观察离线队列，异常或上游结束后自动带退避重试。
 *
 * 查询失败时保留上一次快照并记录日志，不让只读观察协程永久退出。
 */
internal suspend fun observePendingOperations(
    state: MutableStateFlow<List<DuskPendingOperation>>,
    retryDelayMillis: Long = PENDING_RETRY_INITIAL_MILLIS,
    source: () -> Flow<List<DuskPendingOperation>>,
) {
    var delayMillis = retryDelayMillis
    while (currentCoroutineContext().isActive) {
        try {
            source().collect { value ->
                state.value = value
                delayMillis = retryDelayMillis
            }
            // 上游正常结束（例如数据库关闭）后稍后重新订阅，避免观察永久终结。
            delay(delayMillis)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            DuskLog.w(TAG_LOG, "离线队列查询失败，保留上一次快照，稍后重试", error)
            delay(delayMillis)
            delayMillis = (delayMillis * 2).coerceAtMost(PENDING_RETRY_MAX_MILLIS)
        }
    }
}
