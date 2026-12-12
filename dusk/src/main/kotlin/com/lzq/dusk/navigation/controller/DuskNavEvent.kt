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
package com.lzq.dusk.navigation.controller

import com.lzq.dusk.navigation.route.DuskRoute

/** 导航过程中可被宿主观测的异常事件。 */
sealed interface DuskNavEvent {
    /** 守卫执行抛出异常，本次导航按取消处理。 */
    data class GuardFailed(val target: DuskRoute, val cause: Throwable) : DuskNavEvent

    /** 重定向次数超过上限，本次导航按取消处理。 */
    data class RedirectLimitExceeded(val target: DuskRoute, val limit: Int) : DuskNavEvent

    /** 深链已匹配到路由，但当前没有可用的导航控制器接管。 */
    data class DeepLinkUnattached(val uri: String) : DuskNavEvent

    /** H5 地址不在白名单内，已拒绝加载。 */
    data class H5UrlRejected(val url: String) : DuskNavEvent

    /** H5 域外地址按配置转交系统浏览器。 */
    data class H5ExternalOpened(val url: String, val opened: Boolean) : DuskNavEvent

    /** H5 页面发来无法处理的消息，已回执失败。 */
    data class H5MessageIgnored(val type: String, val payload: String?) : DuskNavEvent
}
