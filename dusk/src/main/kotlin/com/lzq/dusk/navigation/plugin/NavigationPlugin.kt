/**
 * @projectName com.lzq.dusk.navigation
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 01:20
 * @version 2.2.0
 * @description: 导航内置插件
 *
 * 默认随 `STARTUP` 阶段安装，安装动作只冻结配置与宿主上下文；
 * 远端路由配置刷新投递到后台协程，不创建返回栈、不构造控制器、不阻塞启动。
 */
package com.lzq.dusk.navigation.plugin

import com.lzq.dusk.core.plugin.BuiltInPluginIds
import com.lzq.dusk.core.plugin.DuskPlugin
import com.lzq.dusk.core.plugin.DuskPluginContext
import com.lzq.dusk.core.plugin.InitStage
import com.lzq.dusk.navigation.config.DuskNavigationConfig
import com.lzq.dusk.navigation.config.DuskNavigationRuntime

/** 内置导航插件。 */
object NavigationPlugin : DuskPlugin<DuskNavigationConfig> {
    override val id: String = BuiltInPluginIds.NAVIGATION

    override val stage: InitStage = InitStage.STARTUP

    override val dependencies: Set<String> = setOf(BuiltInPluginIds.CORE)

    override fun createConfig(): DuskNavigationConfig = DuskNavigationConfig()

    override fun install(context: DuskPluginContext, config: DuskNavigationConfig) {
        DuskNavigationRuntime.install(config.snapshot(), context.application)
        context.onRollback { DuskNavigationRuntime.reset() }
    }
}
