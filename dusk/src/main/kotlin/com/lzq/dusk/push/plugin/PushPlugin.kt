/**
 * @projectName com.lzq.dusk.push
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 推送能力内置插件
 *
 * 默认 `DEFERRED`：插件自身不在 `Application` 阶段注册任何通道，也不读取 Token。
 * 宿主应在隐私同意后调用 `Dusk.activateDeferred()`，再通过 `DuskPush.client()`
 * 注册各厂商适配器。
 */
package com.lzq.dusk.push.plugin

import com.lzq.dusk.core.plugin.BuiltInPluginIds
import com.lzq.dusk.core.plugin.DuskPlugin
import com.lzq.dusk.core.plugin.DuskPluginContext
import com.lzq.dusk.core.plugin.InitStage

/** 内置推送插件。 */
object PushPlugin : DuskPlugin<PushConfig> {
    override val id: String = BuiltInPluginIds.PUSH

    override val stage: InitStage = InitStage.DEFERRED

    override val dependencies: Set<String> = setOf(BuiltInPluginIds.CORE)

    override fun createConfig(): PushConfig = PushConfig()

    override fun install(context: DuskPluginContext, config: PushConfig) {
        val options = config.snapshot()
        // 显式关闭时保持客户端不可用，宿主可在后续初始化流程中重新决定。
        if (options.enabled == false) return
        PushRuntime.install(options, context::onRollback)
    }
}
