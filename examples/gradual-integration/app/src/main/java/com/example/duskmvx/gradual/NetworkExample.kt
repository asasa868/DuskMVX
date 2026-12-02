package com.example.duskmvx.gradual

import com.lzq.dawn.network.DawnNetWork
import com.lzq.dawn.network.bean.DawnHttpResult
import com.lzq.dawn.network.core.IResponseCode
import com.lzq.dawn.network.core.IResponseEnvelopeParser
import com.lzq.dawn.network.error.DawnErrorHandler
import com.lzq.dawn.network.error.IErrorHandler
import com.google.gson.JsonParseException
import okhttp3.OkHttpClient
import retrofit2.Call
import retrofit2.http.GET

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date 2026-11-29T00:40:00+08:00
 * @version 0.0.32
 * @description 保留宿主网络栈时按需新增框架 Retrofit 服务。
 */
data class NetworkExampleItem(val id: Int, val title: String)

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date 2026-11-29T00:40:00+08:00
 * @version 0.0.32
 * @description 声明一个返回框架结果类型的 Retrofit 请求。
 */
interface NetworkExampleApi {
    /** 读取当前示例项目的条目。 */
    @GET("item")
    fun getItem(): Call<DawnHttpResult<NetworkExampleItem>>
}

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date 2026-11-29T00:40:00+08:00
 * @version 0.0.32
 * @description 以既有服务地址创建单独的框架网络服务实例。
 */
class NetworkExampleService(
    private val baseUrl: String,
    private val errorHandler: IErrorHandler = DawnErrorHandler(),
    private val useNestedEnvelope: Boolean = false,
    private val customizeClient: (OkHttpClient.Builder) -> Unit = {},
) : DawnNetWork<NetworkExampleApi>(NetworkExampleApi::class.java) {
    /** 控制调试日志是否包含请求与响应正文。 */
    override fun isDebug(): Boolean = false

    /** 返回 Retrofit 所需的带末尾斜线服务地址。 */
    override fun getBaseUrl(): String = baseUrl

    /** 保留默认请求头处理。 */
    override fun createRequestHeader(builder: okhttp3.Request.Builder): okhttp3.Request.Builder = builder

    /** 在保留框架拦截器的前提下按需调整客户端超时与连接配置。 */
    override fun createOkhttpClient(): OkHttpClient =
        super.createOkhttpClient().newBuilder().apply(customizeClient).build()

    /** 将后端错误处理转交给调用方提供的处理器。 */
    override fun getErrorExceptionHandler(): IErrorHandler = errorHandler

    /** 使用业务错误码并将信封中的数据字段反序列化为实体。 */
    override fun getHttpResponseCode(): IResponseCode = object : IResponseCode {
        override fun getCodeName(): String = "code"
        override fun getMessageName(): String = "message"
        override fun getDataName(): String = "data"
        override fun isSuccessCode(): Int = 0
    }

    /** 根据配置使用嵌套信封解析器或整数业务码映射。 */
    override fun getResponseEnvelopeParser(): IResponseEnvelopeParser? =
        if (!useNestedEnvelope) null else IResponseEnvelopeParser { response ->
            if (!response.isJsonObject) throw JsonParseException("响应根节点必须是对象")
            val root = response.asJsonObject
            val status = root.get("status")?.takeUnless { it.isJsonNull }?.asString
            if (status != "ok") throw JsonParseException("响应状态不是 ok")
            root.get("payload") ?: throw JsonParseException("缺少 payload")
        }
}
