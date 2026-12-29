/**
 * @projectName com.lzq.dusk.navigation
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 01:20
 * @version 2.2.0
 * @description: 导航能力入口
 *
 * 对外提供控制器创建、深链解析与分发；配置来自已安装的导航插件，未安装时使用空配置。
 */
package com.lzq.dusk.navigation

import android.net.Uri
import androidx.annotation.AnyThread
import androidx.annotation.MainThread
import androidx.navigation3.runtime.NavBackStack
import com.lzq.dusk.navigation.config.DuskNavigationRuntime
import com.lzq.dusk.navigation.config.DuskRouteConfigState
import com.lzq.dusk.navigation.controller.DuskNavController
import com.lzq.dusk.navigation.controller.DuskNavEvent
import com.lzq.dusk.navigation.guard.DuskNavGuardChain
import com.lzq.dusk.navigation.payload.DuskRoutePayload
import com.lzq.dusk.navigation.payload.DuskRouteRegistry
import com.lzq.dusk.navigation.payload.DuskRouteResolution
import com.lzq.dusk.navigation.route.DuskRoute
import kotlinx.coroutines.flow.StateFlow

/** 深链解析与分发入口。 */
object DuskNavigation {
    /**
     * 解析深链为路由，不执行导航。
     *
     * 按配置顺序尝试，第一条命中且成功构造路由的规则生效。
     *
     * @return 命中的路由；未命中、URI 非法或构造返回空值时返回空值。
     */
    @AnyThread
    fun parseDeepLink(uri: Uri): DuskRoute? {
        val options = DuskNavigationRuntime.options()
        val candidates = options.deepLinks + DuskNavigationRuntime.resolver().configDeepLinks()
        candidates.forEach { link ->
            val params = runCatching { link.match(uri) }.getOrNull() ?: return@forEach
            val route = runCatching { link.build(params) }.getOrNull() ?: return@forEach
            return route
        }
        return null
    }

    /**
     * 处理外部深链：命中后经守卫链导航。
     *
     * 当前没有已挂载的 [DuskNavHost] 时不会导航，只上报 [DuskNavEvent.DeepLinkUnattached]。
     *
     * @return 是否命中并已发起导航。
     */
    @MainThread
    fun handleDeepLink(uri: Uri): Boolean {
        val route = parseDeepLink(uri) ?: return false
        val controller = DuskNavigationRuntime.activeController
        if (controller == null) {
            DuskNavigationRuntime.options().onEvent?.invoke(DuskNavEvent.DeepLinkUnattached(uri.toString()))
            return false
        }
        controller.navigate(route)
        return true
    }

    /** 解析一条后端页面指令，不执行导航。 */
    @AnyThread
    fun resolve(raw: String): DuskRouteResolution = DuskNavigationRuntime.resolver().resolve(raw)

    /** 解析一条已解码的页面指令，不执行导航。 */
    @AnyThread
    fun resolve(payload: DuskRoutePayload): DuskRouteResolution = DuskNavigationRuntime.resolver().resolve(payload)

    /**
     * 解析页面指令并经守卫链导航。
     *
     * @return 是否解析成功且已发起导航。
     */
    @MainThread
    fun navigateByPayload(raw: String): Boolean =
        navigateByPayload(raw, DuskNavigationRuntime.activeController)

    /** 供 H5 桥等已持有控制器的场景使用，避免依赖全局挂载状态。 */
    @MainThread
    internal fun navigateByPayload(raw: String, controller: DuskNavController?): Boolean {
        val resolution = resolve(raw)
        val route = (resolution as? DuskRouteResolution.Resolved)?.route ?: return false
        if (controller == null) return false
        controller.navigate(route)
        return true
    }

    /** 在后台刷新一次远端路由配置，失败自动回退缓存或默认值。 */
    @AnyThread
    fun refreshRouteConfig() = DuskNavigationRuntime.refresh()

    /** 观察当前路由配置来源、刷新时间与最近错误。 */
    @AnyThread
    fun routeConfigState(): StateFlow<DuskRouteConfigState> = DuskNavigationRuntime.routeConfigState()

    /** 返回页面注册表，宿主可随时追加或覆盖页面解码器。 */
    @AnyThread
    fun registry(): DuskRouteRegistry = DuskNavigationRuntime.registry()

    /** 用已安装的配置创建控制器；插件未安装时使用空配置。 */
    @MainThread
    fun controller(backStack: NavBackStack<DuskRoute>): DuskNavController {
        val options = DuskNavigationRuntime.options()
        return DuskNavController(
            backStack = backStack,
            guardChain = DuskNavGuardChain(options.guards, onEvent = options.onEvent),
        )
    }
}
