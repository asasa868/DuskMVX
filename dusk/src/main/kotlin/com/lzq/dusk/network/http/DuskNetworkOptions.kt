/**
 * @projectName com.lzq.dusk.network
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 19:18
 * @version 2.0.0
 * @description: 网络客户端不可变配置
 *
 * 配置只描述如何构建客户端，不持有客户端实例本身；插件安装阶段仅冻结该配置，
 * 因此冷启动不会实例化任何 `OkHttpClient`。
 */
package com.lzq.dusk.network.http

import androidx.annotation.AnyThread
import com.lzq.dusk.core.i18n.DuskErrorText
import com.lzq.dusk.network.failover.DuskFailoverPolicy
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import okhttp3.CookieJar
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import retrofit2.Retrofit

/** 网络超时集合，全部使用 `kotlin.time.Duration`。 */
data class DuskNetworkTimeouts(
    /** 建立连接超时。 */
    val connect: Duration = 10.seconds,
    /** 读取超时。 */
    val read: Duration = 20.seconds,
    /** 写入超时。 */
    val write: Duration = 20.seconds,
    /** 单次调用总超时。 */
    val call: Duration = 30.seconds,
) {
    init {
        require(connect.isPositive()) {
            DuskErrorText.resolveKey("dusk_error_network_connect_timeout_must_greater_than_zero")
        }
        require(read.isPositive()) {
            DuskErrorText.resolveKey("dusk_error_network_read_timeout_must_greater_than_zero")
        }
        require(write.isPositive()) {
            DuskErrorText.resolveKey("dusk_error_network_write_timeout_must_greater_than_zero")
        }
        require(call.isPositive()) {
            DuskErrorText.resolveKey("dusk_error_network_call_timeout_must_greater_than_zero")
        }
    }
}

/** 日志级别，避免把 OkHttp 拦截器的公开类型泄漏到宿主 API。 */
enum class DuskNetworkLogLevel { NONE, BASIC, HEADERS, BODY }

/**
 * 构建 [DuskNetwork] 所需的不可变配置。
 *
 * @param baseUrl Retrofit 基础地址，空字符串表示只使用原始 OkHttp 能力。
 * @param timeouts 自定义超时；提供 [clientProvider] 时由宿主客户端自行决定。
 * @param logLevel 日志级别，默认关闭。
 * @param clientProvider 宿主客户端工厂；框架只在首次真正发请求时调用一次。
 * @param interceptors 额外拦截器，按声明顺序追加在日志拦截器之前。
 * @param retrofitFactory 自定义 Retrofit 工厂，便于宿主接入自有 Converter。传入后该通道不经过框架默认
 * Retrofit 的 `callFactory` 包装：域名容灾切换与调试 Base URL 覆盖不会自动生效，默认转换器也被替换。
 * 工厂拿到的是框架默认客户端与规范化后的基础地址；若工厂另行创建客户端，Cookie、超时、日志与抓包等
 * 默认 OkHttp 配置同样不会应用，网络策略由宿主自行负责。更新下载等非 Retrofit 通道不经过本工厂。
 * @param ioDispatcher 阻塞网络读写的调度器，测试可注入确定性调度器。
 * @param envelopeFields 响应信封字段名映射，宿主按自己的服务端契约声明。
 * @param successCodes 视为成功的业务码集合，默认零与二百。
 * @param allowNullData 成功业务码下是否允许业务数据为空，默认关闭。
 */
@AnyThread
class DuskNetworkOptions(
    val baseUrl: String = "",
    val timeouts: DuskNetworkTimeouts = DuskNetworkTimeouts(),
    val logLevel: DuskNetworkLogLevel = DuskNetworkLogLevel.NONE,
    val clientProvider: (() -> OkHttpClient)? = null,
    interceptors: List<Interceptor> = emptyList(),
    val retrofitFactory: ((OkHttpClient, String) -> Retrofit)? = null,
    val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    val envelopeFields: DuskEnvelopeFields = DuskEnvelopeFields(),
    successCodes: Set<Int> = DuskHttpResults.DEFAULT_SUCCESS_CODES,
    val allowNullData: Boolean = false,
) {
    /**
     * 视为成功的业务码集合。
     *
     * 构造时复制为独立集合，调用方在构造后修改传入的可变集合不会改变运行期配置。
     */
    val successCodes: Set<Int> = successCodes.toSet()

    /**
     * 额外拦截器列表，按声明顺序追加在日志拦截器之前。
     *
     * 构造时复制为独立列表，调用方在构造后修改传入的可变列表不会改变运行期配置。
     */
    val interceptors: List<Interceptor> = interceptors.toList()

    /**
     * 持久化 Cookie 容器；为空表示不持久化会话。
     *
     * 作为独立属性而不是构造参数，是为了保持既有构造器签名不变（二进制兼容）；
     * 由 [DuskNetwork.Builder] 在冻结阶段写入一次，运行期不再修改；构建器本身不是线程安全对象。
     */
    var cookieJar: CookieJar? = null
        internal set

    /**
     * 域名容灾策略；为空表示所有请求只走基础地址。
     *
     * 同样作为独立属性而不是构造参数，保持既有构造器签名不变（二进制兼容）；
     * 由 [DuskNetwork.Builder] 在冻结阶段写入一次，运行期不再修改。
     */
    var failover: DuskFailoverPolicy? = null
        internal set

    init {
        require(this.successCodes.isNotEmpty()) {
            DuskErrorText.resolveKey("dusk_error_network_success_business_code_set_must_not_empty")
        }
        require(baseUrl == baseUrl.trim()) {
            DuskErrorText.resolveKey("dusk_error_network_base_url_must_not_contain_leading_trailing")
        }
        require(baseUrl.isEmpty() || baseUrl.startsWith("http://") || baseUrl.startsWith("https://")) {
            DuskErrorText.resolveKey("dusk_error_network_base_url_must_start_http_https")
        }
    }
}
