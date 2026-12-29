/**
 * @projectName com.lzq.dusk.network
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 19:42
 * @version 2.0.0
 * @description: 内置网络插件的运行时登记表
 *
 * `Network` 插件安装时只把不可变配置冻结到这里，绝不创建 `OkHttpClient`；
 * 客户端在首次读取 [network] 且首次访问其 `client` 时才实例化一次，
 * 因此可以用 [clientInitializations] 直接断言冷启动零实例化。
 */
package com.lzq.dusk.network.http

import androidx.annotation.AnyThread
import java.util.concurrent.atomic.AtomicInteger

/** 网络能力的运行时登记表。 */
@AnyThread
object DuskNetworkRuntime {
    private val lock = Any()
    private var options: DuskNetworkOptions? = null
    private var network: DuskNetwork? = null
    private val initializations = AtomicInteger(0)

    @Volatile
    private var errorHandler: ((DuskHttpResult<*>) -> Unit)? = null

    /** 是否已由插件完成配置冻结。 */
    val isInstalled: Boolean
        get() = synchronized(lock) { options != null }

    /** 当前已经创建的 `OkHttpClient` 实例数量，冷启动必须为零。 */
    val clientInitializations: Int
        get() = initializations.get()

    /** 冻结插件配置，不创建任何客户端或线程池。 */
    internal fun install(value: DuskNetworkOptions, handler: ((DuskHttpResult<*>) -> Unit)?) {
        synchronized(lock) {
            options = value
            errorHandler = handler
            network = null
        }
    }

    /**
     * 返回当前网络客户端。
     *
     * 未安装插件时使用框架默认配置，保证门面读取不会空指针。
     */
    fun network(): DuskNetwork = synchronized(lock) {
        network ?: DuskNetwork(
            options = options ?: DuskNetworkOptions(),
            onClientInitialized = { initializations.incrementAndGet() },
        ).also { network = it }
    }

    /** 读取已冻结的主基础地址，供调试覆盖校验主域名是否可用；不创建网络客户端。 */
    internal fun primaryBaseUrl(): String? = synchronized(lock) { options?.baseUrl }

    /** 仅访问已经登记的包装对象，不为观测创建网络客户端。 */
    internal fun debugSnapshotIfCreated(): NetworkDebugSnapshot = synchronized(lock) {
        network?.debugSnapshotIfCreated() ?: NetworkDebugSnapshot(created = false)
    }

    /** 把一次请求结果投递给宿主注册的错误处理器；处理器自身异常不影响请求结果。 */
    internal fun report(result: DuskHttpResult<*>) {
        val handler = errorHandler ?: return
        if (result is DuskHttpResult.Success) return
        val _ = runCatching { handler(result) }
    }

    /** 清空登记表与计数，供插件回滚与测试隔离使用。 */
    fun reset() {
        synchronized(lock) {
            options = null
            network = null
            errorHandler = null
            initializations.set(0)
            DuskNetworkDebugHooks.reset()
        }
    }
}

/** 现有客户端与缓存的只读数值，空值表示尚未创建或不适用。 */
internal data class NetworkDebugSnapshot(
    val created: Boolean,
    val cacheConfigured: Boolean? = null,
    val cacheBytes: Long? = null,
    val cacheMaxBytes: Long? = null,
    val runningCalls: Int? = null,
    val queuedCalls: Int? = null,
    val cacheError: NetworkCacheError? = null,
)

/** 缓存读取失败的分类，不携带异常文本或路径。 */
internal enum class NetworkCacheError { IO, CLOSED, ACCESS_DENIED }
