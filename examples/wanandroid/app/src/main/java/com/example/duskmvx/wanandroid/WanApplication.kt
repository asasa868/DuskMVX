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

import android.app.Application
import android.os.Build
import com.example.duskmvx.wanandroid.core.ArticleRepository
import com.example.duskmvx.wanandroid.core.DuskFavoriteGateway
import com.example.duskmvx.wanandroid.core.FavoriteCollectionIds
import com.example.duskmvx.wanandroid.core.FavoriteRequest
import com.example.duskmvx.wanandroid.core.FavoriteSync
import com.example.duskmvx.wanandroid.core.WanClient
import com.example.duskmvx.wanandroid.core.WanEndpointApi
import com.example.duskmvx.wanandroid.core.WanFailure
import com.example.duskmvx.wanandroid.core.User
import com.example.duskmvx.wanandroid.core.WanFeatureFlags
import com.example.duskmvx.wanandroid.core.WanGateway
import com.example.duskmvx.wanandroid.core.WanRepository
import com.example.duskmvx.wanandroid.core.WanStorage
import com.example.duskmvx.wanandroid.core.safeWebUrl
import com.example.duskmvx.wanandroid.data.WanDemoDatabase
import com.example.duskmvx.wanandroid.data.WanDemoLocalData
import com.lzq.dusk.Dusk
import com.lzq.dusk.DuskApplication
import com.lzq.dusk.core.plugin.builtin.CorePlugin
import com.lzq.dusk.core.plugin.builtin.CrashPlugin
import com.lzq.dusk.core.plugin.DuskConfiguration
import com.lzq.dusk.core.state.FeatureFlags
import com.lzq.dusk.core.plugin.builtin.LogLevel
import com.lzq.dusk.core.plugin.builtin.LoggingPlugin
import com.lzq.dusk.factory
import com.lzq.dusk.lazyPut
import com.lzq.dusk.network.http.DuskEnvelopeFields
import com.lzq.dusk.network.http.DuskNetwork
import com.lzq.dusk.network.http.DuskNetworkLogLevel
import com.lzq.dusk.network.http.DuskNetworkRuntime
import com.lzq.dusk.network.http.NetworkPlugin
import com.lzq.dusk.push.plugin.PushPlugin
import com.lzq.dusk.session.DuskCookieJar
import com.lzq.dusk.session.DuskSession
import com.lzq.dusk.storage.plugin.DuskStorageRuntime
import com.lzq.dusk.telemetry.event.DuskAnalyticsSink
import com.lzq.dusk.telemetry.plugin.TelemetryPlugin
import com.lzq.dusk.work.DuskWork
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

/** 暮光阅读宿主应用。 */
class WanApplication : DuskApplication(), SingletonImageLoader.Factory {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val startupLock = Any()
    private var startupJob: Job? = null
    internal val startupCoordinator = WanStartupCoordinator()

    /** 本地明文存储：设置、搜索与浏览记录。 */
    lateinit var storage: WanStorage
        private set

    /** 加密会话容器：登录 Cookie 使用框架的 Tink 加密会话落盘。 */
    lateinit var cookies: DuskCookieJar
        private set

    /** 离线收藏队列：断网收藏先落本地，恢复网络后由 `DuskWork` 自动重放。 */
    lateinit var favoriteGateway: DuskFavoriteGateway
        private set

    /** 功能开关：离线阅读默认开启，设置页开关以调试覆盖生效。 */
    lateinit var featureFlags: WanFeatureFlags
        private set

    /** 本地 Room 演示库：启动即登记，调试面板「本地数据」据此展示表与行。 */
    lateinit var demoDatabase: WanDemoDatabase
        private set

    /** 站外收藏返回的记录编号，跨进程保留以支持取消收藏。 */
    private lateinit var collectionIds: FavoriteCollectionIds

    /** 当前服务地址，收藏请求入队时一并记录。 */
    val baseUrl: String get() = base

    private var base = "https://wanandroid.com/"
    private var currentClient: WanClient? = null

    /** 当前进程的请求入口，服务地址变化后重建。 */
    val client: WanClient
        get() = currentClient ?: WanClient(WanEndpointApi(gateway()), storage, baseUrl = base).also { currentClient = it }

    /** 调试启动参数只覆盖当前进程服务地址，发布构建完全忽略。 */
    fun configureBaseUrl(value: String?) {
        if (BuildConfig.DEBUG && !value.isNullOrBlank() && safeWebUrl(value)) {
            val target = value.trimEnd('/') + "/"
            if (target != base) {
                base = target
                currentClient = null
                if (::favoriteGateway.isInitialized && startupCoordinator.state.value is WanStartupState.Ready) {
                    favoriteGateway.bindSession(favoriteGateway.sessionGeneration() + 1L, storage.user.value.id.takeIf { it > 0 }, base)
                }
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
            // 推送默认 DEFERRED：示例同样在 onCreate 中激活；激活前不注册任何通道。
            install(PushPlugin) {
                enabled = true
                autoRouteClicks = true
            }
            // 埋点默认 DEFERRED：示例在 onCreate 中显式激活；同意前不发送任何事件或掉帧数据。
            install(TelemetryPlugin) {
                enabled = true
                consent = false
                jankStatsEnabled = true
                sinks.add(DuskAnalyticsSink { event -> TelemetryDemo.record(event) })
            }
            install(NetworkPlugin) {
                envelopeFields = DuskEnvelopeFields(code = "errorCode", message = "errorMsg", data = "data")
                successCodes = setOf(0)
                allowNullData = true
                logLevel = if (BuildConfig.DEBUG) DuskNetworkLogLevel.BASIC else DuskNetworkLogLevel.NONE
                clientProvider = { buildHttpClient() }
            }
            // 2.2 导航：深链、H5 白名单、后端路由配置与页面注册表都在安装期冻结。
            installWanNavigation(this@WanApplication)
            // Storage / WebView 不覆写：保留框架安全默认值，演示「默认全装 + 宿主增量覆盖」。
        }
    }
    // endregion snippet:recipe.incremental-override

    override fun onCreate() {
        super.onCreate()
        // 探针只验证框架默认存储。示例数据库与收藏任务仍由主进程启动。
        if (BuildConfig.DEBUG && currentProcessName() == "$packageName:dusk_probe") return
        // 推送与埋点插件都是 DEFERRED：示例在启动后显式激活，未激活前不注册通道、不接收事件。
        Dusk.activateDeferred()
        PushDemo.start()
        val plain = DuskStorageRuntime.keyValueStore(this)
        storage = WanStorage(plain, appScope)
        // region snippet:sample.cookie-create
        cookies = DuskSession.encrypted(this, appScope)
        // endregion
        collectionIds = FavoriteCollectionIds(plain, appScope)
        favoriteGateway = DuskFavoriteGateway(plain, appScope, DuskWork::enqueueOperation, collectionIds, base)
        featureFlags = WanFeatureFlags.create(plain)
        // region snippet:sample.room-register
        // 2.4 本地数据：打开示例 Room 库并登记，随后异步写入示例行。
        demoDatabase = WanDemoLocalData.open(this)
        WanDemoLocalData.register(demoDatabase)
        appScope.launch { WanDemoLocalData.seed(demoDatabase) }
        // endregion
        // 登记到依赖容器，调试面板才能读取并写入功能开关覆盖。
        Dusk.put(FeatureFlags::class, featureFlags.delegate)
        registerFavoriteHandler()
        Dusk.lazyPut<WanStorage> { storage }
        Dusk.lazyPut<DuskCookieJar> { cookies }
        // 请求入口跟随服务地址变化，必须按需创建；缓存单例会在调试地址切换后继续打旧地址。
        Dusk.factory<WanClient> { client }
        Dusk.factory<ArticleRepository> { WanRepository(gateway()) }
        startStartupRestore()
    }

    internal fun currentProcessName(): String? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        Application.getProcessName()
    } else {
        runCatching { File("/proc/self/cmdline").readText().substringBefore(' ') }.getOrNull()
    }

    /** 首屏只观察启动状态；水合、绑定和开关恢复全部在应用作用域完成。 */
    private fun startStartupRestore(markRestoring: Boolean = false) {
        synchronized(startupLock) {
            if (startupJob?.isActive == true) return
            if (markRestoring) startupCoordinator.markRestoring()
            val job = appScope.launch {
                startupCoordinator.restore {
                    restoreWanStartup(
                        storage = storage,
                        cookies = cookies,
                        collectionIds = collectionIds,
                        favoriteGateway = favoriteGateway,
                        environment = { base },
                    ) { settings ->
                        featureFlags.setOfflineReading(settings.offlineReading)
                    }
                }
                if (startupCoordinator.state.value is WanStartupState.Ready) {
                    appScope.launch { featureFlags.load() }
                }
            }
            startupJob = job
            job.invokeOnCompletion {
                synchronized(startupLock) {
                    if (startupJob === job) startupJob = null
                }
            }
        }
    }

    /** 失败页重试入口；保持原会话代次，只有恢复成功后 Worker 才会继续执行。 */
    internal fun retryStartup() {
        if (startupCoordinator.state.value !is WanStartupState.Failed) return
        startStartupRestore(markRestoring = true)
    }

    /**
     * 注册离线收藏处理器。
     *
     * 处理器在 Worker 线程执行，只依赖进程内已有的存储与请求入口；
     * 账号或服务地址已经切换时直接丢弃旧任务，避免写到错误的服务端。
     */
    private fun registerFavoriteHandler() {
        DuskWork.registerHandler(DuskFavoriteGateway.HANDLER_ID) { payload ->
            when (val startup = startupCoordinator.awaitReady()) {
                is WanStartupState.Failed -> return@registerHandler Result.failure(startup.error)
                WanStartupState.Restoring -> return@registerHandler Result.failure(IllegalStateException("启动恢复未完成"))
                is WanStartupState.Ready -> Unit
            }
            val decoded = FavoriteRequest.decode(payload)
            val request = favoriteGateway.resolveWorkerRequest(decoded)
                ?: return@registerHandler Result.success(Unit)
            val authorized: (FavoriteRequest) -> Boolean = { candidate ->
                candidate.userId > 0 && candidate.userId == storage.user.value.id &&
                    (candidate.baseUrl.isBlank() || candidate.baseUrl == base) &&
                    candidate.environment.ifBlank { candidate.baseUrl.ifBlank { base } } == base &&
                    favoriteGateway.matchesCurrentSession(candidate)
            }
            if (!authorized(request)) return@registerHandler Result.success(Unit)
            // 同步器已持久化最终阶段，再次标记失败会覆盖等待确认的状态。
            val result = favoriteGateway.runSync(request, FavoriteSync(client.api, collectionIds), authorized)
            if (result.exceptionOrNull() == WanFailure.LoginRequired) {
                // 和前台登录串行，避免旧任务在校验后清掉新账号的凭据。
                withContext(Dispatchers.Main.immediate) {
                    if (authorized(request)) {
                        favoriteGateway.bindSession(request.sessionGeneration + 1L, null, base)
                        cookies.clear()
                        storage.saveUser(User())
                    }
                }
            }
            result
        }
    }

    /**
     * 仅设备测试使用：清空离线队列并取消未完成的收藏任务，避免用例之间互相污染。
     *
     * `WorkManager` 的初始化与取消都要求在主线程执行，这里统一切到主线程。
     */
    fun resetFavoriteQueueForTest() {
        runBlocking(Dispatchers.Main) {
            favoriteGateway.clear()
            collectionIds.clear()
            favoriteGateway.bindSession(favoriteGateway.sessionGeneration(), null, base)
        }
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
