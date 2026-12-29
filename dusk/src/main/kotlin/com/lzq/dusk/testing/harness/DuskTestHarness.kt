/**
 * @projectName com.lzq.dusk.testing
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 03:02
 * @version 2.0.0
 * @description: 框架测试基座
 *
 * 一键重置容器、依赖注入、初始化运行时、能力包登记表与全局浮层事件源，
 * 并在内部作用域订阅浮层三类事件，供测试直接断言投递与退订行为；
 * 纯 Kotlin 实现，不引入 JUnit、协程测试库或 Robolectric，Release 未引用即 0 字节裁剪。
 */
package com.lzq.dusk.testing.harness

import androidx.annotation.AnyThread
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.plugin.DuskCapabilityResetRegistry
import com.lzq.dusk.core.plugin.DuskInitializationRuntime
import com.lzq.dusk.core.plugin.DuskInitializationSnapshot
import com.lzq.dusk.core.ui.DuskDialogRequest
import com.lzq.dusk.core.ui.DuskLoadingState
import com.lzq.dusk.core.ui.DuskOverlayController
import com.lzq.dusk.core.ui.DuskSnackbarRequest
import com.lzq.dusk.core.util.DuskClock
import com.lzq.dusk.navigation.config.DuskNavigationRuntime
import com.lzq.dusk.network.http.DuskNetworkRuntime
import com.lzq.dusk.storage.plugin.DuskStorageRuntime
import com.lzq.dusk.webview.core.DuskWebViewRuntime
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * 测试基座。
 *
 * 重置、关闭与快照共用进程级互斥锁，并与框架初始化串行；
 * 全局运行时一次只应由一个基座持有，多个实例不得并发隔离同一进程状态。
 *
 * @param dispatcher 内部订阅使用的调度器，测试可传入确定性调度器。
 * @param resetCapabilityRuntimes 是否同时重置直接依赖的能力运行时及插件登记的重置动作。
 */
@AnyThread
class DuskTestHarness(
    val dispatcher: CoroutineDispatcher = Dispatchers.Unconfined,
    private val resetCapabilityRuntimes: Boolean = true,
) {
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private val snackbarRecorder = DuskEventRecorder<DuskSnackbarRequest>()
    private val dialogRecorder = DuskEventRecorder<DuskDialogRequest>()
    private val loadingRecorder = DuskEventRecorder<DuskLoadingState>()
    private val loadingFlow = MutableStateFlow(DuskLoadingState())
    private val stateLock = Any()
    private val stateVersion = AtomicLong(0)

    private var subscription: Job? = null

    /** 已投递的提示条事件。 */
    val snackbars: DuskEventRecorder<DuskSnackbarRequest>
        get() = snackbarRecorder

    /** 已投递的对话框事件。 */
    val dialogs: DuskEventRecorder<DuskDialogRequest>
        get() = dialogRecorder

    /** 已投递的加载态序列。 */
    val loadingStates: DuskEventRecorder<DuskLoadingState>
        get() = loadingRecorder

    /** 当前加载态。 */
    val loading: StateFlow<DuskLoadingState> = loadingFlow.asStateFlow()

    init {
        reset()
    }

    /**
     * 重置框架状态并重新订阅当前浮层事件源。
     *
     * 覆盖容器、依赖注入、浮层记录，以及网络、存储、WebView 与导航能力登记表；
     * 相机、媒体、后台任务、认证、调试、推送与埋点等能力包，在安装时登记到内核重置表，这里逐个调用。
     */
    fun reset(): DuskTestHarness {
        val failures = FailureCollector()
        DuskInitializationRuntime.withGlobalStateLock {
            val nextVersion = synchronized(stateLock) {
                val version = stateVersion.incrementAndGet()
                snackbarRecorder.clear()
                dialogRecorder.clear()
                loadingRecorder.clear()
                loadingFlow.value = DuskLoadingState()
                version
            }
            failures.run { subscription?.cancel() }
            subscription = null
            failures.run { DuskContainer.reset() }
            if (resetCapabilityRuntimes) failures.run { resetCapabilityRuntimesNow() }
            failures.run { subscribe(nextVersion) }
        }
        failures.throwIfAny()
        return this
    }

    /** 返回当前运行时容器。 */
    fun container(): DuskContainer = DuskContainer.current()

    /** 返回当前全局反馈事件源。 */
    fun overlay(): DuskOverlayController = container().overlayController

    /** 返回当前时钟。 */
    fun clock(): DuskClock = container().clock

    /** 返回基座内部作用域。 */
    fun scope(): CoroutineScope = scope

    /** 返回当前初始化快照。 */
    fun snapshot(): DuskInitializationSnapshot = DuskInitializationRuntime.withGlobalStateLock {
        DuskInitializationRuntime.snapshot()
    }

    /** 取消订阅并重置全部状态；调用后该基座不再复用。 */
    fun close() {
        val failures = FailureCollector()
        DuskInitializationRuntime.withGlobalStateLock {
            synchronized(stateLock) {
                stateVersion.incrementAndGet()
            }
            failures.run { subscription?.cancel() }
            subscription = null
            failures.run { scope.cancel() }
            failures.run { DuskContainer.reset() }
            if (resetCapabilityRuntimes) failures.run { resetCapabilityRuntimesNow() }
        }
        failures.throwIfAny()
    }

    /**
     * 重置能力运行时。
     *
     * 网络、存储、WebView 与导航可直接访问，直接调用；
     * 相机、媒体等通过内核重置表登记的动作在这里逐个执行，未安装时登记表为空、不产生任何调用。
     */
    private fun resetCapabilityRuntimesNow() {
        val failures = FailureCollector()
        failures.run { DuskNetworkRuntime.reset() }
        failures.run { DuskStorageRuntime.reset() }
        failures.run { DuskWebViewRuntime.reset() }
        failures.run { DuskNavigationRuntime.reset() }
        failures.run { DuskCapabilityResetRegistry.resetAll() }
        failures.throwIfAny()
    }

    private fun subscribe(expectedVersion: Long) {
        val controller = DuskContainer.current().overlayController
        subscription = scope.launch {
            coroutineScope {
                launch {
                    controller.snackbarEvents.collect {
                        synchronized(stateLock) {
                            if (stateVersion.get() == expectedVersion) snackbarRecorder.record(it)
                        }
                    }
                }
                launch {
                    controller.dialogEvents.collect {
                        synchronized(stateLock) {
                            if (stateVersion.get() == expectedVersion) dialogRecorder.record(it)
                        }
                    }
                }
                launch {
                    controller.loadingState.collect {
                        synchronized(stateLock) {
                            if (stateVersion.get() == expectedVersion) {
                                loadingFlow.value = it
                                loadingRecorder.record(it)
                            }
                        }
                    }
                }
            }
        }
    }

    private class FailureCollector {
        private var first: Throwable? = null

        fun run(action: () -> Unit) {
            try {
                action()
            } catch (error: Throwable) {
                val existing = first
                if (existing == null) first = error else existing.addSuppressed(error)
            }
        }

        fun throwIfAny() {
            first?.let { throw it }
        }
    }
}
