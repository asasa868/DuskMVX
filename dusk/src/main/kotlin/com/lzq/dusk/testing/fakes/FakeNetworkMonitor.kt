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

import androidx.annotation.AnyThread
import com.lzq.dusk.core.system.DuskNetworkType
import com.lzq.dusk.core.system.NetworkMonitor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicInteger

/** 可控网络状态监视器。 */
@AnyThread
class FakeNetworkMonitor(
    initialConnected: Boolean = true,
    initialType: DuskNetworkType = if (initialConnected) DuskNetworkType.WIFI else DuskNetworkType.NONE,
) : NetworkMonitor {
    private val connected = MutableStateFlow(initialConnected)
    private val type = MutableStateFlow(
        when {
            !initialConnected -> DuskNetworkType.NONE
            initialType == DuskNetworkType.NONE -> DuskNetworkType.WIFI
            else -> initialType
        },
    )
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

    /**
     * 切换连通状态。
     *
     * 保持「已连接 ⇔ 网络类型非 [DuskNetworkType.NONE]」不变量：
     * 断开时类型归零，重新连接时若类型仍为零则补为 [DuskNetworkType.WIFI]。
     */
    fun setConnected(value: Boolean) {
        if (!value) {
            type.value = DuskNetworkType.NONE
            connected.value = false
            return
        }
        if (type.value == DuskNetworkType.NONE) type.value = DuskNetworkType.WIFI
        connected.value = true
    }

    /**
     * 切换网络类型。
     *
     * 切到 [DuskNetworkType.NONE] 表示断网，连通状态同步归零；切到其他类型视为已连接。
     */
    fun setNetworkType(value: DuskNetworkType) {
        if (value == DuskNetworkType.NONE) {
            type.value = DuskNetworkType.NONE
            connected.value = false
            return
        }
        type.value = value
        connected.value = true
    }
}
