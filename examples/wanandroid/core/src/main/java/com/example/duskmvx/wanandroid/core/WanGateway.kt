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
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.nullable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.decodeFromJsonElement
import retrofit2.Call
import java.io.InterruptedIOException

/**
 * 统一请求网关。
 *
 * @param network 由 `Network` 插件装配好的客户端，认证、Cookie 与超时全部继承。
 * @param endpoints Retrofit 声明层，只用于构建请求，不自行执行。
 * @param json 响应体解码配置。
 */
class WanGateway(
    val network: DuskNetwork,
    val endpoints: WanEndpoints,
    val json: Json = WanJson,
) {
    /** 执行请求并解码业务数据，失败统一抛出 [WanFailure]。 */
    suspend fun <T> execute(call: Call<JsonElement>, deserializer: KSerializer<T>): T {
        return when (val result = network.execute(call.request(), deserializer)) {
            is DuskHttpResult.Success -> result.value
            is DuskHttpResult.ApiFailure -> throw apiFailure(result.code, result.message, result.statusCode)
            is DuskHttpResult.NetworkFailure -> throw networkFailure(result.cause)
            is DuskHttpResult.SerializationFailure -> throw WanFailure.Parse
            is DuskHttpResult.Failure -> throw wanFailure(result.cause)
        }
    }

    /** 执行并返回必有业务数据的请求，空业务数据视为结构损坏。 */
    suspend fun required(call: Call<JsonElement>): JsonElement =
        execute(call, JsonElement.serializer().nullable) ?: throw WanFailure.Parse

    /** 执行并允许业务数据为空的写请求。 */
    suspend fun optional(call: Call<JsonElement>): JsonElement? = execute(call, JsonElement.serializer().nullable)

    /** 执行并把业务数据解码为具体模型。 */
    suspend inline fun <reified T> decode(call: Call<JsonElement>): T = json.decodeFromJsonElement<T>(required(call))

    /** 把已取得的业务数据解码为具体模型。 */
    inline fun <reified T> decode(element: JsonElement): T = json.decodeFromJsonElement<T>(element)

    /** HTTP 状态失败与业务码失败分开报告，避免把 5xx 当成可重试的业务提示。 */
    private fun apiFailure(code: Int, message: String?, statusCode: Int): WanFailure = when {
        code == LOGIN_EXPIRED -> WanFailure.LoginRequired
        statusCode >= 400 && code == statusCode -> WanFailure.Http(code)
        else -> WanFailure.Business(code, message.orEmpty())
    }

    private fun networkFailure(cause: java.io.IOException): WanFailure =
        if (cause is InterruptedIOException) WanFailure.Timeout else WanFailure.Offline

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
