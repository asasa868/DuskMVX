/**
 * @projectName com.lzq.dusk.media
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 09:25
 * @version 2.3.0
 * @description: 媒体能力内置插件
 *
 * 默认随 `STARTUP` 阶段懒登记：安装只冻结配置与宿主上下文，不创建 `ExoPlayer`、
 * 不创建 `SimpleCache`、不注册广播接收器，能力实例在首次 `createPlayer` 时才装配。
 */
package com.lzq.dusk.media.plugin

import com.lzq.dusk.core.plugin.BuiltInPluginIds
import com.lzq.dusk.core.plugin.DuskPlugin
import com.lzq.dusk.core.plugin.DuskPluginContext
import com.lzq.dusk.core.plugin.InitStage
import com.lzq.dusk.media.config.DuskMediaConfig
import com.lzq.dusk.media.config.DuskMediaRuntime

/** 内置媒体能力插件。 */
object MediaPlugin : DuskPlugin<DuskMediaConfig> {
    override val id: String = BuiltInPluginIds.MEDIA

    override val stage: InitStage = InitStage.STARTUP

    override val dependencies: Set<String> = setOf(BuiltInPluginIds.CORE)

    override fun createConfig(): DuskMediaConfig = DuskMediaConfig()

    override fun install(context: DuskPluginContext, config: DuskMediaConfig) {
        DuskMediaRuntime.install(context.application, config.snapshot(context.application))
        context.onRollback { DuskMediaRuntime.reset() }
    }
}
