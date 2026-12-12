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

import android.app.Application
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean

/** 当前生效的网络类型。 */
enum class DuskNetworkType { UNKNOWN, NONE, WIFI, CELLULAR, ETHERNET, VPN, OTHER }

/** 网络状态读取契约，测试可提供确定性替身。 */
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
class AndroidNetworkMonitor(private val application: Application) : NetworkMonitor {
    private val connected = MutableStateFlow(false)
    private val type = MutableStateFlow(DuskNetworkType.UNKNOWN)
    private val started = AtomicBoolean(false)
    private val lock = Any()

    private var callback: ConnectivityManager.NetworkCallback? = null

    override val isConnected: StateFlow<Boolean> = connected.asStateFlow()
    override val networkType: StateFlow<DuskNetworkType> = type.asStateFlow()

    override fun start() {
        if (!started.compareAndSet(false, true)) return
        val manager = application.getSystemService(ConnectivityManager::class.java)
        if (manager == null) {
            started.set(false)
            return
        }
        val networkCallback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = refresh(manager)

            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) = refresh(manager)

            override fun onLost(network: Network) = refresh(manager)

            override fun onUnavailable() = refresh(manager)
        }
        synchronized(lock) { callback = networkCallback }
        val registered = runCatching {
            manager.registerNetworkCallback(
                NetworkRequest.Builder()
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .build(),
                networkCallback,
            )
        }.isSuccess
        if (!registered) {
            synchronized(lock) { callback = null }
            started.set(false)
            return
        }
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
            runCatching { manager.unregisterNetworkCallback(active) }
        }
    }

    /**
     * 按当前活动网络重算连通状态。
     *
     * 单个网络丢失不代表断网（Wi-Fi 掉线时蜂窝通常仍在用），所以所有回调都统一查询
     * `ConnectivityManager` 的活动网络：只有具备 INTERNET 与 VALIDATED 能力才算已连接，
     * 传输类型也随活动网络更新。
     */
    private fun refresh(manager: ConnectivityManager) {
        val capabilities = manager.getNetworkCapabilities(manager.activeNetwork)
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
