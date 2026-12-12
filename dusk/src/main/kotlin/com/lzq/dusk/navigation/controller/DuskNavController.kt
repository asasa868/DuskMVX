/**
 * @projectName com.lzq.dusk.navigation
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 01:20
 * @version 2.2.0
 * @description: 返回栈控制器
 *
 * 包装 Navigation 3 的 [NavBackStack]，向宿主只暴露只读栈与受控操作；可变栈不对外泄漏，
 * 避免宿主绕过守卫与结果回传直接改栈。结果按目的地条目标识排队，进程重建后仍可读取。
 */
package com.lzq.dusk.navigation.controller

import androidx.navigation3.runtime.NavBackStack
import com.lzq.dusk.navigation.guard.DuskNavGuardChain
import com.lzq.dusk.navigation.route.DuskRoute
import com.lzq.dusk.navigation.route.DuskRouteResult
import com.lzq.dusk.navigation.route.routeKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json

/**
 * 路由控制器。
 *
 * 实例由 [DuskNavigation.controller] 或 `rememberDuskNavController()` 创建，宿主不应自行构造。
 */
class DuskNavController internal constructor(
    private val backStack: NavBackStack<DuskRoute>,
    private val resultStore: DuskNavResultStore = DuskNavResultStore(),
    private val guardChain: DuskNavGuardChain = DuskNavGuardChain(),
    private val providedScope: CoroutineScope? = null,
) {
    /**
     * 守卫导航使用的协程作用域。
     *
     * 延迟到首次真正需要时才解析 `Dispatchers.Main`：没有守卫的纯栈操作不依赖主线程调度器，
     * 也便于在无 Android 主循环的单元测试中直接构造控制器。
     */
    private val scope: CoroutineScope by lazy(LazyThreadSafetyMode.NONE) {
        providedScope ?: CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    }

    /** 当前目的地；栈为空时抛出明确异常，提示宿主先调用 [reset]。 */
    val current: DuskRoute
        get() = backStack.lastOrNull() ?: error("导航栈为空，请先调用 reset(root) 设置根目的地")

    /** 返回栈快照，顺序为从根到栈顶。 */
    val stack: List<DuskRoute>
        get() = backStack.toList()

    /** 供 Compose 承载直接观察的可变栈，宿主不可见。 */
    internal val displayStack: List<DuskRoute>
        get() = backStack

    /**
     * 压入一个新目的地。
     *
     * 配置了守卫时在控制器内部协程中异步过链；没有守卫时同步入栈，便于宿主在点击回调中立即读到新栈。
     */
    fun navigate(route: DuskRoute) {
        if (guardChain.isEmpty) {
            backStack.add(route)
            return
        }
        scope.launch {
            val resolved = guardChain.resolve(route, backStack.lastOrNull()) ?: return@launch
            backStack.add(resolved)
        }
    }

    /** 替换当前目的地；栈为空时等同于压入。守卫语义与 [navigate] 一致。 */
    fun replace(route: DuskRoute) {
        if (guardChain.isEmpty) {
            replaceNow(route)
            return
        }
        scope.launch {
            val resolved = guardChain.resolve(route, backStack.lastOrNull()) ?: return@launch
            replaceNow(resolved)
        }
    }

    /** 弹出栈顶目的地；栈为空时返回 `false`。 */
    fun pop(): Boolean {
        if (backStack.isEmpty()) return false
        backStack.removeAt(backStack.lastIndex)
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
        }
        return true
    }

    /** 清空返回栈并放入新的根目的地。 */
    fun reset(root: DuskRoute) {
        backStack.clear()
        backStack.add(root)
    }

    /**
     * 结束当前目的地并向前一个目的地回传结果。
     *
     * 栈内不足两个页面时不产生任何副作用；结果写入前一个目的地的结果邮箱，随后弹出当前页面。
     */
    fun finish(result: DuskRouteResult? = null) {
        if (backStack.size < 2) return
        if (result != null) {
            resultStore.publish(backStack[backStack.lastIndex - 1].routeKey(), result)
        }
        backStack.removeAt(backStack.lastIndex)
    }

    /**
     * 接收其他目的地回传给当前目的地的结果。
     *
     * 流在收集时按当前目的地确定邮箱；同一目的地被重复压栈时共享同一邮箱（与 Navigation 3 的
     * `contentKey` 语义一致）。载荷为空的结果不会触发发射。
     *
     * @param serializer 结果载荷的序列化器，由调用方显式提供，框架不做反射。
     */
    fun <T : Any> results(serializer: KSerializer<T>): Flow<T> = flow {
        val targetKey = current.routeKey()
        while (currentCoroutineContext().isActive) {
            val result = resultStore.await(targetKey)
            val payload = result.payload ?: continue
            emit(navigationJson.decodeFromString(serializer, payload))
        }
    }

    /** 测试与内部使用的可等待导航：返回本次导航是否真正入栈。 */
    internal suspend fun navigateAwait(route: DuskRoute): Boolean {
        val resolved = guardChain.resolve(route, backStack.lastOrNull()) ?: return false
        backStack.add(resolved)
        return true
    }

    /** 测试与内部使用的可等待替换：返回本次替换是否真正生效。 */
    internal suspend fun replaceAwait(route: DuskRoute): Boolean {
        val resolved = guardChain.resolve(route, backStack.lastOrNull()) ?: return false
        replaceNow(resolved)
        return true
    }

    private fun replaceNow(route: DuskRoute) {
        if (backStack.isEmpty()) {
            backStack.add(route)
        } else {
            backStack[backStack.lastIndex] = route
        }
    }

    private companion object {
        /** 结果载荷解码配置：忽略新增字段，保证后端或宿主扩字段后旧版本仍可读。 */
        val navigationJson = Json { ignoreUnknownKeys = true }
    }
}
