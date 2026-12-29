/**
 * @projectName com.lzq.dusk.navigation
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 01:20
 * @version 2.2.0
 * @description: 导航插件配置与运行时
 *
 * 安装动作只冻结配置与宿主上下文；远端配置刷新放到后台协程，
 * 不创建返回栈、不读磁盘、不发起请求，冷启动保持零阻塞。
 */
package com.lzq.dusk.navigation.config

import android.app.Application
import androidx.annotation.AnyThread
import com.lzq.dusk.navigation.controller.DuskNavController
import com.lzq.dusk.navigation.controller.DuskNavEvent
import com.lzq.dusk.navigation.deeplink.DuskDeepLink
import com.lzq.dusk.navigation.guard.DuskNavGuard
import com.lzq.dusk.navigation.h5.DuskH5ExternalPolicy
import com.lzq.dusk.navigation.payload.DuskRoutePayload
import com.lzq.dusk.navigation.payload.DuskRoutePayloadDecoder
import com.lzq.dusk.navigation.payload.DuskRouteRegistry
import com.lzq.dusk.navigation.payload.DuskRouteResolver
import com.lzq.dusk.navigation.payload.JsonDuskRoutePayloadDecoder
import com.lzq.dusk.navigation.route.DuskRoute
import com.lzq.dusk.storage.keyvalue.KeyValueStore
import com.lzq.dusk.storage.plugin.DuskStorageRuntime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** 导航插件配置，宿主在 `install(NavigationPlugin)` 中微调。 */
class DuskNavigationConfig {
    /** 深链规则，按声明顺序匹配。 */
    var deepLinks: List<DuskDeepLink> = emptyList()

    /** 导航守卫链，按声明顺序执行。 */
    var guards: List<DuskNavGuard> = emptyList()

    /** 可观测事件回调，只上报异常与拒绝类事件。 */
    var onEvent: ((DuskNavEvent) -> Unit)? = null

    /** 未知页面与参数错误时优先使用的兜底路由。 */
    var fallbackRoute: DuskRoute? = null

    /** 未知页面的接管回调，返回空值继续走兜底与忽略。 */
    var onUnknownPage: ((String, DuskRoutePayload) -> DuskRoute?)? = null

    /**
     * 参数解码失败的接管回调，返回空值继续走兜底。
     *
     * 页面参数解码失败时第一个入参是页面名。`DuskNavController.results()` 收到无法解码的结果载荷时
     * 也会以原始载荷调用本回调，仅供宿主观测，此时返回值被忽略。
     */
    var onDecodeError: ((String, Throwable) -> DuskRoute?)? = null

    /** 页面指令解码器，默认读取 `{"page","params"}`。 */
    var payloadDecoder: DuskRoutePayloadDecoder = JsonDuskRoutePayloadDecoder()

    /** 远端路由配置来源，空值表示不拉取远端配置。 */
    var routeConfigSource: DuskRouteConfigSource? = null

    /** 路由配置缓存，空值表示使用框架默认键值存储。 */
    var routeConfigCache: KeyValueStore? = null

    /** 页面注册表，宿主可在安装前后继续注册页面。 */
    var registry: DuskRouteRegistry = DuskRouteRegistry()

    /** H5 允许加载的主机白名单，与 WebView 策略取交集。 */
    var h5Whitelist: Set<String> = emptySet()

    /** H5 域外跳转策略，默认拒绝。 */
    var h5ExternalPolicy: DuskH5ExternalPolicy = DuskH5ExternalPolicy.DENY

    /** 冻结为不可变快照，后续宿主修改配置字段不会影响运行时。 */
    internal fun snapshot(): DuskNavigationOptions = DuskNavigationOptions(
        deepLinks = deepLinks.toList(),
        guards = guards.toList(),
        onEvent = onEvent,
        fallbackRoute = fallbackRoute,
        onUnknownPage = onUnknownPage,
        onDecodeError = onDecodeError,
        payloadDecoder = payloadDecoder,
        routeConfigSource = routeConfigSource,
        routeConfigCache = routeConfigCache,
        registry = registry,
        h5Whitelist = h5Whitelist.toSet(),
        h5ExternalPolicy = h5ExternalPolicy,
    )
}

/** 安装后冻结的导航配置。 */
internal class DuskNavigationOptions(
    val deepLinks: List<DuskDeepLink> = emptyList(),
    val guards: List<DuskNavGuard> = emptyList(),
    val onEvent: ((DuskNavEvent) -> Unit)? = null,
    val fallbackRoute: DuskRoute? = null,
    val onUnknownPage: ((String, DuskRoutePayload) -> DuskRoute?)? = null,
    val onDecodeError: ((String, Throwable) -> DuskRoute?)? = null,
    val payloadDecoder: DuskRoutePayloadDecoder = JsonDuskRoutePayloadDecoder(),
    val routeConfigSource: DuskRouteConfigSource? = null,
    val routeConfigCache: KeyValueStore? = null,
    val registry: DuskRouteRegistry = DuskRouteRegistry(),
    val h5Whitelist: Set<String> = emptySet(),
    val h5ExternalPolicy: DuskH5ExternalPolicy = DuskH5ExternalPolicy.DENY,
)

/**
 * 导航运行时状态。
 *
 * 保存冻结配置、生效路由配置、页面注册表与当前挂载的控制器；
 * 远端刷新使用独立作用域与互斥量，重复刷新不会并发改写状态。
 */
@AnyThread
internal object DuskNavigationRuntime {
    private val lock = Any()
    private var installedOptions = DuskNavigationOptions()
    private var application: Application? = null
    private var activeRouteConfig = DuskRouteConfig(version = 0)
    private val configStateFlow = MutableStateFlow(DuskRouteConfigState(DuskRouteConfigOrigin.DEFAULT, 0L))
    private val refreshMutex = Mutex()
    private var refreshScope: CoroutineScope? = null

    @Volatile
    private var controller: DuskNavController? = null

    /** 是否已安装导航插件。 */
    var isInstalled: Boolean = false
        private set

    /** 当前挂载的控制器，用于深链与 payload 分发。 */
    val activeController: DuskNavController?
        get() = controller

    /** 读取已安装配置，未安装时返回空配置。 */
    fun options(): DuskNavigationOptions = synchronized(lock) { installedOptions }

    /** 读取当前生效的路由配置。 */
    fun routeConfig(): DuskRouteConfig = synchronized(lock) { activeRouteConfig }

    /** 观察路由配置来源与错误状态。 */
    fun routeConfigState(): StateFlow<DuskRouteConfigState> = configStateFlow.asStateFlow()

    /** 返回页面注册表。 */
    fun registry(): DuskRouteRegistry = options().registry

    /** 用当前配置构造解析器。 */
    fun resolver(): DuskRouteResolver = DuskRouteResolver(options(), routeConfig(), registry())

    /** 安装插件配置；覆盖旧配置但不触碰已有控制器。 */
    fun install(options: DuskNavigationOptions, host: Application? = null) {
        synchronized(lock) {
            installedOptions = options
            application = host
            activeRouteConfig = DuskRouteConfig(version = 0)
            isInstalled = true
        }
        configStateFlow.value = DuskRouteConfigState(DuskRouteConfigOrigin.DEFAULT, 0L)
        if (options.routeConfigSource != null) {
            scope().launch { refreshAwait() }
        }
    }

    /** 在后台刷新一次路由配置。 */
    fun refresh() {
        scope().launch { refreshAwait() }
    }

    /** 可等待的刷新入口，供测试与宿主诊断使用。 */
    suspend fun refreshAwait(): DuskRouteConfigResolution = refreshMutex.withLock {
        val current = options()
        val store = current.routeConfigCache ?: application?.let { host ->
            runCatching { DuskStorageRuntime.keyValueStore(host) }.getOrNull()
        }
        val resolution = DuskRouteConfigResolver(current.routeConfigSource, store).refresh()
        synchronized(lock) { activeRouteConfig = resolution.config }
        configStateFlow.value = resolution.state
        resolution
    }

    /** 绑定当前控制器，重复绑定以最后一次为准。 */
    fun attach(target: DuskNavController) {
        controller = target
    }

    /** 解绑控制器；只有仍是同一个实例时才清空。 */
    fun detach(target: DuskNavController) {
        if (controller === target) controller = null
    }

    /** 回滚安装状态，供事务回滚与测试隔离使用。 */
    fun reset() {
        synchronized(lock) {
            installedOptions = DuskNavigationOptions()
            application = null
            activeRouteConfig = DuskRouteConfig(version = 0)
            isInstalled = false
            refreshScope?.cancel()
            refreshScope = null
        }
        configStateFlow.value = DuskRouteConfigState(DuskRouteConfigOrigin.DEFAULT, 0L)
        controller = null
    }

    private fun scope(): CoroutineScope = synchronized(lock) {
        refreshScope ?: CoroutineScope(SupervisorJob() + Dispatchers.IO).also { refreshScope = it }
    }
}
