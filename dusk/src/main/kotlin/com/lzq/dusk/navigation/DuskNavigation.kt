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
import androidx.navigation3.runtime.NavBackStack

/** 深链解析与分发入口。 */
object DuskNavigation {
    /**
     * 解析深链为路由，不执行导航。
     *
     * 按配置顺序尝试，第一条命中且成功构造路由的规则生效。
     *
     * @return 命中的路由；未命中、URI 非法或构造返回空值时返回空值。
     */
    fun parseDeepLink(uri: Uri): DuskRoute? {
        val options = DuskNavigationRuntime.options()
        options.deepLinks.forEach { link ->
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

    /** 用已安装的配置创建控制器；插件未安装时使用空配置。 */
    fun controller(backStack: NavBackStack<DuskRoute>): DuskNavController {
        val options = DuskNavigationRuntime.options()
        return DuskNavController(
            backStack = backStack,
            guardChain = DuskNavGuardChain(options.guards, onEvent = options.onEvent),
        )
    }
}
