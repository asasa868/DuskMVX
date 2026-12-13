/**
 * @projectName com.example.duskmvx.wanandroid.recipes
 * @author Lzq
 * @date : Created by Lzq on 2026/12/13
 * @version 2.4.0
 * @description: 支付插件模板（DEFERRED）
 *
 * 订单与支付结果由宿主定义，模板只描述插件生命周期与回滚点。
 */
package com.example.duskmvx.wanandroid.recipes

import com.lzq.dusk.core.plugin.DuskPlugin
import com.lzq.dusk.core.plugin.DuskPluginContext
import com.lzq.dusk.core.plugin.InitStage

/** 支付渠道。 */
enum class PayProvider { WECHAT_PAY, ALIPAY }

/** 支付结果；金额与订单号由宿主填充，模板不持有业务字段。 */
sealed interface PayResult {
    data class Success(val orderId: String) : PayResult
    data class Failure(val orderId: String, val message: String) : PayResult
    data class Cancelled(val orderId: String) : PayResult
}

/** 支付插件配置。 */
class PayConfig {
    /** 宿主启用的支付渠道。 */
    var providers: Set<PayProvider> = emptySet()

    /** 支付结果回调，必须回到主线程由宿主自行切换。 */
    var onResult: ((PayResult) -> Unit)? = null
}

/** 支付插件骨架：安装期不发起任何支付请求。 */
// region snippet:recipe.pay-plugin
object PayPlugin : DuskPlugin<PayConfig> {
    override val id: String = "recipe.pay"

    override val stage: InitStage = InitStage.DEFERRED

    override fun createConfig(): PayConfig = PayConfig()

    override fun install(context: DuskPluginContext, config: PayConfig) {
        // TODO(宿主): 在此注册微信支付 WXPayEntryActivity 与支付宝 Result 回调。
        context.onRollback {
            // TODO(宿主): 清理未完成的订单监听与回调分发器。
        }
    }
}
// endregion snippet:recipe.pay-plugin
