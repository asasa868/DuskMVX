/**
 * @projectName com.lzq.dusk.navigation
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 01:20
 * @version 2.2.0
 * @description: 导航可观测事件
 *
 * 守卫异常与重定向超限不会抛给宿主，而是按取消处理并通过该事件流回调，
 * 便于宿主上报监控而不影响导航主流程。
 */
package com.lzq.dusk.navigation

/** 导航过程中可被宿主观测的异常事件。 */
sealed interface DuskNavEvent {
    /** 守卫执行抛出异常，本次导航按取消处理。 */
    data class GuardFailed(val target: DuskRoute, val cause: Throwable) : DuskNavEvent

    /** 重定向次数超过上限，本次导航按取消处理。 */
    data class RedirectLimitExceeded(val target: DuskRoute, val limit: Int) : DuskNavEvent

    /** 深链已匹配到路由，但当前没有可用的导航控制器接管。 */
    data class DeepLinkUnattached(val uri: String) : DuskNavEvent
}
