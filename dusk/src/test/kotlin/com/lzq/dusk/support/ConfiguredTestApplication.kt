/**
 * @projectName com.lzq.dusk.support
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 01:35
 * @version 2.0.0
 * @description: 覆写配置的测试应用
 *
 * 只覆写日志配置，用于验证宿主配置对内置默认配置的覆盖优先级。
 */
package com.lzq.dusk.support

import com.lzq.dusk.DuskApplication
import com.lzq.dusk.core.plugin.DuskConfiguration
import com.lzq.dusk.core.plugin.builtin.LoggingPlugin

/** 仅覆写日志插件的宿主应用。 */
class ConfiguredTestApplication : DuskApplication() {
    override fun configureDusk(builder: DuskConfiguration.Builder) {
        builder.install(LoggingPlugin) { enabled = true }
    }
}
