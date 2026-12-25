/**
 * @projectName com.lzq.dusk.network
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 19:26
 * @version 2.0.0
 * @description: 组合式网络客户端
 *
 * 客户端与 Retrofit 全部按需创建：构造 [DuskNetwork] 只保存配置，
 * 首次访问 [client] 或 [retrofit] 才真正实例化，因此冷启动不会创建任何连接池或线程。
 * 宿主可通过 [Builder.withClient] 直接复用已经配置好认证、请求头与代理的 `OkHttpClient`。
 */
package com.lzq.dusk.network.http

import com.lzq.dusk.network.failover.DuskFailoverCallFactory
import com.lzq.dusk.network.failover.DuskFailoverInterceptor
import com.lzq.dusk.network.failover.DuskFailoverPolicy
import com.lzq.dusk.network.failover.DuskFailoverState
import java.io.IOException
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.CookieJar
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import kotlin.reflect.KClass

/** 组合式网络客户端。 */
class DuskNetwork internal constructor(
    private val options: DuskNetworkOptions,
    private val onClientInitialized: (() -> Unit)? = null,
) {
    private val clientLazy = lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        onClientInitialized?.invoke()
        when (val provided = options.clientProvider?.invoke()) {
            null -> buildClient()
            // 宿主客户端不可变：调试抓包只在副本上追加拦截器，不改变调用方持有的实例。
            else -> if (DuskNetworkDebugHooks.observer != null) {
                provided.newBuilder().addInterceptor(DuskNetworkDebugInterceptor()).build()
            } else {
                provided
            }
        }
    }

    private val retrofitLazy = lazy(LazyThreadSafetyMode.SYNCHRONIZED) { buildRetrofit() }

    /** 与容灾工厂共享的熔断状态，让 Retrofit、流式、传输与下载通道看到同一个主备健康度。 */
    private val failoverStateLazy = lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        options.failover?.let { DuskFailoverState(it) }
    }

    /**
     * Retrofit 与信封请求共用的调用工厂。
     *
     * 配置容灾时用 [DuskFailoverCallFactory] 包装客户端，且只创建一次以复用熔断状态；
     * 最外层始终套一层调试覆盖工厂，覆盖值与主域名匹配时改写 URL 并跳过容灾重放，
     * 保证调试环境切换绝对优先。未登记覆盖时行为与原实现一致。
     */
    private val callFactoryLazy = lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        val policy = options.failover
        val primary: okhttp3.Call.Factory =
            if (policy != null) DuskFailoverCallFactory(client, policy, requireNotNull(failoverStateLazy.value)) else client
        DuskDebugBaseUrlCallFactory(primary, client, options.baseUrl)
    }

    private val callFactory: okhttp3.Call.Factory
        get() = callFactoryLazy.value

    /**
     * 供 SSE、文件传输等非 Retrofit 通道复用的统一调用工厂。
     *
     * 与 Retrofit 共用同一个容灾熔断状态，并应用调试 Base URL 覆盖。
     */
    internal val effectiveCallFactory: okhttp3.Call.Factory
        get() = callFactoryLazy.value

    /**
     * WebSocket 握手使用的客户端。
     *
     * OkHttp 的 `newWebSocket` 不经过 `Call.Factory`，通过应用拦截器补齐调试 Base URL 覆盖与容灾重放，
     * 并复用与其它通道相同的熔断状态。
     */
    internal val webSocketClient: OkHttpClient
        get() = webSocketClientLazy.value

    private val webSocketClientLazy = lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        val policy = options.failover
        val failover = policy?.let { DuskFailoverInterceptor(it, requireNotNull(failoverStateLazy.value)) }
        client.newBuilder()
            .addInterceptor(DuskWebSocketRequestInterceptor(options.baseUrl, failover))
            .build()
    }

    /**
     * 给已完成自身配置（如自定义超时）的客户端套用插件的容灾策略与调试 Base URL 覆盖。
     *
     * 下载器等需要派生客户端的通道用它接入统一改写入口，避免绕过容灾与调试地址切换。
     *
     * @param base 已配置完成的底层客户端，包装不修改调用方持有的实例。
     */
    internal fun instrumentCallFactory(base: OkHttpClient): okhttp3.Call.Factory {
        val policy = options.failover
        val primary: okhttp3.Call.Factory =
            if (policy != null) DuskFailoverCallFactory(base, policy, requireNotNull(failoverStateLazy.value)) else base
        return DuskDebugBaseUrlCallFactory(primary, base, options.baseUrl)
    }

    /** 当前使用的 OkHttp 客户端，首次读取时才创建。 */
    val client: OkHttpClient
        get() = clientLazy.value

    /** 当前使用的 Retrofit 实例，首次读取时才创建。 */
    val retrofit: Retrofit
        get() = retrofitLazy.value

    /** 读取运行期配置，便于诊断与测试断言。 */
    val configuration: DuskNetworkOptions
        get() = options

    /** 只读取已创建的客户端数值；未初始化时不触发工厂或磁盘缓存创建。 */
    internal fun debugSnapshotIfCreated(): NetworkDebugSnapshot {
        if (!clientLazy.isInitialized()) return NetworkDebugSnapshot(created = false)
        val existing = clientLazy.value
        val cache = existing.cache
        var cacheError: NetworkCacheError? = null
        val cacheBytes = try {
            cache?.size()
        } catch (_: IOException) {
            cacheError = NetworkCacheError.IO
            null
        } catch (_: IllegalStateException) {
            cacheError = NetworkCacheError.CLOSED
            null
        } catch (_: SecurityException) {
            cacheError = NetworkCacheError.ACCESS_DENIED
            null
        }
        return NetworkDebugSnapshot(
            created = true,
            cacheConfigured = cache != null,
            cacheBytes = cacheBytes,
            cacheMaxBytes = cache?.maxSize(),
            runningCalls = existing.dispatcher.runningCallsCount(),
            queuedCalls = existing.dispatcher.queuedCallsCount(),
            cacheError = cacheError,
        )
    }

    /**
     * 创建服务。默认工厂支持挂起方法返回 [DuskHttpResult]，也支持普通方法返回
     * `Call<DuskHttpResult<T>>`。业务类型必须有可解析的序列化器，空数据成功还需
     * 可空类型和 [DuskNetworkOptions.allowNullData]。其他返回类型沿用原转换器。
     *
     * Kotlin 接口需保留泛型签名和元数据，运行时使用 kotlin-metadata-jvm 读取各层可空性。
     * 使用具体类型和列表，避免星投影和对象数组。类型无法解析时首次调用抛出 [IllegalArgumentException]。
     * 业务码失败时保留业务错误，手工 [execute] 则沿用原有的错误数据校验。
     * 挂起调用取消会取消底层请求。自定义 [Builder.retrofitFactory] 需自行提供适配器。
     */
    fun <T : Any> create(service: KClass<T>): T = retrofit.create(service.java)

    /** 与类引用重载相同，默认工厂可直接声明强类型 [DuskHttpResult]。 */
    fun <T : Any> create(service: Class<T>): T = retrofit.create(service)

    /**
     * 使用当前客户端执行一次信封请求，阻塞读写走插件配置的调度器。
     */
    suspend fun <T> execute(
        request: okhttp3.Request,
        dataSerializer: KSerializer<T>,
        successCodes: Set<Int> = options.successCodes,
    ): DuskHttpResult<T> = DuskHttpResults.execute(
        callFactory = callFactory,
        request = request,
        dataSerializer = dataSerializer,
        successCodes = successCodes,
        json = DEFAULT_JSON,
        ioDispatcher = options.ioDispatcher,
        fields = options.envelopeFields,
        allowNullData = options.allowNullData,
    )

    /** 以当前配置创建新的构建器，便于派生不同 BaseUrl 的客户端。 */
    fun newBuilder(): Builder = Builder().apply {
        baseUrl(options.baseUrl)
        timeouts(options.timeouts)
        logLevel(options.logLevel)
        options.clientProvider?.let { withClient(it) }
        options.cookieJar?.let { cookieJar(it) }
        options.failover?.let { failover(it) }
        options.interceptors.forEach { addInterceptor(it) }
        options.retrofitFactory?.let { retrofitFactory(it) }
        ioDispatcher(options.ioDispatcher)
        envelopeFields(options.envelopeFields)
        successCodes(options.successCodes)
        allowNullData(options.allowNullData)
    }

    private fun buildClient(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(options.timeouts.connect)
        .readTimeout(options.timeouts.read)
        .writeTimeout(options.timeouts.write)
        .callTimeout(options.timeouts.call)
        .apply { options.cookieJar?.let { cookieJar(it) } }
        .apply { options.interceptors.forEach { addInterceptor(it) } }
        .apply {
            if (options.logLevel != DuskNetworkLogLevel.NONE) {
                addInterceptor(HttpLoggingInterceptor().apply { level = options.logLevel.toOkHttpLevel() })
            }
        }
        // 抓包拦截器只在调试插件于首次创建前登记观察者时挂载；宿主复用自有客户端时不可用。
        .apply {
            if (DuskNetworkDebugHooks.observer != null) addInterceptor(DuskNetworkDebugInterceptor())
        }
        .build()

    private fun buildRetrofit(): Retrofit {
        require(options.baseUrl.isNotEmpty()) { "调用 Retrofit 服务前必须配置非空基础地址" }
        val normalized = if (options.baseUrl.endsWith('/')) options.baseUrl else options.baseUrl + "/"
        // 自定义 Retrofit 工厂会自行创建 Retrofit，容灾与调试 Base URL 覆盖需由宿主在该工厂内部接入；
        // OkHttp 5 的客户端无法注入外部 Call.Factory，框架不在此处暗中改写宿主的 Retrofit。
        options.retrofitFactory?.let { return it(client, normalized) }
        return Retrofit.Builder()
            .baseUrl(normalized)
            .callFactory(callFactory)
            .addCallAdapterFactory(DuskResultCallAdapterFactory(options))
            .addConverterFactory(DEFAULT_JSON.asConverterFactory("application/json".toMediaType()))
            .build()
    }

    /** 组合式构建器。 */
    class Builder {
        private var baseUrl: String = ""
        private var timeouts: DuskNetworkTimeouts = DuskNetworkTimeouts()
        private var logLevel: DuskNetworkLogLevel = DuskNetworkLogLevel.NONE
        private var clientProvider: (() -> OkHttpClient)? = null
        private var cookieJar: CookieJar? = null
        private var failover: DuskFailoverPolicy? = null
        private val interceptors = mutableListOf<okhttp3.Interceptor>()
        private var retrofitFactory: ((OkHttpClient, String) -> Retrofit)? = null
        private var ioDispatcher = kotlinx.coroutines.Dispatchers.IO
        private var envelopeFields = DuskEnvelopeFields()
        private var successCodes: Set<Int> = DuskHttpResults.DEFAULT_SUCCESS_CODES
        private var allowNullData = false

        /** 设置 Retrofit 基础地址。 */
        fun baseUrl(url: String): Builder = apply { baseUrl = url }

        /** 设置超时集合。 */
        fun timeouts(value: DuskNetworkTimeouts): Builder = apply { timeouts = value }

        /** 设置日志级别。 */
        fun logLevel(value: DuskNetworkLogLevel): Builder = apply { logLevel = value }

        /**
         * 直接复用宿主客户端实例，认证、请求头与代理全部继承。
         *
         * 此路径不会改写宿主客户端的 CookieJar，[cookieJar] 需由宿主自行配置。
         */
        fun withClient(client: OkHttpClient): Builder = apply { clientProvider = { client } }

        /** 延迟复用宿主客户端，首次发请求时才调用工厂。 */
        fun withClient(provider: () -> OkHttpClient): Builder = apply { clientProvider = provider }

        /** 设置持久化 Cookie 容器，只作用于框架自建客户端。 */
        fun cookieJar(value: CookieJar): Builder = apply { cookieJar = value }

        /**
         * 设置域名容灾策略。
         *
         * 容灾包装在 Call 层，[withClient] 复用的宿主客户端同样生效；信封请求、Retrofit、SSE、
         * 文件传输、更新下载与后台下载经同一入口生效，WebSocket 握手经拦截器生效；
         * 仅 [retrofitFactory] 自定义工厂例外，需宿主自行接入。Cookie 按真实请求地址匹配，
         * 主备域名不同时不会互相携带 Cookie，需要会话的接口应由宿主显式携带会话请求头。
         */
        fun failover(value: DuskFailoverPolicy): Builder = apply { failover = value }

        /** 追加一个拦截器。 */
        fun addInterceptor(interceptor: okhttp3.Interceptor): Builder = apply { interceptors += interceptor }

        /**
         * 自定义 Retrofit 创建方式。
         *
         * 工厂拿到的是框架默认客户端与规范化后的基础地址：框架不会给返回的 Retrofit 套用默认
         * `callFactory` 与转换器，域名容灾切换与调试 Base URL 覆盖都不会经过这里生效，需要这些
         * 能力的宿主必须在工厂内部自行接入，否则该通道只会直连主地址。若工厂另行创建客户端，
         * Cookie、超时、日志与抓包等默认 OkHttp 配置同样不会应用，网络策略由宿主自行负责；
         * 更新下载等非 Retrofit 通道不经过本工厂。
         */
        fun retrofitFactory(factory: (OkHttpClient, String) -> Retrofit): Builder = apply { retrofitFactory = factory }

        /** 指定阻塞网络读写使用的调度器。 */
        fun ioDispatcher(dispatcher: kotlinx.coroutines.CoroutineDispatcher): Builder = apply { ioDispatcher = dispatcher }

        /** 声明响应信封字段名，默认 `code` / `message` / `data`。 */
        fun envelopeFields(value: DuskEnvelopeFields): Builder = apply { envelopeFields = value }

        /** 声明视为成功的业务码集合。 */
        fun successCodes(value: Set<Int>): Builder = apply { successCodes = value }

        /** 声明成功业务码下是否允许业务数据为空。 */
        fun allowNullData(value: Boolean): Builder = apply { allowNullData = value }

        /** 冻结配置并创建客户端包装，此步骤不实例化 `OkHttpClient`。 */
        fun build(): DuskNetwork {
            val frozen = DuskNetworkOptions(
                baseUrl = baseUrl,
                timeouts = timeouts,
                logLevel = logLevel,
                clientProvider = clientProvider,
                interceptors = interceptors.toList(),
                retrofitFactory = retrofitFactory,
                ioDispatcher = ioDispatcher,
                envelopeFields = envelopeFields,
                successCodes = successCodes,
                allowNullData = allowNullData,
            )
            frozen.cookieJar = cookieJar
            frozen.failover = failover
            return DuskNetwork(frozen)
        }
    }

    companion object {
        /** 默认宽松 JSON：忽略未知字段，缺省值参与编码。 */
        internal val DEFAULT_JSON: Json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = false
            explicitNulls = false
        }

        /** 创建组合式构建器。 */
        fun builder(): Builder = Builder()
    }
}

/** 把框架日志级别映射为 OkHttp 拦截器级别。 */
private fun DuskNetworkLogLevel.toOkHttpLevel(): HttpLoggingInterceptor.Level = when (this) {
    DuskNetworkLogLevel.NONE -> HttpLoggingInterceptor.Level.NONE
    DuskNetworkLogLevel.BASIC -> HttpLoggingInterceptor.Level.BASIC
    DuskNetworkLogLevel.HEADERS -> HttpLoggingInterceptor.Level.HEADERS
    DuskNetworkLogLevel.BODY -> HttpLoggingInterceptor.Level.BODY
}
