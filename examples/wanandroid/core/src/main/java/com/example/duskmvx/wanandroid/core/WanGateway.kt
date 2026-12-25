/**
 * @projectName com.example.duskmvx.wanandroid.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10
 * @version 2.0.0
 * @description: 统一请求网关
 *
 * 把 Retrofit 声明出的未执行请求交给 `DuskNetwork.execute` 真正发出，
 * 信封解析、业务码与失败分类全部由 `DuskHttpResult` 完成；示例只在此处把
 * 框架结果翻译成业务可恢复错误，界面与模型不接触 HTTP 细节。
 */
package com.example.duskmvx.wanandroid.core

import com.lzq.dusk.network.http.DuskEnvelopeFields
import com.lzq.dusk.network.http.DuskHttpResult
import com.lzq.dusk.network.http.DuskNetwork

/** 将服务结果转换为业务值，失败交给页面任务统一展示，取消继续向上传播。 */
fun <T> DuskHttpResult<T>.wanValue(): T = when (this) {
    is DuskHttpResult.Success -> value
    is DuskHttpResult.ApiFailure -> throw when {
        code == WanGateway.LOGIN_EXPIRED -> WanFailure.LoginRequired
        statusCode >= 400 && code == statusCode -> WanFailure.Http(code)
        // 成功码下的非空类型缺少数据，沿用示例原有的结构损坏提示。
        statusCode in 200..299 && code == 0 -> WanFailure.Parse
        else -> WanFailure.Business(code, message.orEmpty())
    }
    is DuskHttpResult.NetworkFailure -> throw wanFailure(cause)
    is DuskHttpResult.SerializationFailure -> throw WanFailure.Parse
    is DuskHttpResult.Failure -> throw wanFailure(cause)
}

/** 使用统一客户端装配服务，测试可切换到本地地址。 */
class WanGateway(val network: DuskNetwork, val endpoints: WanEndpoints) {
    companion object {
        /** 登录失效业务码。 */
        const val LOGIN_EXPIRED: Int = -1001

        /** 按宿主的正式网络配置创建网关。 */
        fun using(network: DuskNetwork): WanGateway = WanGateway(network, network.create(WanEndpoints::class))

        /**
         * 按玩安卓信封契约创建独立网关，供单测与本地服务器使用。
         *
         * @param baseUrl 测试服务器地址，必须以 http 或 https 开头。
         */
        fun create(baseUrl: String): WanGateway = using(
            DuskNetwork.builder()
                .baseUrl(baseUrl)
                .envelopeFields(DuskEnvelopeFields(code = "errorCode", message = "errorMsg", data = "data"))
                .successCodes(setOf(0))
                .allowNullData(true)
                .build(),
        )
    }
}
