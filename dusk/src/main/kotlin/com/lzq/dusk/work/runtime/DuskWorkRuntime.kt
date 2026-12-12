/**
 * @projectName com.lzq.dusk.work
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 19:26
 * @version 2.1.0
 * @description: 后台能力的运行时登记表
 *
 * `Work` 插件安装时只冻结选项与宿主上下文，绝不触碰 `WorkManager`；
 * 实例在首次入队、取消或读取队列时才按需初始化，因此可以用
 * [workManagerCreations] 直接断言「安装后为零、首次使用才创建」。
 */
package com.lzq.dusk.work.runtime

import android.content.Context
import android.util.Log
import androidx.work.Configuration
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.lzq.dusk.DuskMVX
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.plugin.builtin.DuskLog
import com.lzq.dusk.work.DuskWork
import com.lzq.dusk.work.operation.DuskOperationHandler
import com.lzq.dusk.work.operation.DuskPendingOperation
import com.lzq.dusk.work.operation.DuskWorkState
import com.lzq.dusk.work.plugin.WorkPlugin
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** 后台能力运行时登记表。 */
object DuskWorkRuntime {
    private val lock = Any()
    private var options: DuskWorkOptions? = null
    private var application: Context? = null
    private var workManager: WorkManager? = null
    private val creations = AtomicInteger(0)
    private val handlers = ConcurrentHashMap<String, DuskOperationHandler>()
    private var scope: CoroutineScope? = null
    private var pendingFlow: MutableStateFlow<List<DuskPendingOperation>>? = null

    /** 是否已由插件完成选项冻结。 */
    val isInstalled: Boolean
        get() = synchronized(lock) { options != null }

    /** 已经创建的 `WorkManager` 实例数量，安装后未使用前必须为零。 */
    val workManagerCreations: Int
        get() = creations.get()

    /** 冻结插件选项，只保存上下文，不创建 `WorkManager`、不建通知渠道。 */
    internal fun install(value: DuskWorkOptions, context: Context) {
        synchronized(lock) {
            options = value
            application = context.applicationContext ?: context
            workManager = null
            creations.set(0)
            handlers.clear()
        }
    }

    /** 返回冻结后的选项，未安装时为空。 */
    internal fun options(): DuskWorkOptions? = synchronized(lock) { options }

    /** 返回冻结后的选项，未安装时抛出明确异常。 */
    internal fun requireOptions(): DuskWorkOptions =
        options() ?: throw DuskWorkException(NOT_INSTALLED_MESSAGE)

    /**
     * 返回按需初始化的 `WorkManager`。
     *
     * 首次调用会尝试复用既有实例；宿主未实现 `Configuration.Provider` 且实例不存在时，
     * 用框架默认配置完成初始化，因此移除清单里的自动初始化后门面依然可用。
     */
    internal fun workManager(): WorkManager = synchronized(lock) {
        workManager?.let { return it }
        val context = application ?: throw DuskWorkException(NOT_INSTALLED_MESSAGE)
        val manager = obtain(context)
        workManager = manager
        creations.incrementAndGet()
        manager
    }

    /** 注册离线操作处理器，同标识后注册者覆盖先注册者。 */
    internal fun registerHandler(handlerId: String, handler: DuskOperationHandler) {
        require(handlerId.isNotBlank()) { "处理器标识不得为空" }
        if (!isInstalled) throw DuskWorkException(NOT_INSTALLED_MESSAGE)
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
                manager.getWorkInfosByTagFlow(TAG_OPERATION)
                    .map { infos -> infos.mapNotNull(::toPendingOperation).sortedBy { it.id.toString() } }
                    // 只读观察协程：查询失败时保留最后一次快照并记录日志，不让后台异常终止进程。
                    .catch { error -> DuskLog.w(TAG_LOG, "离线队列查询失败，保留上一次快照", error) }
                    .collect { value -> state.value = value }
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
            application = null
            workManager = null
            creations.set(0)
            handlers.clear()
            observer = scope
            scope = null
            pendingFlow = null
        }
        observer?.cancel()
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

    /** 返回框架默认配置，供宿主在 `Configuration.Provider` 中委托。 */
    internal fun configuration(): Configuration = buildConfiguration()

    /** 构建框架默认配置；调试构建打开 `WorkManager` 的调试日志。 */
    private fun buildConfiguration(): Configuration {
        val isDebug = DuskContainer.current().isDebug
        return Configuration.Builder()
            .setMinimumLoggingLevel(if (isDebug) Log.DEBUG else Log.INFO)
            .build()
    }

    /** 把 `WorkInfo` 收敛为框架快照，缺少幂等键标记的记录直接跳过。 */
    private fun toPendingOperation(info: WorkInfo): DuskPendingOperation? {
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

/** 未安装插件时的统一提示。 */
internal const val NOT_INSTALLED_MESSAGE: String =
    "Work 插件未安装：请在 DuskMVX.initialize 中安装 WorkPlugin，或检查 WorkConfig.enabled 是否为 false"

/** 日志标签。 */
internal const val TAG_LOG: String = "DuskWork"
