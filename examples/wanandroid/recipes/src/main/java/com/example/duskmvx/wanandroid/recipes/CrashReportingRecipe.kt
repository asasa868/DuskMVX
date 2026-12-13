/**
 * @projectName com.example.duskmvx.wanandroid.recipes
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 三方崩溃上报接入配方
 *
 * 框架的 CrashPlugin 负责捕获、落盘与链式转发；宿主把 listener 接到
 * Bugly / Crashlytics 等 SDK 即可，不需要替换系统默认处理器。
 */
package com.example.duskmvx.wanandroid.recipes

import com.lzq.dusk.core.plugin.DuskConfiguration
import com.lzq.dusk.core.plugin.builtin.CrashPlugin

// region snippet:recipe.crash-reporting
/**
 * 安装崩溃插件并把异常转发给宿主上报器（Bugly / Crashlytics 等）。
 *
 * 插件自身仍会落盘，并按 `chainPreviousHandler` 交还前任处理器；
 * [reporter] 内只做 SDK 上报，不要再向外抛异常，否则会掩盖原始崩溃。
 */
fun DuskConfiguration.Builder.installCrashReporting(
    reporter: (thread: Thread, throwable: Throwable) -> Unit,
) {
    install(CrashPlugin) {
        enabled = true
        chainPreviousHandler = true
        listener = { thread, throwable -> reporter(thread, throwable) }
    }
}
// endregion snippet:recipe.crash-reporting
