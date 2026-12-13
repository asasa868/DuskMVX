/**
 * @projectName com.example.duskmvx.wanandroid.recipes
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 分享插件模板（DEFERRED）
 *
 * 渠道用枚举描述，宿主适配器再把枚举映射到微信/QQ/微博 SDK 的常量。
 */
package com.example.duskmvx.wanandroid.recipes

import com.lzq.dusk.core.plugin.DuskPlugin
import com.lzq.dusk.core.plugin.DuskPluginContext
import com.lzq.dusk.core.plugin.InitStage

/** 分享渠道；只表达意图，不携带任何 SDK 类型。 */
enum class ShareChannel { WECHAT, MOMENTS, QQ, WEIBO }

/** 分享插件配置。 */
class ShareConfig {
    /** 宿主实际接入的渠道集合。 */
    var channels: Set<ShareChannel> = emptySet()

    /** 目标渠道未安装时的兜底回调，宿主可在此降级为系统分享。 */
    var onUnavailable: ((ShareChannel) -> Unit)? = null
}

/** 分享插件骨架：安装期只登记配置，真正分享由宿主适配器发起。 */
// region snippet:recipe.share-plugin
object SharePlugin : DuskPlugin<ShareConfig> {
    override val id: String = "recipe.share"

    override val stage: InitStage = InitStage.DEFERRED

    override fun createConfig(): ShareConfig = ShareConfig()

    override fun install(context: DuskPluginContext, config: ShareConfig) {
        // TODO(宿主): 在此注册微信/QQ/微博的 WXApi、Tencent、WBAPI 等客户端。
        context.onRollback {
            // TODO(宿主): 反注册各渠道回调，避免 Activity 泄漏。
        }
    }
}
// endregion snippet:recipe.share-plugin
