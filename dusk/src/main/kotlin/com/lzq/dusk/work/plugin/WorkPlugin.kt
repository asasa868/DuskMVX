/**
 * @projectName com.lzq.dusk.work
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 19:46
 * @version 2.1.0
 * @description: 后台能力内置插件
 *
 * 默认随 `STARTUP` 阶段安装，安装动作只冻结配置与宿主上下文，
 * 不创建 `WorkManager`、不建通知渠道、不起线程，满足「冷启零后台初始化」。
 */
package com.lzq.dusk.work.plugin

import com.lzq.dusk.core.plugin.BuiltInPluginIds
import com.lzq.dusk.core.plugin.DuskPlugin
import com.lzq.dusk.core.plugin.DuskPluginContext
import com.lzq.dusk.core.plugin.InitStage
import com.lzq.dusk.work.runtime.DuskWorkRuntime
import com.lzq.dusk.work.runtime.WorkConfig

/** 内置后台能力插件。 */
object WorkPlugin : DuskPlugin<WorkConfig> {
    override val id: String = BuiltInPluginIds.WORK

    override val stage: InitStage = InitStage.STARTUP

    override val dependencies: Set<String> = setOf(BuiltInPluginIds.CORE)

    override fun createConfig(): WorkConfig = WorkConfig()

    override fun install(context: DuskPluginContext, config: WorkConfig) {
        val options = config.snapshot()
        // 宿主显式关闭时连运行时都不登记，门面调用会给出明确异常。
        if (!options.enabled) return
        DuskWorkRuntime.install(options, context.application)
        context.onRollback { DuskWorkRuntime.reset() }
    }
}
