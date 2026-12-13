/**
 * @projectName com.example.duskmvx.wanandroid.recipes
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 定位插件模板（DEFERRED）
 *
 * 只保留 SPI 形状与宿主要填的配置位，不依赖高德/百度/系统定位的任何类型。
 */
package com.example.duskmvx.wanandroid.recipes

import com.lzq.dusk.core.plugin.DuskPlugin
import com.lzq.dusk.core.plugin.DuskPluginContext
import com.lzq.dusk.core.plugin.InitStage

/** 定位插件配置；具体字段由宿主按所选定位服务填写。 */
class LocationConfig {
    /** 宿主计划申请的定位权限，安装期只记录，不主动申请。 */
    var permissions: Set<String> = emptySet()

    /** 定位提供方标识，例如 `system`、`amap`、`baidu`。 */
    var provider: String? = null

    /** 宿主完成隐私合规确认后回调，SDK 初始化必须发生在这里。 */
    var privacyConsent: (() -> Unit)? = null
}

/**
 * 定位插件骨架。
 *
 * 延迟阶段安装：宿主要在用户同意隐私政策并具备定位权限后再触发，
 * 避免在冷启动阶段提前初始化三方定位 SDK。
 */
// region snippet:recipe.location-plugin
object LocationPlugin : DuskPlugin<LocationConfig> {
    override val id: String = "recipe.location"

    override val stage: InitStage = InitStage.DEFERRED

    override fun createConfig(): LocationConfig = LocationConfig()

    override fun install(context: DuskPluginContext, config: LocationConfig) {
        // TODO(宿主): 在此保存配置并在 privacyConsent 回调里初始化具体定位 SDK。
        context.onRollback {
            // TODO(宿主): 停止定位、注销监听并释放 SDK 客户端。
        }
    }
}
// endregion snippet:recipe.location-plugin
