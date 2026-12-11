/**
 * @projectName com.lzq.dusk.testing
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 02:48
 * @version 2.0.0
 * @description: 可控网络状态测试替身
 *
 * 只维护状态流，不注册任何系统回调；测试可显式切换连通性与网络类型。
 */
package com.lzq.dusk.testing.fakes

import com.lzq.dusk.core.system.DuskNetworkType
import com.lzq.dusk.core.system.NetworkMonitor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicInteger

/** 可控网络状态监视器。 */
class FakeNetworkMonitor(
    initialConnected: Boolean = true,
    initialType: DuskNetworkType = if (initialConnected) DuskNetworkType.WIFI else DuskNetworkType.NONE,
) : NetworkMonitor {
    private val connected = MutableStateFlow(initialConnected)
    private val type = MutableStateFlow(initialType)
    private val starts = AtomicInteger(0)
    private val stops = AtomicInteger(0)

    override val isConnected: StateFlow<Boolean> = connected.asStateFlow()

    override val networkType: StateFlow<DuskNetworkType> = type.asStateFlow()

    /** 已调用 [start] 的次数。 */
    val startCount: Int
        get() = starts.get()

    /** 已调用 [stop] 的次数。 */
    val stopCount: Int
        get() = stops.get()

    override fun start() {
        starts.incrementAndGet()
    }

    override fun stop() {
        stops.incrementAndGet()
    }

    /** 切换连通状态，未连接时网络类型自动变为 [DuskNetworkType.NONE]。 */
    fun setConnected(value: Boolean) {
        connected.value = value
        if (!value) type.value = DuskNetworkType.NONE
    }

    /** 切换网络类型。 */
    fun setNetworkType(value: DuskNetworkType) {
        type.value = value
        if (value != DuskNetworkType.NONE) connected.value = true
    }
}
