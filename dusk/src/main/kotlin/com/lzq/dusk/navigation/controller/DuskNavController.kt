/**
 * @projectName com.lzq.dusk.navigation
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 01:20
 * @version 2.12.0
 * @description: 返回栈控制器
 *
 * 包装 Navigation 3 的 [NavBackStack]，向宿主只暴露只读栈与受控操作；可变栈不对外泄漏，
 * 避免宿主绕过守卫与结果回传直接改栈。结果邮箱绑定当前控制器内的返回栈条目实例，
 * 条目离栈即丢弃，控制器或进程重建后不会恢复旧结果。
 */
package com.lzq.dusk.navigation.controller

import androidx.annotation.MainThread
import androidx.navigation3.runtime.NavBackStack
import com.lzq.dusk.core.i18n.DuskErrorText
import com.lzq.dusk.core.plugin.builtin.DuskLog
import com.lzq.dusk.navigation.config.DuskNavigationRuntime
import com.lzq.dusk.navigation.guard.DuskNavGuardChain
import com.lzq.dusk.navigation.route.DuskRoute
import com.lzq.dusk.navigation.route.DuskRouteResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableJob
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json

/**
 * 路由控制器。
 *
 * 实例由 [DuskNavigation.controller] 或 `rememberDuskNavController()` 创建，宿主不应自行构造。
 */
@MainThread
class DuskNavController internal constructor(
    private val backStack: NavBackStack<DuskRoute>,
    private val resultStore: DuskNavResultStore = DuskNavResultStore(),
    private val guardChain: DuskNavGuardChain = DuskNavGuardChain(),
    private val providedScope: CoroutineScope? = null,
) {
    /** 守卫导航串行队列：保证「读栈顶 → 过守卫 → 写栈」作为原子事务执行。 */
    private val navigationMutex = Mutex()

    /** 保护宿主作用域句柄的创建与取消。 */
    private val scopeLock = Any()

    /** 栈版本号：任何栈变更都会递增，迟到的守卫结果发现版本不符即丢弃。 */
    @Volatile
    private var stackVersion: Long = 0L

    /** 控制器是否已随宿主销毁关闭。 */
    @Volatile
    private var closed: Boolean = false

    /** 与返回栈逐项对应的结果邮箱；条目实例与邮箱一一绑定，不按路由值共享。 */
    private val resultMailboxes: MutableList<DuskNavResultMailbox> =
        MutableList(backStack.size) { resultStore.createMailbox() }

    private var guardScope: CoroutineScope? = null
    private var guardSupervisor: CompletableJob? = null

    /**
     * 守卫导航使用的协程作用域。
     *
     * 延迟到首次真正需要时才解析 `Dispatchers.Main`：没有守卫的纯栈操作不依赖主线程调度器，
     * 也便于在无 Android 主循环的单元测试中直接构造控制器。
     * 外部传入 `providedScope` 时挂为其子作用域，宿主取消时本作用域一并取消。
     */
    private val scope: CoroutineScope
        get() = synchronized(scopeLock) {
            guardScope?.let { return it }
            val base = providedScope?.coroutineContext ?: Dispatchers.Main.immediate
            val parent = base[Job]
            val supervisor = if (parent != null) SupervisorJob(parent) else SupervisorJob()
            guardSupervisor = supervisor
            CoroutineScope(base + supervisor).also { guardScope = it }
        }

    /** 当前目的地；栈为空时抛出明确异常，提示宿主先调用 [reset]。 */
    val current: DuskRoute
        get() = backStack.lastOrNull()
            ?: error(
                DuskErrorText.resolveKey(
                    "dusk_error_navigation_stack_empty_call_reset_root_set",
                ),
            )

    /** 返回栈快照，顺序为从根到栈顶。 */
    val stack: List<DuskRoute>
        get() = backStack.toList()

    /** 供 Compose 承载直接观察的可变栈，宿主不可见。 */
    internal val displayStack: List<DuskRoute>
        get() = backStack

    /**
     * 压入一个新目的地。
     *
     * 配置了守卫时在控制器内部协程中异步过链，多次守卫导航按提交顺序串行执行；
     * 没有守卫时同步入栈，便于宿主在点击回调中立即读到新栈。
     * 守卫挂起期间栈被 pop/reset/finish 等操作修改或控制器已关闭时，迟到的结果会被丢弃。
     */
    fun navigate(route: DuskRoute) {
        if (guardChain.isEmpty) {
            backStack.add(route)
            resultMailboxes.add(resultStore.createMailbox())
            stackVersion += 1
            return
        }
        enqueueGuarded(route) { resolved ->
            backStack.add(resolved)
            resultMailboxes.add(resultStore.createMailbox())
        }
    }

    /** 替换当前目的地；栈为空时等同于压入。守卫语义与 [navigate] 一致。 */
    fun replace(route: DuskRoute) {
        if (guardChain.isEmpty) {
            replaceNow(route)
            stackVersion += 1
            return
        }
        enqueueGuarded(route) { resolved -> replaceNow(resolved) }
    }

    /** 弹出栈顶目的地；栈为空时返回 `false`。 */
    fun pop(): Boolean {
        if (backStack.isEmpty()) return false
        backStack.removeAt(backStack.lastIndex)
        resultMailboxes.removeAt(resultMailboxes.lastIndex).close()
        stackVersion += 1
        return true
    }

    /**
     * 回退到指定目的地。
     *
     * @param route 目标目的地，使用栈中最后一次出现的位置。
     * @param inclusive 为 `true` 时连同目标一起弹出，否则保留目标。
     * @return 是否确实移除了页面；目标不存在、没有可弹出的页面或会把栈清空时返回 `false`。
     */
    fun popTo(route: DuskRoute, inclusive: Boolean = false): Boolean {
        val index = backStack.indexOfLast { it == route }
        if (index < 0) return false
        val targetSize = if (inclusive) index else index + 1
        if (targetSize == 0 || targetSize >= backStack.size) return false
        while (backStack.size > targetSize) {
            backStack.removeAt(backStack.lastIndex)
            resultMailboxes.removeAt(resultMailboxes.lastIndex).close()
        }
        stackVersion += 1
        return true
    }

    /** 清空返回栈并放入新的根目的地。 */
    fun reset(root: DuskRoute) {
        val previous = resultMailboxes.toList()
        resultMailboxes.clear()
        backStack.clear()
        previous.forEach(DuskNavResultMailbox::close)
        backStack.add(root)
        resultMailboxes.add(resultStore.createMailbox())
        stackVersion += 1
    }

    /**
     * 结束当前目的地并向前一个目的地回传结果。
     *
     * 栈内不足两个页面时不产生任何副作用；结果写入前一个条目实例的邮箱，随后弹出当前条目。
     * 被弹出条目的邮箱及其未消费结果一并丢弃。
     */
    fun finish(result: DuskRouteResult? = null) {
        if (backStack.size < 2) return
        if (result != null) {
            resultMailboxes[resultMailboxes.lastIndex - 1].publish(result)
        }
        backStack.removeAt(backStack.lastIndex)
        resultMailboxes.removeAt(resultMailboxes.lastIndex).close()
        stackVersion += 1
    }

    /**
     * 接收其他目的地回传给当前目的地的结果。
     *
     * 流在收集时绑定当前返回栈条目实例的邮箱；同一路由重复压栈时各实例拥有独立邮箱，
     * 旧实例离栈后收集流结束且不能截走新实例结果。控制器关闭或进程重建后不会恢复旧结果。
     * 载荷为空的结果不会触发发射。
     *
     * 载荷来自外部输入（含 H5 回传），解码失败的单条结果会被消费并跳过，同时写入日志并调用
     * [com.lzq.dusk.navigation.config.DuskNavigationConfig.onDecodeError] 供宿主观测；
     * 流本身不会终止，后续结果仍可继续接收。
     *
     * @param serializer 结果载荷的序列化器，由调用方显式提供，框架不做反射。
     */
    fun <T : Any> results(serializer: KSerializer<T>): Flow<T> = flow {
        val mailbox = currentMailbox()
        while (currentCoroutineContext().isActive) {
            val result = mailbox.await() ?: return@flow
            val payload = result.payload ?: continue
            val decoded = try {
                navigationJson.decodeFromString(serializer, payload)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                reportResultDecodeFailure(payload, error)
                continue
            }
            emit(decoded)
        }
    }

    /**
     * 上报一条无法解码的结果载荷。
     *
     * 结果已从邮箱出队，只能消费一次。这里仅借宿主的解码接管回调让失败可被观测，回调返回的兜底
     * 路由对结果没有意义；宿主回调自身的异常同样不得终止结果流，只记录日志。
     */
    private fun reportResultDecodeFailure(payload: String, error: Throwable) {
        DuskLog.w(TAG, "导航结果载荷解码失败，已跳过该结果", error)
        val onDecodeError = DuskNavigationRuntime.options().onDecodeError ?: return
        try {
            // 宿主若沿用页面解码的习惯返回兜底路由，对结果回传没有意义，这里明确告知不会被使用。
            if (onDecodeError(payload, error) != null) {
                DuskLog.w(TAG, "结果载荷解码失败时宿主返回的兜底路由不会被使用")
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (hostError: Exception) {
            DuskLog.w(TAG, "宿主的解码接管回调处理结果解码失败时抛出异常", hostError)
        }
    }

    /** 测试与内部使用的可等待导航：返回本次导航是否真正入栈。 */
    internal suspend fun navigateAwait(route: DuskRoute): Boolean =
        guardedAwait(route) { resolved -> backStack.add(resolved) }

    /** 测试与内部使用的可等待替换：返回本次替换是否真正生效。 */
    internal suspend fun replaceAwait(route: DuskRoute): Boolean =
        guardedAwait(route) { resolved -> replaceNow(resolved) }

    /**
     * 取消所有在途守卫导航。
     *
     * 供导航宿主离场时调用：迟到的守卫结果不得再修改返回栈，但控制器未来仍可继续使用。
     */
    internal fun cancelPendingNavigations() {
        synchronized(scopeLock) { guardSupervisor?.cancelChildren() }
    }

    /** 随控制器销毁关闭守卫作用域，迟到的守卫结果与后续守卫导航都会被取消或忽略。 */
    internal fun close() {
        closed = true
        synchronized(scopeLock) {
            guardSupervisor?.cancel()
            guardSupervisor = null
            guardScope = null
        }
        resultMailboxes.forEach(DuskNavResultMailbox::close)
    }

    /** 把一次守卫导航放入串行队列，并在写栈前校验栈版本与关闭状态。 */
    private fun enqueueGuarded(route: DuskRoute, onResolved: (DuskRoute) -> Unit) {
        if (closed) return
        scope.launch {
            navigationMutex.withLock {
                if (closed) return@withLock
                val version = stackVersion
                val from = backStack.lastOrNull()
                val resolved = guardChain.resolve(route, from) ?: return@withLock
                // 守卫挂起期间栈被 pop/reset/finish 或控制器已销毁时，本次导航作废，不得写回旧栈。
                if (closed || version != stackVersion || !currentCoroutineContext().isActive) return@withLock
                onResolved(resolved)
                stackVersion += 1
            }
        }
    }

    private suspend fun guardedAwait(route: DuskRoute, onResolved: (DuskRoute) -> Unit): Boolean =
        navigationMutex.withLock {
            if (closed) return@withLock false
            val version = stackVersion
            val resolved = guardChain.resolve(route, backStack.lastOrNull()) ?: return@withLock false
            if (closed || version != stackVersion || !currentCoroutineContext().isActive) return@withLock false
            onResolved(resolved)
            stackVersion += 1
            true
        }

    private fun replaceNow(route: DuskRoute) {
        if (backStack.isEmpty()) {
            backStack.add(route)
            resultMailboxes.add(resultStore.createMailbox())
        } else {
            val index = backStack.lastIndex
            backStack[backStack.lastIndex] = route
            resultMailboxes[index].close()
            resultMailboxes[index] = resultStore.createMailbox()
        }
    }

    private fun currentMailbox(): DuskNavResultMailbox =
        resultMailboxes.lastOrNull() ?: error(
            DuskErrorText.resolveKey("dusk_error_navigation_stack_empty_call_reset_root_set"),
        )

    private companion object {
        /** 结果载荷解码配置：忽略新增字段，保证后端或宿主扩字段后旧版本仍可读。 */
        val navigationJson = Json { ignoreUnknownKeys = true }

        /** 日志标签；不声明为 const，避免以公开静态字段进入二进制兼容清单。 */
        val TAG: String = "DuskNav"
    }
}
