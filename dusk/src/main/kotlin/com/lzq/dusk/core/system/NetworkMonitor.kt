/**
 * @projectName com.lzq.dusk.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 19:40
 * @version 2.0.0
 * @description: 网络状态监视器
 *
 * 只使用 `ConnectivityManager.NetworkCallback` 与 `NetworkCapabilities`，
 * 全程不触碰自 API 29 起废弃的 `NetworkInfo`，并以状态流对外暴露连通性与网络类型。
 */
package com.lzq.dusk.core.system

import android.app.Activity
import android.app.Application
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Bundle
import androidx.annotation.AnyThread
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean

/** 当前生效的网络类型。 */
enum class DuskNetworkType { UNKNOWN, NONE, WIFI, CELLULAR, ETHERNET, VPN, OTHER }

/** 网络状态读取契约，测试可提供确定性替身。 */
@AnyThread
interface NetworkMonitor {
    /** 当前是否存在可用网络。 */
    val isConnected: StateFlow<Boolean>

    /** 当前生效的网络类型。 */
    val networkType: StateFlow<DuskNetworkType>

    /** 开始监听网络变化，重复调用保持幂等。 */
    fun start()

    /** 停止监听并释放系统回调。 */
    fun stop()
}

/**
 * 未接入系统服务时的占位实现。
 *
 * 初始化之前容器使用该实现，保证任何 `Dusk.isConnected` 读取都不会触发空指针。
 */
internal class InactiveNetworkMonitor : NetworkMonitor {
    private val connected = MutableStateFlow(false)
    private val type = MutableStateFlow(DuskNetworkType.UNKNOWN)

    override val isConnected: StateFlow<Boolean> = connected.asStateFlow()
    override val networkType: StateFlow<DuskNetworkType> = type.asStateFlow()

    override fun start() = Unit

    override fun stop() = Unit
}

/**
 * 基于系统网络回调的监视器。
 *
 * 构造过程不注册任何回调，必须显式调用 [start] 才会订阅系统事件；
 * 注册失败时退化为「未知网络」而不是抛出异常打断应用启动。
 */
@AnyThread
class AndroidNetworkMonitor(private val application: Application) : NetworkMonitor {
    private val connected = MutableStateFlow(false)
    private val type = MutableStateFlow(DuskNetworkType.UNKNOWN)
    private val started = AtomicBoolean(false)
    private val lock = Any()

    private var callback: ConnectivityManager.NetworkCallback? = null
    @Volatile private var currentNetwork: Network? = null
    private var lifecycleCallbacks: Application.ActivityLifecycleCallbacks? = null

    override val isConnected: StateFlow<Boolean> = connected.asStateFlow()
    override val networkType: StateFlow<DuskNetworkType> = type.asStateFlow()

    override fun start() {
        if (!started.compareAndSet(false, true)) return
        val manager = application.getSystemService(ConnectivityManager::class.java)
        if (manager == null) {
            started.set(false)
            return
        }
        currentNetwork = manager.activeNetwork
        update(manager.getNetworkCapabilities(currentNetwork))
        val networkCallback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                currentNetwork = network
            }

            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                if (network == currentNetwork) update(capabilities)
            }

            override fun onLost(network: Network) {
                if (network == currentNetwork) {
                    currentNetwork = null
                    update(null)
                }
            }

            override fun onUnavailable() {
                currentNetwork = null
                update(null)
            }
        }
        synchronized(lock) { callback = networkCallback }
        val registered = runCatching {
            manager.registerDefaultNetworkCallback(networkCallback)
        }.isSuccess
        if (!registered) {
            synchronized(lock) { callback = null }
            currentNetwork = null
            connected.value = false
            type.value = DuskNetworkType.UNKNOWN
            started.set(false)
            return
        }
        // 应用在后台完成初始化时，系统可能尚未向本应用放行活动网络；前台恢复后没有新的网络回调，
        // 必须按生命周期再算一次，否则连通状态会一直停留在启动时的断网结果。
        val callbacks = object : Application.ActivityLifecycleCallbacks {
            override fun onActivityResumed(activity: Activity) = refresh(manager)

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit

            override fun onActivityStarted(activity: Activity) = Unit

            override fun onActivityPaused(activity: Activity) = Unit

            override fun onActivityStopped(activity: Activity) = Unit

            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

            override fun onActivityDestroyed(activity: Activity) = Unit
        }
        application.registerActivityLifecycleCallbacks(callbacks)
        synchronized(lock) { lifecycleCallbacks = callbacks }
        refresh(manager)
    }

    override fun stop() {
        if (!started.compareAndSet(true, false)) return
        val manager = application.getSystemService(ConnectivityManager::class.java)
        val active = synchronized(lock) {
            val current = callback
            callback = null
            current
        }
        if (manager != null && active != null) {
            val _ = runCatching { manager.unregisterNetworkCallback(active) }
        }
        val lifecycle = synchronized(lock) {
            val current = lifecycleCallbacks
            lifecycleCallbacks = null
            current
        }
        if (lifecycle != null) {
            val _ = runCatching { application.unregisterActivityLifecycleCallbacks(lifecycle) }
        }
    }

    /** 前台恢复时按系统当前放行的默认网络重新判定。 */
    private fun refresh(manager: ConnectivityManager) {
        currentNetwork = manager.activeNetwork
        update(manager.getNetworkCapabilities(currentNetwork))
    }

    /**
     * 按默认网络事件更新连通状态。
     *
     * 回调到达时同步查询可能仍返回切换前的默认网络，最后一次丢失事件便会留下过期状态。
     * 默认网络能力以事件参数为准，旧网络的迟到事件不能覆盖已接管的新网络。
     * 只有具备互联网访问与系统验证能力才算已连接。
     */
    private fun update(capabilities: NetworkCapabilities?) {
        val usable = capabilities != null &&
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        connected.value = usable
        type.value = if (usable) classify(capabilities) else DuskNetworkType.NONE
    }

    private fun classify(capabilities: NetworkCapabilities?): DuskNetworkType {
        if (capabilities == null) return DuskNetworkType.NONE
        return when {
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> DuskNetworkType.VPN
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> DuskNetworkType.WIFI
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> DuskNetworkType.CELLULAR
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> DuskNetworkType.ETHERNET
            else -> DuskNetworkType.OTHER
        }
    }
}
