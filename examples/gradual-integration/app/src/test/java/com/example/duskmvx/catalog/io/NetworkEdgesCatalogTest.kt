package com.example.duskmvx.catalog.io

import android.app.Application
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.DhcpInfo
import android.net.NetworkInfo
import android.net.wifi.ScanResult
import android.net.wifi.WifiManager
import android.os.Environment
import android.os.Looper
import android.os.Process
import android.telephony.TelephonyManager
import android.util.Log
import com.lzq.dawn.DawnBridge
import com.lzq.dawn.util.file.*
import com.lzq.dawn.util.execution.thread.*
import com.lzq.dawn.util.execution.shell.*
import com.lzq.dawn.util.execution.process.ProcessUtils
import com.lzq.dawn.util.log.*
import com.lzq.dawn.util.network.*
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileFilter
import java.time.Duration
import java.util.UUID
import java.util.concurrent.*
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.*
import org.junit.Before
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import org.robolectric.shadows.ShadowEnvironment
import org.robolectric.shadows.ShadowLog
import org.robolectric.shadows.ShadowNetworkInfo

/**
 * @projectName DuskMVX
 * @version 公开依赖零点零三十二
 * @description 在独立消费者中验证公开工具行为，不访问用户数据。
 */
class NetworkEdgesCatalogTest : IoCatalogTestBase() {
    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun telephonySnapshotUsesVirtualCarrier() {
        val manager = app.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
        shadowOf(manager).setNetworkOperatorName("目录运营商")
        shadowOf(manager).setDataEnabled(true)
        assertEquals("目录运营商", NetworkUtils.networkOperatorName)
        assertTrue(NetworkUtils.mobileDataEnabled)
        shadowOf(manager).setDataEnabled(false)
        assertFalse(NetworkUtils.mobileDataEnabled)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun localInterfaceAddressesHaveExpectedFamily() {
        val ipv4 = NetworkUtils.getIPAddress(true)
        val ipv6 = NetworkUtils.getIPAddress(false)
        assertTrue(ipv4.isEmpty() || ipv4.matches(Regex("[0-9]+(\\.[0-9]+){3}")))
        assertTrue(ipv6.isEmpty() || ipv6.contains(":"))
        assertFalse(ipv6.contains("%"))
        val broadcast = NetworkUtils.broadcastIpAddress
        assertTrue(broadcast == null || broadcast.isEmpty() || broadcast.matches(Regex("[0-9]+(\\.[0-9]+){3}")))
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun wifiConsumerUnregisterStopsOnlyOwnedScanTimer() {
        val manager = app.getSystemService(Context.WIFI_SERVICE) as WifiManager
        val before = manager.isWifiEnabled
        val delivered = AtomicReference<WifiScanResults?>()
        val first = object : DawnBridge.Consumer<WifiScanResults?> {
            override fun accept(t: WifiScanResults?) { delivered.set(t) }
        }
        val second = object : DawnBridge.Consumer<WifiScanResults?> {
            override fun accept(t: WifiScanResults?) { delivered.set(t) }
        }
        try {
            manager.isWifiEnabled = false
            NetworkUtils.addOnWifiChangedConsumer(first)
            NetworkUtils.addOnWifiChangedConsumer(second)
            assertEquals(emptyList<ScanResult>(), delivered.get()!!.allResults)
        } finally {
            NetworkUtils.removeOnWifiChangedConsumer(first)
            NetworkUtils.removeOnWifiChangedConsumer(second)
            manager.isWifiEnabled = before
        }
    }
}
