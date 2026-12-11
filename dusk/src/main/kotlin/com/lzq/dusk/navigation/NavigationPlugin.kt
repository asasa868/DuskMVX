/**
 * @projectName com.lzq.dusk.navigation
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 01:20
 * @version 2.2.0
 * @description: 导航内置插件
 *
 * 默认随 `STARTUP` 阶段安装，安装动作只冻结深链、守卫与事件回调，
 * 不创建返回栈、不构造控制器、不做任何 IO，返回栈在宿主首次承载时才建立。
 */
package com.lzq.dusk.navigation

import com.lzq.dusk.core.plugin.BuiltInPluginIds
import com.lzq.dusk.core.plugin.DuskPlugin
import com.lzq.dusk.core.plugin.DuskPluginContext
import com.lzq.dusk.core.plugin.InitStage

/** 内置导航插件。 */
object NavigationPlugin : DuskPlugin<DuskNavigationConfig> {
    override val id: String = BuiltInPluginIds.NAVIGATION

    override val stage: InitStage = InitStage.STARTUP

    override val dependencies: Set<String> = setOf(BuiltInPluginIds.CORE)

    override fun createConfig(): DuskNavigationConfig = DuskNavigationConfig()

    override fun install(context: DuskPluginContext, config: DuskNavigationConfig) {
        DuskNavigationRuntime.install(config.snapshot())
        context.onRollback { DuskNavigationRuntime.reset() }
    }
}
