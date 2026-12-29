/**
 * @projectName com.lzq.dusk.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 20:20
 * @version 2.0.0
 * @description: 可替换的运行时容器
 *
 * `Dusk.*` 门面与内置插件都只面向当前容器工作，因此测试可以在任意时刻整体替换或重置容器，
 * 达到 100% 隔离；生产环境由初始化引擎在装配开始时创建唯一容器。
 */
package com.lzq.dusk.core.di

import android.app.Application
import androidx.annotation.AnyThread
import com.lzq.dusk.core.plugin.builtin.CrashRecovery
import com.lzq.dusk.core.plugin.DuskDefaultPlugins
import com.lzq.dusk.core.plugin.DuskInitializationRuntime
import com.lzq.dusk.core.state.FeatureFlags
import com.lzq.dusk.core.plugin.builtin.DuskLogState
import com.lzq.dusk.core.system.DuskActivityTracker
import com.lzq.dusk.core.system.DuskAppearanceController
import com.lzq.dusk.core.system.InactiveNetworkMonitor
import com.lzq.dusk.core.system.NetworkMonitor
import com.lzq.dusk.core.ui.DuskOverlayController
import com.lzq.dusk.core.util.DefaultDuskDispatchers
import com.lzq.dusk.core.util.DuskClock
import com.lzq.dusk.core.util.DuskDispatchers
import com.lzq.dusk.core.util.SystemDuskClock
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * 集中托管框架全部运行时基础设施。
 *
 * @param di 依赖容器。
 * @param dispatchers 协程调度器集合。
 * @param clock 时间读取实现。
 * @param activityTracker 活动栈与前后台追踪器。
 * @param overlayController 全局反馈事件源。
 * @param appearanceController 主题与语言控制中心。
 * @param networkMonitor 网络状态监视器。
 */
class DuskContainer(
    di: DuskDI = DuskDI(),
    dispatchers: DuskDispatchers = DefaultDuskDispatchers(),
    clock: DuskClock = SystemDuskClock(),
    activityTracker: DuskActivityTracker = DuskActivityTracker(),
    overlayController: DuskOverlayController = DuskOverlayController(),
    appearanceController: DuskAppearanceController = DuskAppearanceController(),
    networkMonitor: NetworkMonitor = InactiveNetworkMonitor(),
) {
    internal var crashRecovery: CrashRecovery? = null
    /** 崩溃恢复页上报回调，由遥测插件安装时注入；未安装时为空。 */
    internal var crashRecoveryReporter: ((Map<String, String>) -> Unit)? = null

    /** 依赖容器。 */
    var di: DuskDI = di
        internal set

    /** 协程调度器集合，可由 `Core` 插件配置覆盖。 */
    var dispatchers: DuskDispatchers = dispatchers
        internal set

    /** 时间读取实现，可由 `Core` 插件配置覆盖。 */
    var clock: DuskClock = clock
        internal set

    /** 活动栈与前后台追踪器。 */
    var activityTracker: DuskActivityTracker = activityTracker
        internal set

    /** 全局反馈事件源。 */
    var overlayController: DuskOverlayController = overlayController
        internal set

    /** 主题与语言控制中心。 */
    var appearanceController: DuskAppearanceController = appearanceController
        internal set

    /** 网络状态监视器。 */
    var networkMonitor: NetworkMonitor = networkMonitor
        internal set

    /** 当前是否处于调试构建，由 `Core` 插件解析后写入。 */
    var isDebug: Boolean = false
        internal set

    /** 是否允许框架使用系统 Toast 兜底提示。 */
    var toastEnabled: Boolean = true
        internal set

    /** 当前进程的应用上下文，由 `Core` 插件装配时写入；仅供框架内部使用，避免持有页面或视图。 */
    internal var application: Application? = null

    /** 当前生效的日志配置，未安装 `Logging` 插件时为空。 */
    internal var logState: DuskLogState? = null

    /** 宿主登记的功能开关中心，供调试能力内省与覆盖；为空时调试面板不提供开关编辑。 */
    internal var featureFlags: FeatureFlags? = null

    private val memoryTrimFlow = MutableSharedFlow<Int>(
        replay = 0,
        extraBufferCapacity = MEMORY_TRIM_BUFFER,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    /** 内存压力事件流，投递系统 `onTrimMemory` 等级。 */
    @get:AnyThread
    val memoryTrimEvents: SharedFlow<Int> = memoryTrimFlow.asSharedFlow()

    /** 发布一次内存压力事件，供 `DuskApplication` 与观察者转发。 */
    @AnyThread
    internal fun publishMemoryTrim(level: Int) {
        memoryTrimFlow.tryEmit(level)
    }

    /** 就地恢复全部运行时状态，供容器重置时保证测试隔离。 */
    internal fun resetState() {
        di.clearAll()
        dispatchers = DefaultDuskDispatchers()
        clock = SystemDuskClock()
        // 已挂到宿主 Application 的追踪器必须卸载，避免重置后旧回调继续堆积。
        val host = application
        if (host != null) {
            activityTracker.detach(host)
        } else {
            activityTracker.reset()
        }
        overlayController.reset()
        appearanceController.reset()
        networkMonitor.stop()
        networkMonitor = InactiveNetworkMonitor()
        isDebug = false
        toastEnabled = true
        application = null
        logState?.close()
        logState = null
        crashRecoveryReporter = null
        featureFlags = null
    }

    companion object {
        /** 内存压力事件缓冲上限。 */
        private const val MEMORY_TRIM_BUFFER = 8

        private val currentRef = AtomicReference(DuskContainer())

        /** 返回当前生效的容器，未初始化时返回安全的空容器。 */
        @AnyThread
        fun current(): DuskContainer = currentRef.get()

        /** 直接安装当前容器，供初始化引擎在装配开始时切换。 */
        internal fun installCurrent(container: DuskContainer) {
            DuskInitializationRuntime.withGlobalStateLock { currentRef.set(container) }
        }

        /** 整体替换当前容器，仅用于测试隔离。 */
        @AnyThread
        fun replaceForTesting(container: DuskContainer) {
            DuskInitializationRuntime.withGlobalStateLock {
                currentRef.set(container)
                DuskInitializationRuntime.resetGlobal()
            }
        }

        /**
         * 重置容器与初始化状态。
         *
         * 重置后 `DuskMVX` 视为从未初始化，可在同一条测试流程里重新执行初始化。
         */
        @AnyThread
        fun reset() {
            DuskInitializationRuntime.withGlobalStateLock {
                val previous = currentRef.getAndSet(DuskContainer())
                var failure: Throwable? = null
                fun record(error: Throwable) {
                    val existing = failure
                    if (existing == null) failure = error else existing.addSuppressed(error)
                }
                try {
                    previous.resetState()
                } catch (error: Throwable) {
                    record(error)
                }
                try {
                    DuskInitializationRuntime.resetGlobal()
                } catch (error: Throwable) {
                    record(error)
                }
                try {
                    DuskDefaultPlugins.reset()
                } catch (error: Throwable) {
                    record(error)
                }
                failure?.let { throw it }
            }
        }
    }
}
