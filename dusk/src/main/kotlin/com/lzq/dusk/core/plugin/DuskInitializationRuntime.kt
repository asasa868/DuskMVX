/**
 * @projectName com.lzq.dusk.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 21:25
 * @version 2.0.0
 * @description: 插件初始化运行时
 *
 * 负责按阶段执行已冻结的插件清单：启动阶段与延迟阶段各自维护一条事务回滚栈，
 * 任一插件抛异常时按 LIFO 逆序全额回滚本阶段已登记动作，并把运行时复位到未初始化状态。
 */
package com.lzq.dusk.core.plugin

import android.app.Application
import androidx.annotation.AnyThread
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.di.find
import com.lzq.dusk.core.i18n.DuskErrorText
import com.lzq.dusk.core.plugin.builtin.CoreConfig
import com.lzq.dusk.core.plugin.builtin.CorePlugin

/**
 * 单次初始化流程的运行时。
 *
 * 全局只允许存在一个生效实例，通过 [Companion] 的静态入口访问；
 * 实例本身不对外暴露，外部只能拿到脱敏快照。
 */
@AnyThread
class DuskInitializationRuntime private constructor(
    private val application: Application,
    private val container: DuskContainer,
    private val configuration: DuskConfiguration,
) {
    private val lock = ReentrantLock()
    private val snapshots = LinkedHashMap<String, DuskPluginSnapshot>()
    private var startupDone = false
    private var deferredDone = false

    private val coreConfig: CoreConfig? =
        configuration.entries.firstOrNull { it.plugin.id == BuiltInPluginIds.CORE }?.config as? CoreConfig

    /** 生效的默认进程策略。 */
    private val coreProcessPolicy: ProcessPolicy = coreConfig?.processPolicy ?: ProcessPolicy.MAIN_ONLY

    /** 当前进程是否为主进程。 */
    private val mainProcess: Boolean by lazy {
        val processName = CorePlugin.resolveProcessName(application, coreConfig)
        processName == application.packageName
    }

    /** 执行启动阶段，已执行过时直接返回当前快照。 */
    internal fun initialize(): DuskInitializationSnapshot = lock.withLock {
        if (startupDone) return snapshot()
        val skippedIds = skippedPluginsForProcess()
        container.isDebug = coreConfig?.let { CorePlugin.resolveDebug(application, it) }
            ?: CorePlugin.isDebuggable(application)
        configuration.entries.forEach { entry ->
            snapshots[entry.plugin.id] = DuskPluginSnapshot(
                id = entry.plugin.id,
                stage = entry.stage,
                source = entry.source,
                state = if (entry.plugin.id in skippedIds) {
                    PluginInstallState.SKIPPED_PROCESS
                } else {
                    PluginInstallState.PENDING_DEFERRED
                },
                durationMs = 0L,
            )
        }
        runStage(
            configuration.entries.filter {
                it.stage == InitStage.STARTUP && it.plugin.id !in skippedIds
            },
        )
        configuration.disabledIds.forEach { id ->
            snapshots[id] = DuskPluginSnapshot(
                id = id,
                stage = DuskDefaultPlugins.find(id)?.stage ?: InitStage.STARTUP,
                source = PluginSource.DEFAULT,
                state = PluginInstallState.DISABLED,
                durationMs = 0L,
            )
        }
        startupDone = true
        return snapshot()
    }

    /** 在执行任何安装动作前，校验当前进程两阶段的安装清单。 */
    private fun skippedPluginsForProcess(): Set<String> {
        if (mainProcess) return emptySet()
        val skippedIds = configuration.entries.mapNotNullTo(mutableSetOf()) { entry ->
            val policy = entry.plugin.processPolicy ?: coreProcessPolicy
            entry.plugin.id.takeIf { policy == ProcessPolicy.MAIN_ONLY }
        }
        configuration.entries.forEach { entry ->
            if (entry.plugin.id !in skippedIds) {
                val skippedDependency = entry.plugin.dependencies.firstOrNull { it in skippedIds }
                require(skippedDependency == null) {
                    DuskErrorText.resolveKey(
                        application,
                        "dusk_error_plugin_dependency_skipped",
                        entry.plugin.id,
                        skippedDependency,
                    )
                }
            }
        }
        return skippedIds
    }

    /**
     * 激活延迟阶段，幂等可重入。
     *
     * 首次激活可能中途失败并回滚已安装的插件；重试时必须把这些被回滚的插件
     * 一并重装，否则快照会显示「激活完成」但实际只装了一部分。
     */
    internal fun activateDeferred(): DuskInitializationSnapshot = lock.withLock {
        if (!startupDone) throw IllegalStateException(
            DuskErrorText.resolveKey("dusk_error_plugin_initialization_incomplete"),
        )
        if (deferredDone) return snapshot()
        val deferred = configuration.entries.filter {
            it.stage == InitStage.DEFERRED && snapshots[it.plugin.id]?.state in DEFERRED_RETRY_STATES
        }
        runStage(deferred)
        // 只有全部延迟插件都真正安装成功才算激活完成；仍有回滚残留时保持未激活，等待下次重试。
        val hasRolledBack = configuration.entries.any {
            it.stage == InitStage.DEFERRED && snapshots[it.plugin.id]?.state == PluginInstallState.ROLLED_BACK
        }
        deferredDone = !hasRolledBack
        return snapshot()
    }

    /** 返回当前脱敏快照；与初始化和延迟激活共用同一把锁，避免并发修改导致快照不一致。 */
    internal fun snapshot(): DuskInitializationSnapshot = lock.withLock {
        DuskInitializationSnapshot(startupDone, deferredDone, snapshots.toMap())
    }

    private fun runStage(entries: List<DuskPluginEntry>) {
        val rollbacks = mutableListOf<() -> Unit>()
        val installed = mutableListOf<String>()
        try {
            entries.forEach { entry ->
                val begin = container.clock.nowMillis()
                installEntry(entry, rollbacks)
                val duration = (container.clock.nowMillis() - begin).coerceAtLeast(0L)
                snapshots[entry.plugin.id] = DuskPluginSnapshot(
                    id = entry.plugin.id,
                    stage = entry.stage,
                    source = entry.source,
                    state = PluginInstallState.INSTALLED,
                    durationMs = duration,
                )
                installed += entry.plugin.id
            }
        } catch (error: Throwable) {
            rollback(rollbacks, error)
            installed.forEach { id ->
                snapshots[id]?.let { snapshots[id] = it.copy(state = PluginInstallState.ROLLED_BACK) }
            }
            throw error
        }
    }

    private fun rollback(rollbacks: MutableList<() -> Unit>, error: Throwable) {
        while (rollbacks.isNotEmpty()) {
            val action = rollbacks.removeAt(rollbacks.lastIndex)
            try {
                action()
            } catch (rollbackError: Throwable) {
                error.addSuppressed(rollbackError)
            }
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun installEntry(entry: DuskPluginEntry, rollbacks: MutableList<() -> Unit>) {
        val hostApplication = application
        val runtimeContainer = container
        val context = object : DuskPluginContext {
            override val application: Application = hostApplication
            override val container: DuskContainer = runtimeContainer
            override val source: PluginSource = entry.source
            override val isMainProcess: Boolean = mainProcess
            override fun onRollback(action: () -> Unit) {
                rollbacks += action
            }
        }
        (entry.plugin as DuskPlugin<Any>).install(context, entry.config)
    }

    companion object {
        /** 允许重试的延迟插件状态：待安装，或上次失败后被回滚。 */
        private val DEFERRED_RETRY_STATES: Set<PluginInstallState> =
            setOf(PluginInstallState.PENDING_DEFERRED, PluginInstallState.ROLLED_BACK)

        private val globalLock = Any()

        @Volatile
        private var active: DuskInitializationRuntime? = null

        /** 返回当前生效的运行时，未初始化时为空。 */
        internal fun current(): DuskInitializationRuntime? = active

        /** 在同一进程级锁下执行跨运行时状态操作，供容器与测试基座串行化重置和快照。 */
        internal fun <T> withGlobalStateLock(block: () -> T): T = synchronized(globalLock, block)

        /**
         * 执行初始化。
         *
         * 并发调用只会真正执行一次，后续调用直接返回当前快照；
         * 初始化失败时复位全局状态并原样抛出异常，宿主可以修复配置后重试。
         */
        fun initialize(
            application: Application,
            block: DuskConfiguration.Builder.() -> Unit = {},
        ): DuskInitializationSnapshot = synchronized(globalLock) {
            active?.let { return it.snapshot() }
            val configuration = DuskErrorText.withInitializationContext(application) {
                DuskConfiguration.Builder().apply(block).build()
            }
            val container = DuskContainer()
            DuskContainer.installCurrent(container)
            val runtime = DuskInitializationRuntime(application, container, configuration)
            try {
                val snapshot = runtime.initialize()
                active = runtime
                snapshot
            } catch (error: Throwable) {
                runtime.releaseAfterFailure()
                DuskContainer.installCurrent(DuskContainer())
                throw error
            }
        }

        /** 激活延迟阶段插件，未初始化时返回空快照。 */
        fun activateDeferred(): DuskInitializationSnapshot = synchronized(globalLock) {
            active?.activateDeferred() ?: DuskInitializationSnapshot.EMPTY
        }

        /** 返回当前快照，未初始化时返回空快照。 */
        fun snapshot(): DuskInitializationSnapshot = withGlobalStateLock {
            active?.snapshot() ?: DuskInitializationSnapshot.EMPTY
        }

        /** 复位全局初始化状态，供容器重置与测试隔离使用。 */
        internal fun resetGlobal() {
            withGlobalStateLock { active = null }
        }
    }

    /** 初始化失败后的兜底释放：停止网络监听并清空依赖绑定。 */
    private fun releaseAfterFailure() {
        container.networkMonitor.stop()
        container.activityTracker.detach(application)
        container.appearanceController.detach()
        container.di.clearAll()
    }
}
