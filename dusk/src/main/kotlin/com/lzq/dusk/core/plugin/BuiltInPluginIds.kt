/**
 * @projectName com.lzq.dusk.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 16:49
 * @version 2.0.0
 * @description: 内置插件稳定标识
 *
 * 仅提供当前阶段公开契约，调用方负责显式配置与生命周期管理。
 */
package com.lzq.dusk.core.plugin

/** 提供默认插件的稳定标识，不承担插件创建或安装职责。 */
object BuiltInPluginIds {
    const val CORE: String = "core"
    const val LOGGING: String = "logging"
    const val CRASH: String = "crash"
    const val NETWORK: String = "network"
    const val STORAGE: String = "storage"
    const val WEBVIEW: String = "webview"
    const val WORK: String = "work"
    const val NAVIGATION: String = "dusk.navigation"
    const val AUTH: String = "dusk.auth"
    const val MEDIA: String = "dusk.media"
    const val CAMERA: String = "dusk.camera"
    const val TELEMETRY: String = "dusk.telemetry"
    const val PUSH: String = "dusk.push"
    const val DEBUG: String = "dusk.debug"
}
