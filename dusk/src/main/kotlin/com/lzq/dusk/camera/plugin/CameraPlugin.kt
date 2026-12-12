/**
 * @projectName com.lzq.dusk.camera
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 12:04
 * @version 2.3.0
 * @description: 相机能力内置插件
 *
 * 默认随 `STARTUP` 阶段懒登记：安装只冻结配置与宿主上下文，不获取相机提供方、
 * 不绑定用例、不创建分析线程，能力实例在首次创建相机时才装配。
 */
package com.lzq.dusk.camera.plugin

import com.lzq.dusk.camera.config.DuskCameraConfig
import com.lzq.dusk.core.plugin.BuiltInPluginIds
import com.lzq.dusk.core.plugin.DuskPlugin
import com.lzq.dusk.core.plugin.DuskPluginContext
import com.lzq.dusk.core.plugin.InitStage

/** 内置相机能力插件。 */
object CameraPlugin : DuskPlugin<DuskCameraConfig> {
    override val id: String = BuiltInPluginIds.CAMERA

    override val stage: InitStage = InitStage.STARTUP

    override val dependencies: Set<String> = setOf(BuiltInPluginIds.CORE)

    override fun createConfig(): DuskCameraConfig = DuskCameraConfig()

    override fun install(context: DuskPluginContext, config: DuskCameraConfig) {
        DuskCameraRuntime.install(context.application, config.snapshot())
        context.onRollback { DuskCameraRuntime.reset() }
    }
}
