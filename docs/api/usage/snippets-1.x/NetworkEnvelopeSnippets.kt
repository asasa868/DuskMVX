/**
 * @projectName com.example.duskmvx.wanandroid.usage.snippets
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 13:41
 * @version 1.7.0
 * @description: 网络响应包装与转换示例
 *
 * 演示响应包装解析与转换器工厂的接入方式。
 */
package com.example.duskmvx.wanandroid.usage.snippets

import com.google.gson.GsonBuilder
import com.google.gson.JsonParseException
import com.lzq.dawn.DawnConstants
import com.lzq.dawn.network.DawnNetWork
import com.lzq.dawn.network.bean.DawnHttpResult
import com.lzq.dawn.network.core.DawnCallAdapterFactory
import com.lzq.dawn.network.core.DawnConverterFactory
import com.lzq.dawn.network.core.IResponseCode
import com.lzq.dawn.network.core.IResponseEnvelopeParser
import com.lzq.dawn.network.error.DawnErrorHandler
import com.lzq.dawn.network.error.DawnException
import com.lzq.dawn.network.error.IErrorHandler
import com.lzq.dawn.network.interceptor.DawnRequestInterceptor
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import retrofit2.Call
import retrofit2.Retrofit
import retrofit2.http.GET

/**
 * @projectName DuskMVX
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 11:55
 * @version 1.7.0
 * @description: 网络信封配置、独立 Retrofit 组装及异常边界的可编译代码片段
 */

data class EnvelopeItem(val id: Int, val title: String)

interface EnvelopeDemoApi {
    @GET("items")
    fun itemsCall(): Call<DawnHttpResult<List<EnvelopeItem>>>

    @GET("items")
    suspend fun itemsSuspend(): DawnHttpResult<List<EnvelopeItem>>
}

// region snippet:network.envelope.response-code
/** 顶层平铺信封：通过 IResponseCode 指定字段字面名与成功状态码。 */
class FlatEnvelopeService(private val base: String) : DawnNetWork<EnvelopeDemoApi>(EnvelopeDemoApi::class.java) {
    override fun getBaseUrl() = base

    override fun isDebug() = false

    override fun createRequestHeader(builder: Request.Builder) = builder.header("X-Client", "dawn-snippet")

    override fun addInterceptor(): MutableList<Interceptor> = mutableListOf(
        Interceptor { chain ->
            chain.proceed(chain.request().newBuilder().header("X-Trace", "1").build())
        }
    )

    override fun getHttpResponseCode(): IResponseCode = object : IResponseCode {
        override fun getCodeName() = "errorCode"
        override fun getMessageName() = "errorMsg"
        override fun getDataName() = "data"
        override fun isSuccessCode() = 0
    }

    override fun getErrorExceptionHandler(): IErrorHandler = object : IErrorHandler {
        override fun handleError(dawnException: DawnException) {
            // 业务码与消息仅在异常首次产生时分发一次，不要在此忽略未知错误
            if (dawnException.code == -1001) {
                throw IllegalStateException("需要重新登录：${dawnException.message}")
            }
        }
    }

    override fun createOkhttpClient(): OkHttpClient =
        super.createOkhttpClient().newBuilder().retryOnConnectionFailure(true).build()
}
// endregion snippet:network.envelope.response-code

// region snippet:network.envelope.custom-parser
/** 嵌套信封或非整数状态码：通过 IResponseEnvelopeParser 返回数据节点并交由 Gson 解析。 */
class NestedEnvelopeService(private val base: String) : DawnNetWork<EnvelopeDemoApi>(EnvelopeDemoApi::class.java) {
    override fun getBaseUrl() = base

    override fun isDebug() = false

    override fun createRequestHeader(builder: Request.Builder) = builder

    override fun getResponseEnvelopeParser(): IResponseEnvelopeParser = IResponseEnvelopeParser { root ->
        if (!root.isJsonObject) {
            throw JsonParseException("响应根节点必须是 JSON 对象")
        }
        val obj = root.asJsonObject
        val meta = obj.getAsJsonObject("meta") ?: throw JsonParseException("缺少响应 meta 节点")
        val status = meta.get("status")?.asString ?: throw JsonParseException("缺少业务状态字段")
        if (status != "OK") {
            throw DawnException(1001, meta.get("message")?.asString ?: "业务请求失败")
        }
        val result = obj.getAsJsonObject("result") ?: throw JsonParseException("缺少 result 节点")
        result.get("items") ?: throw JsonParseException("缺少 items 数据列表")
    }
}

fun consumeResult(result: DawnHttpResult<List<EnvelopeItem>>): String {
    val rawStatus = result.httpResponse?.code()
    return when (result) {
        is DawnHttpResult.Success -> "成功(${rawStatus ?: 200})：${result.data.size} 条"
        is DawnHttpResult.Failure -> "失败(${result.code})：${result.message}"
    }
}
// endregion snippet:network.envelope.custom-parser

// region snippet:network.envelope.standalone-retrofit
/** 不继承 DawnNetWork 时，独立组合转换器工厂、调用适配器与请求头拦截器。 */
fun createStandaloneRetrofit(baseUrl: String): Retrofit {
    val parser = IResponseEnvelopeParser { root ->
        if (!root.isJsonObject) throw JsonParseException("响应不是对象")
        root.asJsonObject.get("payload")
    }
    val customGson = GsonBuilder().serializeNulls().create()
    val errorHandler = DawnErrorHandler()
    val client = OkHttpClient.Builder()
        .addInterceptor(DawnRequestInterceptor())
        .build()

    return Retrofit.Builder()
        .baseUrl(baseUrl)
        .client(client)
        .addConverterFactory(DawnConverterFactory.createWithEnvelopeParser(customGson, parser, errorHandler))
        .addCallAdapterFactory(DawnCallAdapterFactory.create(errorHandler))
        .build()
}
// endregion snippet:network.envelope.standalone-retrofit

// region snippet:network.envelope.failure-boundaries
/** 失败边界：空 Gson 防护、无参工厂对比及错误码常量约定。 */
fun verifyEnvelopeFailureBoundaries(): List<Int> {
    val errorHandler = DawnErrorHandler()
    val parser = IResponseEnvelopeParser { element -> element }

    val nullGsonThrown = try {
        DawnConverterFactory.createWithEnvelopeParser(null, parser, errorHandler)
        false
    } catch (ex: DawnException) {
        ex.code == DawnConstants.NetWorkConstants.GSON_NULL_CODE
    }
    check(nullGsonThrown) { "传入空 Gson 必须抛出 GSON_NULL_CODE 异常" }

    // 允许传入默认实现构造不含定制头的普通 Retrofit
    DawnConverterFactory.createWithEnvelopeParser(parser, errorHandler)

    return listOf(
        DawnConstants.NetWorkConstants.GSON_NULL_CODE,
        DawnConstants.NetWorkConstants.RESPONSE_BODY_NULL_CODE,
        DawnConstants.NetWorkConstants.RESPONSE_EXCEPTION_NULL_CODE,
    )
}
// endregion snippet:network.envelope.failure-boundaries
