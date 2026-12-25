/**
 * @projectName com.lzq.dusk.debug
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 调试能力内置插件
 *
 * `STARTUP` 阶段安装且依赖 `Core` 与 `Network`：在首次网络请求前登记抓包钩子。
 * 仅在 `Core.debug == true` 且配置未显式关闭时生效，Release 构建保持零挂载。
 */
package com.lzq.dusk.debug.plugin

import com.lzq.dusk.core.plugin.BuiltInPluginIds
import com.lzq.dusk.core.plugin.DuskPlugin
import com.lzq.dusk.core.plugin.DuskPluginContext
import com.lzq.dusk.core.plugin.InitStage

/** 内置调试插件。 */
object DebugPlugin : DuskPlugin<DebugConfig> {
    override val id: String = BuiltInPluginIds.DEBUG

    override val stage: InitStage = InitStage.STARTUP

    override val dependencies: Set<String> = setOf(BuiltInPluginIds.CORE, BuiltInPluginIds.NETWORK)

    override fun createConfig(): DebugConfig = DebugConfig()

    override fun install(context: DuskPluginContext, config: DebugConfig) {
        context.onRollback { DebugRuntime.reset() }
        DebugRuntime.install(context.container, config)
    }
}
