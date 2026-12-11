/**
 * @projectName com.lzq.dusk.webview
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 01:46
 * @version 2.0.0
 * @description: WebView 内置懒插件
 *
 * 默认随 `STARTUP` 阶段登记，安装动作只冻结白名单、超时与安全默认策略，
 * 不加载 Chromium 内核、不创建任何 WebView，满足「冷启绝不触碰内核」。
 */
package com.lzq.dusk.webview.core

import com.lzq.dusk.core.plugin.BuiltInPluginIds
import com.lzq.dusk.core.plugin.DuskPlugin
import com.lzq.dusk.core.plugin.DuskPluginContext

/** WebView 插件配置。 */
class WebViewConfig {
    /** 允许的协议集合，只接受 `https` 与 `http`。 */
    var allowedSchemes: MutableSet<String> = mutableSetOf("https", "http")

    /** 加载超时秒数。 */
    var timeoutSeconds: Long = 20L

    /** 算法暗色策略。 */
    var darkMode: DuskWebViewDarkMode = DuskWebViewDarkMode.ALGORITHMIC

    /** 多进程数据目录后缀，空值表示不设置。 */
    var dataDirectorySuffix: String? = null

    /** 冻结为不可变策略。 */
    internal fun snapshot(): DuskWebViewPolicy = DuskWebViewPolicy(
        allowedSchemes = allowedSchemes.toSet(),
        timeoutSeconds = timeoutSeconds,
        darkMode = darkMode,
        dataDirectorySuffix = dataDirectorySuffix,
    )
}

/** 内置 WebView 插件。 */
object WebViewPlugin : DuskPlugin<WebViewConfig> {
    override val id: String = BuiltInPluginIds.WEBVIEW

    override val dependencies: Set<String> = setOf(BuiltInPluginIds.CORE)

    override fun createConfig(): WebViewConfig = WebViewConfig()

    override fun install(context: DuskPluginContext, config: WebViewConfig) {
        DuskWebViewRuntime.install(config.snapshot())
        context.onRollback { DuskWebViewRuntime.reset() }
    }
}
