/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10
 * @version 2.0.0
 * @description: 暮光阅读宿主应用
 *
 * 单层继承 `DuskApplication`：不写任何 `install` 也会装载全部内置插件的安全默认值，
 * 这里只增量覆盖日志、崩溃与网络三项，其余 Storage / WebView 保持框架默认；
 * 依赖通过 `DuskDI` 惰性登记，界面与模型统一从 `Dusk.find` 取得。
 */
package com.example.duskmvx.wanandroid

import com.example.duskmvx.wanandroid.core.ArticleRepository
import com.example.duskmvx.wanandroid.core.WanClient
import com.example.duskmvx.wanandroid.core.WanEndpointApi
import com.example.duskmvx.wanandroid.core.WanCookieJar
import com.example.duskmvx.wanandroid.core.WanGateway
import com.example.duskmvx.wanandroid.core.WanRepository
import com.example.duskmvx.wanandroid.core.WanStorage
import com.example.duskmvx.wanandroid.core.safeWebUrl
import com.lzq.dusk.Dusk
import com.lzq.dusk.DuskApplication
import com.lzq.dusk.core.plugin.builtin.CorePlugin
import com.lzq.dusk.core.plugin.builtin.CrashPlugin
import com.lzq.dusk.core.plugin.DuskConfiguration
import com.lzq.dusk.core.plugin.builtin.LogLevel
import com.lzq.dusk.core.plugin.builtin.LoggingPlugin
import com.lzq.dusk.factory
import com.lzq.dusk.lazyPut
import com.lzq.dusk.network.http.DuskEnvelopeFields
import com.lzq.dusk.network.http.DuskNetwork
import com.lzq.dusk.network.http.DuskNetworkLogLevel
import com.lzq.dusk.network.http.DuskNetworkRuntime
import com.lzq.dusk.network.http.NetworkPlugin
import com.lzq.dusk.storage.plugin.DuskStorageRuntime
import com.lzq.dusk.storage.crypto.DuskTink
import com.lzq.dusk.storage.keyvalue.EncryptedKeyValueStore
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/** 暮光阅读宿主应用。 */
class WanApplication : DuskApplication(), SingletonImageLoader.Factory {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** 本地明文存储：设置、搜索与浏览记录。 */
    lateinit var storage: WanStorage
        private set

    /** 加密会话容器：登录 Cookie 使用 Tink 加密后落盘。 */
    lateinit var cookies: WanCookieJar
        private set

    private var base = "https://wanandroid.com/"
    private var currentClient: WanClient? = null

    /** 当前进程的请求入口，服务地址变化后重建。 */
    val client: WanClient
        get() = currentClient ?: WanClient(WanEndpointApi(gateway()), storage).also { currentClient = it }

    /** 调试启动参数只覆盖当前进程服务地址，发布构建完全忽略。 */
    fun configureBaseUrl(value: String?) {
        if (BuildConfig.DEBUG && !value.isNullOrBlank() && safeWebUrl(value)) {
            val target = value.trimEnd('/') + "/"
            if (target != base) {
                base = target
                currentClient = null
            }
        }
    }

    // region snippet:recipe.incremental-override
    override fun configureDusk(builder: DuskConfiguration.Builder) {
        builder.apply {
            install(CorePlugin) { debug = BuildConfig.DEBUG }
            install(LoggingPlugin) {
                enabled = BuildConfig.DEBUG
                globalTag = "WanAndroid"
                minLevel = LogLevel.DEBUG
                file { enabled = false; saveDays = 7 }
            }
            install(CrashPlugin) { enabled = !BuildConfig.DEBUG }
            install(NetworkPlugin) {
                envelopeFields = DuskEnvelopeFields(code = "errorCode", message = "errorMsg", data = "data")
                successCodes = setOf(0)
                allowNullData = true
                logLevel = if (BuildConfig.DEBUG) DuskNetworkLogLevel.BASIC else DuskNetworkLogLevel.NONE
                clientProvider = { buildHttpClient() }
            }
            // Storage / WebView 不覆写：保留框架安全默认值，演示「默认全装 + 宿主增量覆盖」。
        }
    }
    // endregion snippet:recipe.incremental-override

    override fun onCreate() {
        super.onCreate()
        val plain = DuskStorageRuntime.keyValueStore(this)
        val secret = EncryptedKeyValueStore(plain, DuskTink.openAndroidKeyset(this))
        storage = WanStorage(plain, appScope)
        cookies = WanCookieJar(secret, appScope)
        // 启动时一次性水合，保证首屏读取到的就是上次退出前的快照。
        runBlocking(Dispatchers.IO) {
            storage.hydrate()
            cookies.hydrate()
        }
        Dusk.lazyPut<WanStorage> { storage }
        Dusk.lazyPut<WanCookieJar> { cookies }
        // 请求入口跟随服务地址变化，必须按需创建；缓存单例会在调试地址切换后继续打旧地址。
        Dusk.factory<WanClient> { client }
        Dusk.factory<ArticleRepository> { WanRepository(gateway()) }
    }

    /** 读取由 Network 插件冻结配置派生的网络客户端，服务地址变化时替换基础地址。 */
    private fun network(): DuskNetwork = DuskNetworkRuntime.network().newBuilder().baseUrl(base).build()

    /** 创建统一请求网关。 */
    private fun gateway(): WanGateway = WanGateway.using(network())

    /**
     * Coil 3 复用网络插件冻结的客户端。
     *
     * 认证头、Cookie 与超时因此和接口请求完全一致，图片不会绕过会话或另建连接池。
     */
    override fun newImageLoader(context: PlatformContext): ImageLoader = ImageLoader.Builder(context)
        .components { add(OkHttpNetworkFetcherFactory(callFactory = { DuskNetworkRuntime.network().client })) }
        .build()

    /** 复用加密会话容器的 OkHttp 客户端。 */
    private fun buildHttpClient(): OkHttpClient = OkHttpClient.Builder()
        .cookieJar(cookies)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(20, TimeUnit.SECONDS)
        .build()
}
