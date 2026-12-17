/**
 * @projectName com.lzq.dusk.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 16:40
 * @version 2.3.1
 * @description: 网络状态监视器测试
 *
 * 默认网络接管后保留新网络状态，全部丢失时必须断网，同步查询过期不能留下假连接。
 */
package com.lzq.dusk.core.system

import android.app.Activity
import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.NetworkInfo
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetwork
import org.robolectric.shadows.ShadowNetworkCapabilities
import org.robolectric.shadows.ShadowNetworkInfo

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NetworkMonitorTest {
    private lateinit var application: Application
    private lateinit var manager: ConnectivityManager
    private lateinit var shadow: org.robolectric.shadows.ShadowConnectivityManager

    @Before
    fun setUp() {
        application = ApplicationProvider.getApplicationContext()
        manager = application.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        shadow = shadowOf(manager)
    }

    @Test
    fun losingWifiKeepsConnectedWhenCellularStillValidated() {
        val wifi = ShadowNetwork.newInstance(ConnectivityManager.TYPE_WIFI)
        val cellular = ShadowNetwork.newInstance(ConnectivityManager.TYPE_MOBILE)
        shadow.setNetworkCapabilities(wifi, capabilities(NetworkCapabilities.TRANSPORT_WIFI))
        shadow.setNetworkCapabilities(cellular, capabilities(NetworkCapabilities.TRANSPORT_CELLULAR))
        shadow.setActiveNetworkInfo(networkInfo(ConnectivityManager.TYPE_WIFI))
        val monitor = AndroidNetworkMonitor(application)
        monitor.start()
        val callback = shadow.networkCallbacks.single()
        assertTrue("初始活动网络可用时必须是已连接", monitor.isConnected.value)
        assertEquals(DuskNetworkType.WIFI, monitor.networkType.value)

        // Wi-Fi 掉线，系统已切到蜂窝。
        shadow.setActiveNetworkInfo(networkInfo(ConnectivityManager.TYPE_MOBILE))
        callback.onAvailable(cellular)
        callback.onCapabilitiesChanged(cellular, capabilities(NetworkCapabilities.TRANSPORT_CELLULAR))
        callback.onLost(wifi)

        assertTrue("仍有蜂窝可用时不得判定断网", monitor.isConnected.value)
        assertEquals("传输类型必须跟随新的活动网络", DuskNetworkType.CELLULAR, monitor.networkType.value)
        monitor.stop()
    }

    @Test
    fun losingLastNetworkMarksDisconnected() {
        val wifi = ShadowNetwork.newInstance(ConnectivityManager.TYPE_WIFI)
        shadow.setNetworkCapabilities(wifi, capabilities(NetworkCapabilities.TRANSPORT_WIFI))
        shadow.setActiveNetworkInfo(networkInfo(ConnectivityManager.TYPE_WIFI))
        val monitor = AndroidNetworkMonitor(application)
        monitor.start()
        val callback = shadow.networkCallbacks.single()
        assertTrue(monitor.isConnected.value)

        shadow.setActiveNetworkInfo(null)
        callback.onLost(wifi)

        assertFalse("没有任何活动网络时必须判定断网", monitor.isConnected.value)
        assertEquals(DuskNetworkType.NONE, monitor.networkType.value)
        monitor.stop()
    }

    @Test
    fun regainingValidatedNetworkRestoresConnected() {
        val cellular = ShadowNetwork.newInstance(ConnectivityManager.TYPE_MOBILE)
        shadow.setNetworkCapabilities(cellular, capabilities(NetworkCapabilities.TRANSPORT_CELLULAR))
        shadow.setActiveNetworkInfo(null)
        val monitor = AndroidNetworkMonitor(application)
        monitor.start()
        val callback = shadow.networkCallbacks.single()
        assertFalse("没有活动网络时初始为断网", monitor.isConnected.value)

        shadow.setActiveNetworkInfo(networkInfo(ConnectivityManager.TYPE_MOBILE))
        callback.onAvailable(cellular)
        callback.onCapabilitiesChanged(cellular, capabilities(NetworkCapabilities.TRANSPORT_CELLULAR))

        assertTrue("恢复可用网络后必须重新判定为已连接", monitor.isConnected.value)
        assertEquals(DuskNetworkType.CELLULAR, monitor.networkType.value)
        monitor.stop()
    }

    @Test
    fun networkWithoutValidatedCapabilityIsNotConnected() {
        val wifi = ShadowNetwork.newInstance(ConnectivityManager.TYPE_WIFI)
        shadow.setNetworkCapabilities(
            wifi,
            capabilities(NetworkCapabilities.TRANSPORT_WIFI, validated = false),
        )
        shadow.setActiveNetworkInfo(networkInfo(ConnectivityManager.TYPE_WIFI))
        val monitor = AndroidNetworkMonitor(application)
        monitor.start()

        assertFalse("未通过连通性校验的网络不得算已连接", monitor.isConnected.value)
        assertEquals(DuskNetworkType.NONE, monitor.networkType.value)
        monitor.stop()
    }

    @Test
    fun losingDefaultNetworkDisconnectsEvenWhenSynchronousQueryIsStale() {
        val wifi = ShadowNetwork.newInstance(ConnectivityManager.TYPE_WIFI)
        shadow.setNetworkCapabilities(wifi, capabilities(NetworkCapabilities.TRANSPORT_WIFI))
        shadow.setActiveNetworkInfo(networkInfo(ConnectivityManager.TYPE_WIFI))
        val monitor = AndroidNetworkMonitor(application)
        monitor.start()
        val callback = shadow.networkCallbacks.single()
        assertTrue(monitor.isConnected.value)

        callback.onLost(wifi)

        assertFalse("丢失默认网络后不能沿用同步查询的旧能力", monitor.isConnected.value)
        assertEquals(DuskNetworkType.NONE, monitor.networkType.value)
        monitor.stop()
    }

    @Test
    fun capabilityChangesUseEventEvenWhenSynchronousQueryIsStale() {
        val wifi = ShadowNetwork.newInstance(ConnectivityManager.TYPE_WIFI)
        shadow.setNetworkCapabilities(wifi, capabilities(NetworkCapabilities.TRANSPORT_WIFI))
        shadow.setActiveNetworkInfo(networkInfo(ConnectivityManager.TYPE_WIFI))
        val monitor = AndroidNetworkMonitor(application)
        monitor.start()
        val callback = shadow.networkCallbacks.single()

        callback.onCapabilitiesChanged(wifi, capabilities(NetworkCapabilities.TRANSPORT_WIFI, validated = false))
        assertFalse("能力事件失去系统验证后必须断网", monitor.isConnected.value)
        callback.onCapabilitiesChanged(wifi, capabilities(NetworkCapabilities.TRANSPORT_WIFI))
        assertTrue("能力恢复后必须恢复连接", monitor.isConnected.value)
        callback.onUnavailable()
        assertFalse("系统报告不可用时必须断网", monitor.isConnected.value)
        monitor.stop()
    }

    @Test
    fun foregroundResumeRechecksActiveNetworkAfterBackgroundStart() {
        // 应用在后台完成初始化时系统尚未向本应用放行活动网络，启动瞬间只能判为断网。
        val wifi = ShadowNetwork.newInstance(ConnectivityManager.TYPE_WIFI)
        shadow.setNetworkCapabilities(wifi, capabilities(NetworkCapabilities.TRANSPORT_WIFI))
        shadow.setActiveNetworkInfo(null)
        val monitor = AndroidNetworkMonitor(application)
        monitor.start()
        assertFalse("后台启动且活动网络被屏蔽时初始为断网", monitor.isConnected.value)

        // 应用进入前台后系统放行同一网络，但没有新的网络回调；恢复时必须按当前活动网络重算。
        shadow.setActiveNetworkInfo(networkInfo(ConnectivityManager.TYPE_WIFI))
        val controller = Robolectric.buildActivity(Activity::class.java).setup()

        assertTrue("回到前台后必须重新判定为已连接", monitor.isConnected.value)
        assertEquals(DuskNetworkType.WIFI, monitor.networkType.value)
        controller.close()
        monitor.stop()
    }

    private fun capabilities(transport: Int, validated: Boolean = true): NetworkCapabilities {
        val capabilities = ShadowNetworkCapabilities.newInstance()
        val shadowCapabilities = shadowOf(capabilities)
        shadowCapabilities.addTransportType(transport)
        shadowCapabilities.addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        if (validated) shadowCapabilities.addCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        return capabilities
    }

    private fun networkInfo(type: Int): NetworkInfo =
        ShadowNetworkInfo.newInstance(NetworkInfo.DetailedState.CONNECTED, type, 0, true, true)
}
