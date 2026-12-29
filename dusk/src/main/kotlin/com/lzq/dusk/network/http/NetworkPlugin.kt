/**
 * @projectName com.lzq.dusk.network
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 19:50
 * @version 2.0.0
 * @description: 网络内置懒插件
 *
 * 默认随 `STARTUP` 阶段登记，但安装动作只冻结超时、工厂与策略，
 * 不发起任何请求、不创建客户端、不启动线程，满足「冷启 0 次 OkHttpClient 实例化」。
 */
package com.lzq.dusk.network.http

import com.lzq.dusk.core.plugin.BuiltInPluginIds
import com.lzq.dusk.core.plugin.DuskPlugin
import com.lzq.dusk.core.plugin.DuskPluginContext
import com.lzq.dusk.network.failover.DuskFailoverPolicy
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import okhttp3.CookieJar
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import retrofit2.Retrofit

/** 网络配置。派生客户端仅继承已冻结的网络选项，错误回调由插件单独登记。 */
class NetworkConfig internal constructor(source: DuskNetworkOptions?) {
    /** 创建默认网络配置。 */
    constructor() : this(null)

    /** Retrofit 基础地址，空字符串表示只使用原始 OkHttp 能力。 */
    var baseUrl: String = source?.baseUrl ?: ""

    /** 超时集合。 */
    var timeouts: DuskNetworkTimeouts = source?.timeouts ?: DuskNetworkTimeouts()

    /** 日志级别，默认关闭。 */
    var logLevel: DuskNetworkLogLevel = source?.logLevel ?: DuskNetworkLogLevel.NONE

    /** 宿主客户端工厂；只有首次真正发请求时才会被调用一次。 */
    var clientProvider: (() -> OkHttpClient)? = source?.clientProvider

    /** 额外拦截器，按声明顺序追加。 */
    var interceptors: MutableList<Interceptor> = source?.interceptors?.toMutableList() ?: mutableListOf()

    /**
     * 自定义 Retrofit 工厂。
     *
     * 传入后该通道不经过框架默认 Retrofit 的 `callFactory` 包装：域名容灾切换与调试 Base URL 覆盖
     * 不会自动生效，默认转换器也被替换；工厂另行创建客户端时 Cookie、超时、日志与抓包等默认
     * OkHttp 配置同样不会应用，网络策略由宿主自行负责。更新下载等非 Retrofit 通道不经过本工厂。
     */
    var retrofitFactory: ((OkHttpClient, String) -> Retrofit)? = source?.retrofitFactory

    /** 阻塞网络读写调度器。 */
    var ioDispatcher: CoroutineDispatcher = source?.ioDispatcher ?: Dispatchers.IO

    /** 响应信封字段名映射，默认 `code` / `message` / `data`。 */
    var envelopeFields: DuskEnvelopeFields = source?.envelopeFields ?: DuskEnvelopeFields()

    /** 视为成功的业务码集合，默认零与二百。 */
    var successCodes: Set<Int> = source?.successCodes ?: DuskHttpResults.DEFAULT_SUCCESS_CODES

    /** 成功业务码下是否允许业务数据为空，默认关闭。 */
    var allowNullData: Boolean = source?.allowNullData ?: false

    /** 持久化 Cookie 容器，只作用于框架自建客户端；复用宿主客户端时由宿主自行配置。 */
    var cookieJar: CookieJar? = source?.cookieJar

    /** 域名容灾策略，由网络插件在构建客户端时冻结。 */
    var failover: DuskFailoverPolicy? = source?.failover

    /** 统一错误回调，仅接收非成功结果。 */
    var errorHandler: ((DuskHttpResult<*>) -> Unit)? = null

    /** 冻结为不可变配置，后续宿主修改不会影响运行时。 */
    internal fun snapshot(): DuskNetworkOptions {
        val frozen = DuskNetworkOptions(
            baseUrl = baseUrl,
            timeouts = timeouts,
            logLevel = logLevel,
            clientProvider = clientProvider,
            interceptors = interceptors,
            retrofitFactory = retrofitFactory,
            ioDispatcher = ioDispatcher,
            envelopeFields = envelopeFields,
            successCodes = successCodes,
            allowNullData = allowNullData,
        )
        frozen.cookieJar = cookieJar
        frozen.failover = failover?.let { policy ->
            DuskFailoverPolicy(
                backupBaseUrls = policy.backupBaseUrls.toList(),
                failureTypes = policy.failureTypes.toSet(),
                cooldownMillis = policy.cooldownMillis,
                probeIntervalMillis = policy.probeIntervalMillis,
                maxAttempts = policy.maxAttempts,
                idempotencyHeader = policy.idempotencyHeader,
            )
        }
        return frozen
    }
}

/** 内置网络插件。 */
object NetworkPlugin : DuskPlugin<NetworkConfig> {
    override val id: String = BuiltInPluginIds.NETWORK

    override val dependencies: Set<String> = setOf(BuiltInPluginIds.CORE)

    override fun createConfig(): NetworkConfig = NetworkConfig()

    override fun install(context: DuskPluginContext, config: NetworkConfig) {
        DuskNetworkRuntime.install(config.snapshot(), config.errorHandler)
        context.onRollback { DuskNetworkRuntime.reset() }
    }
}
