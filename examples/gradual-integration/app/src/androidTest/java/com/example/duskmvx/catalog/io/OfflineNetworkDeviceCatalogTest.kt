package com.example.duskmvx.catalog.io

import android.app.Application
import android.Manifest
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lzq.dawn.DawnBridge
import com.lzq.dawn.util.execution.thread.ThreadUtils
import com.lzq.dawn.util.network.NetworkUtils
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * @projectName DuskMVX
 * @version 公开依赖零点零三十二
 * @description 需分配预先离线且全新启动的隔离设备，不由测试修改无线网或系统网络配置。
 */
@RunWith(AndroidJUnit4::class)
class OfflineNetworkDeviceCatalogTest {
    /** 默认公网探测只在已离线的隔离网络内执行，避免向公共服务发送流量。 */
    @Before
    fun requireAllocatedOfflineDevice() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        assertEquals("无线状态检测需要在应用清单声明普通权限",
            PackageManager.PERMISSION_GRANTED, application.checkSelfPermission(Manifest.permission.ACCESS_WIFI_STATE))
        DawnBridge.init(application)
        assertFalse("仅允许预先分配的离线设备运行本类", NetworkUtils.isConnected)
    }

    /** 不可解析公网域名时默认域名探测返回失败。 */
    @Test
    fun defaultDnsFailsOffline() { assertFalse(NetworkUtils.isAvailableByDns) }

    /** 无公网路由时默认探测地址不可达。 */
    @Test
    fun defaultPingFailsOffline() { assertFalse(NetworkUtils.isAvailableByPing) }

    /** 域名和探测地址都不可达时综合可用性为假。 */
    @Test
    fun defaultAvailabilityFailsOffline() { assertFalse(NetworkUtils.isAvailable) }

    /** 未连接无线网络时可用性短路，不请求公网。 */
    @Test
    fun wifiAvailabilityFailsOffline() { assertFalse(NetworkUtils.isWifiAvailable) }

    /** 指定回环地址不依赖外网或第三方服务。 */
    @Test
    fun explicitLoopbackPingSucceeds() { assertTrue(NetworkUtils.isAvailableByPing("127.0.0.1")) }

    /** 综合异步探测仍应交付明确失败结果。 */
    @Test
    fun defaultAsyncAvailabilityDeliversFalse() {
        assertOfflineCallback { NetworkUtils.isAvailableAsync(it) }
    }

    /** 无返回任务的默认探测重载也必须交付结果并释放本用例任务。 */
    @Test
    fun defaultAsyncPingDeliversFalse() {
        assertOfflineCallback { NetworkUtils.isAvailableByPingAsync(it) }
    }

    /** 无返回任务的默认域名重载也必须交付失败结果。 */
    @Test
    fun defaultAsyncDnsDeliversFalse() {
        assertOfflineCallback { NetworkUtils.isAvailableByDnsAsync(it) }
    }

    /** 异步无线网络检测应走未连接的短路分支。 */
    @Test
    fun asyncWifiAvailabilityDeliversFalse() {
        assertOfflineCallback { NetworkUtils.isWifiAvailableAsync(it) }
    }

    /** 指定回环地址的重载应在截止时间内交付成功。 */
    @Test
    fun asyncExplicitLoopbackPingDeliversTrue() {
        assertCallback(true) { NetworkUtils.isAvailableByPingAsync("127.0.0.1", it) }
    }

    private fun assertOfflineCallback(start: (DawnBridge.Consumer<Boolean>) -> Unit) {
        assertCallback(false, start)
    }

    private fun assertCallback(expected: Boolean, start: (DawnBridge.Consumer<Boolean>) -> Unit) {
        val original = ThreadUtils.globalDeliver
        val before = ThreadUtils.TASK_POOL_MAP.keys.toSet()
        val result = AtomicReference<Boolean>()
        val delivered = CountDownLatch(1)
        try {
            ThreadUtils.setDeliver(Executor { it.run() })
            start(object : DawnBridge.Consumer<Boolean> {
                override fun accept(t: Boolean) { result.set(t); delivered.countDown() }
            })

            assertTrue("异步探测必须交付结果，不能把无回调视为正确", delivered.await(5, TimeUnit.SECONDS))
            assertEquals(expected, result.get())
        } finally {
            val owned = ThreadUtils.TASK_POOL_MAP.keys.filter { it !in before }
            val pools = owned.mapNotNull { ThreadUtils.TASK_POOL_MAP[it] }.toSet()
            owned.forEach { it.cancel(false) }
            pools.forEach { it.shutdownNow(); assertTrue(it.awaitTermination(2, TimeUnit.SECONDS)) }
            ThreadUtils.setDeliver(original)
        }
    }
}
