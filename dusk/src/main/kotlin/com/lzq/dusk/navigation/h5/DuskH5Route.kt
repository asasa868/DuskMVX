/**
 * @projectName com.lzq.dusk.navigation
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 02:05
 * @version 2.2.0
 * @description: H5 一等目的地契约
 *
 * H5 页面与原生页面同为强类型路由，可参与返回栈、结果回传与守卫链；
 * 容器安全策略由 webview 能力统一提供，导航包不自行实现网页加载。
 */
package com.lzq.dusk.navigation.h5

import com.lzq.dusk.navigation.route.DuskRoute
import kotlinx.serialization.Serializable

/**
 * H5 页面目的地。
 *
 * @param url 页面地址，必须通过 WebView 安全策略与 H5 主机白名单校验。
 * @param title 页面标题，供宿主展示或埋点使用，框架不强制渲染。
 * @param params 业务参数，原样携带给宿主页面，不参与安全判断。
 */
@Serializable
data class DuskH5Route(
    val url: String,
    val title: String? = null,
    val params: Map<String, String> = emptyMap(),
) : DuskRoute

/** H5 域外跳转策略。 */
enum class DuskH5ExternalPolicy {
    /** 直接拒绝，停留在当前页。 */
    DENY,

    /** 交给系统浏览器打开。 */
    OPEN_EXTERNAL,
}
