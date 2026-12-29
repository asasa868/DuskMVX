/**
 * @projectName com.lzq.dusk.navigation
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 01:20
 * @version 2.2.0
 * @description: 导航守卫与顺序拦截链
 *
 * 守卫在导航真正入栈前串行执行，可以安全地做挂起 IO（登录态校验、权限确认等）；
 * 重定向以新目标重新过整条链，超过上限或守卫抛异常时统一按取消处理并上报事件。
 */
package com.lzq.dusk.navigation.guard

import androidx.annotation.MainThread
import com.lzq.dusk.navigation.controller.DuskNavEvent
import com.lzq.dusk.navigation.route.DuskRoute
import kotlinx.coroutines.CancellationException

/**
 * 导航守卫。
 *
 * 实现方应在需要拦截时返回 [DuskNavGuardResult.Cancel] 或 [DuskNavGuardResult.Redirect]，
 * 放行时返回 [DuskNavGuardResult.Proceed]。
 */
interface DuskNavGuard {
    /**
     * 拦截一次导航。
     *
     * @param target 本次准备进入的目的地（重定向后为新目标）。
     * @param from 导航发起时所在的当前目的地，空值表示栈内还没有页面。
     */
    @MainThread
    suspend fun intercept(target: DuskRoute, from: DuskRoute?): DuskNavGuardResult
}

/** 守卫对一次导航的处置结果。 */
sealed interface DuskNavGuardResult {
    /** 放行当前目标。 */
    data object Proceed : DuskNavGuardResult

    /** 改为进入另一个目标，并从链首重新执行。 */
    data class Redirect(val route: DuskRoute) : DuskNavGuardResult

    /** 取消本次导航，返回栈保持不变。 */
    data object Cancel : DuskNavGuardResult
}

/**
 * 顺序执行守卫链。
 *
 * @param guards 按声明顺序执行的守卫。
 * @param maxRedirects 允许的最大重定向次数，默认 8；超限按取消处理。
 * @param onEvent 可观测事件回调，只上报异常与超限，不影响导航结果。
 */
internal class DuskNavGuardChain(
    private val guards: List<DuskNavGuard> = emptyList(),
    private val maxRedirects: Int = MAX_REDIRECTS,
    private val onEvent: ((DuskNavEvent) -> Unit)? = null,
) {
    /** 没有守卫时可以直接同步入栈，避免不必要的协程调度。 */
    val isEmpty: Boolean get() = guards.isEmpty()

    /**
     * 求出最终应该进入的目的地。
     *
     * @return 放行后的目标；被取消、守卫异常或重定向超限时返回空值。
     */
    suspend fun resolve(target: DuskRoute, from: DuskRoute?): DuskRoute? {
        var current = target
        var redirects = 0
        while (true) {
            var redirected: DuskRoute? = null
            for (guard in guards) {
                val result = try {
                    guard.intercept(current, from)
                } catch (cancellation: CancellationException) {
                    // 协程取消必须继续向上传播，不能伪装成普通拦截失败。
                    throw cancellation
                } catch (cause: Throwable) {
                    onEvent?.invoke(DuskNavEvent.GuardFailed(current, cause))
                    return null
                }
                when (result) {
                    DuskNavGuardResult.Proceed -> Unit
                    DuskNavGuardResult.Cancel -> return null
                    is DuskNavGuardResult.Redirect -> {
                        redirects += 1
                        if (redirects > maxRedirects) {
                            onEvent?.invoke(DuskNavEvent.RedirectLimitExceeded(current, maxRedirects))
                            return null
                        }
                        redirected = result.route
                        break
                    }
                }
            }
            if (redirected == null) return current
            current = redirected
        }
    }

    internal companion object {
        /** 重定向重入上限，防止守卫之间互相跳转形成死循环。 */
        const val MAX_REDIRECTS: Int = 8
    }
}
