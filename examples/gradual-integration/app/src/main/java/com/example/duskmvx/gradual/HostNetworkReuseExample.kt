package com.example.duskmvx.gradual

import com.lzq.dawn.network.DawnNetWork
import com.lzq.dawn.network.bean.DawnHttpResult
import com.lzq.dawn.network.core.IResponseCode
import com.lzq.dawn.sseClient.SseClient
import com.lzq.dawn.sseClient.SseConfig
import com.lzq.dawn.webSocket.WebSocketClient
import com.lzq.dawn.webSocket.WebSocketStrategy
import okhttp3.OkHttpClient
import okhttp3.Request
import retrofit2.Call
import retrofit2.http.GET

/** 宿主已有网络栈时，仅为框架业务声明普通请求。 */
interface HostNetworkReuseApi {
    /** 读取受控服务的业务数据，响应体使用既有业务信封。 */
    @GET("http")
    fun read(): Call<DawnHttpResult<NetworkExampleItem>>
}

/**
 * 通过现有覆写点借用宿主客户端；宿主负责认证、线程池、连接池和最终释放。
 *
 * @param baseUrl 带末尾斜线的服务根地址。
 * @param hostClient 宿主已配置认证和传输资源的客户端，不在这里派生或关闭。
 */
class HostNetworkReuseExample(
    private val baseUrl: String,
    private val hostClient: OkHttpClient,
) : DawnNetWork<HostNetworkReuseApi>(HostNetworkReuseApi::class.java) {
    /** 使用宿主客户端原实例，避免重建认证和资源配置。 */
    override fun createOkhttpClient(): OkHttpClient = hostClient

    /** 事件流使用相同宿主认证，每次收集只释放自己的调用。 */
    fun events(url: String): SseClient = SseClient.withClient(SseConfig(url), hostClient)

    /** 长连接使用相同升级认证，持有者结束时关闭返回的实例。 */
    fun socket(url: String, strategy: WebSocketStrategy): WebSocketClient =
        WebSocketClient.withClient(url, hostClient, strategy = strategy)

    /** 使用受控服务地址。 */
    override fun getBaseUrl(): String = baseUrl

    /** 由宿主决定网络日志策略。 */
    override fun isDebug(): Boolean = false

    /** 认证已经由宿主拦截器完成。 */
    override fun createRequestHeader(builder: Request.Builder): Request.Builder = builder

    /** 将受控服务的业务信封交给现有转换器。 */
    override fun getHttpResponseCode(): IResponseCode = object : IResponseCode {
        override fun getCodeName(): String = "code"
        override fun getMessageName(): String = "message"
        override fun getDataName(): String = "data"
        override fun isSuccessCode(): Int = 0
    }
}
