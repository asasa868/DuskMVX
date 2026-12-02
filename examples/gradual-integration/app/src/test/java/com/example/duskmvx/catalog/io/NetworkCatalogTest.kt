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
class NetworkCatalogTest : IoCatalogTestBase() {
    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun networkGenerationUsesPublicProperty() {
        val manager = app.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val cases = listOf(
            TelephonyManager.NETWORK_TYPE_GPRS to NetworkType.NETWORK_2G,
            TelephonyManager.NETWORK_TYPE_UMTS to NetworkType.NETWORK_3G,
            TelephonyManager.NETWORK_TYPE_LTE to NetworkType.NETWORK_4G,
            TelephonyManager.NETWORK_TYPE_NR to NetworkType.NETWORK_5G,
            TelephonyManager.NETWORK_TYPE_UNKNOWN to NetworkType.NETWORK_UNKNOWN,
        )
        for ((subtype, expected) in cases) {
            shadowOf(manager).setActiveNetworkInfo(ShadowNetworkInfo.newInstance(
                NetworkInfo.DetailedState.CONNECTED, ConnectivityManager.TYPE_MOBILE, subtype, true, true))
            assertEquals(expected, NetworkUtils.networkType)
            assertEquals(subtype == TelephonyManager.NETWORK_TYPE_LTE, NetworkUtils.is4G())
            assertFalse(NetworkUtils.is5G())
        }
        shadowOf(manager).setActiveNetworkInfo(null)
        assertEquals(NetworkType.NETWORK_NO, NetworkUtils.networkType)
        assertFalse(NetworkUtils.is4G())
        assertFalse(NetworkUtils.is5G())
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun transportAndInternetAreIndependent() {
        val manager = app.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        shadowOf(manager).setActiveNetworkInfo(ShadowNetworkInfo.newInstance(
            NetworkInfo.DetailedState.CONNECTED, ConnectivityManager.TYPE_WIFI, 0, true, true))
        val network = manager.activeNetwork!!
        val capabilities = org.robolectric.shadows.ShadowNetworkCapabilities.newInstance()
        shadowOf(capabilities).addTransportType(android.net.NetworkCapabilities.TRANSPORT_WIFI)
        shadowOf(capabilities).addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
        shadowOf(manager).setNetworkCapabilities(network, capabilities)
        assertTrue(NetworkUtils.isConnected)
        assertTrue(NetworkUtils.isWifiConnected)
        assertFalse(NetworkUtils.isMobileData)
        assertFalse(NetworkUtils.isUsingVPN)
        shadowOf(capabilities).addTransportType(android.net.NetworkCapabilities.TRANSPORT_VPN)
        shadowOf(manager).setNetworkCapabilities(network, capabilities)
        assertTrue(NetworkUtils.isUsingVPN)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun dhcpLittleEndianValuesAndQuotedSsid() {
        val manager = app.getSystemService(Context.WIFI_SERVICE) as WifiManager
        val dhcp = DhcpInfo().apply {
            ipAddress = 0x0201A8C0
            gateway = 0x0101A8C0
            netmask = 0x00FFFFFF
            serverAddress = 0x0301A8C0
        }
        shadowOf(manager).setDhcpInfo(dhcp)
        shadowOf(manager.connectionInfo).setSSID("catalog-wifi")
        assertEquals("\"catalog-wifi\"", manager.connectionInfo.ssid)
        assertEquals("192.168.1.2", NetworkUtils.ipAddressByWifi)
        assertEquals("192.168.1.1", NetworkUtils.gatewayByWifi)
        assertEquals("255.255.255.0", NetworkUtils.netMaskByWifi)
        assertEquals("192.168.1.3", NetworkUtils.serverAddressByWifi)
        assertEquals("catalog-wifi", NetworkUtils.sSID)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun proxyPropertiesAreRestored() {
        val host = System.getProperty("http.proxyHost")
        val port = System.getProperty("http.proxyPort")
        try {
            System.clearProperty("http.proxyHost")
            System.clearProperty("http.proxyPort")
            assertFalse(NetworkUtils.isBehindProxy)
            System.setProperty("http.proxyHost", "127.0.0.1")
            System.setProperty("http.proxyPort", "12345")
            assertTrue(NetworkUtils.isBehindProxy)
        } finally {
            if (host == null) System.clearProperty("http.proxyHost") else System.setProperty("http.proxyHost", host)
            if (port == null) System.clearProperty("http.proxyPort") else System.setProperty("http.proxyPort", port)
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun numericDomainNeverNeedsPublicDns() {
        assertEquals("127.0.0.1", NetworkUtils.getDomainAddress("127.0.0.1"))
        assertTrue(NetworkUtils.isAvailableByDns("127.0.0.1"))
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun permissionBeforeAndroidSeventeenIsNotRequired() {
        assertEquals("android.permission.ACCESS_LOCAL_NETWORK", LocalNetworkPermission.PERMISSION)
        assertFalse(LocalNetworkPermission.isRequired(app))
        assertTrue(LocalNetworkPermission.isGranted(app))
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun networkListenerDeduplicatesAndReleases() {
        val manager = app.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val receiver = NetworkChangedReceiver()
        val connected = mutableListOf<NetworkType?>()
        val disconnected = AtomicInteger()
        val listener = object : OnNetworkStatusChangedListener {
            override fun onConnected(networkType: NetworkType?) { connected.add(networkType) }
            override fun onDisconnected() { disconnected.incrementAndGet() }
        }
        shadowOf(manager).setActiveNetworkInfo(null)
        try {
            receiver.registerListener(listener)
            receiver.registerListener(listener)
            assertTrue(receiver.isRegistered(listener))
            assertEquals(1, shadowOf(manager).networkCallbacks.size)
            shadowOf(manager).setActiveNetworkInfo(ShadowNetworkInfo.newInstance(
                NetworkInfo.DetailedState.CONNECTED, ConnectivityManager.TYPE_WIFI, 0, true, true))
            receiver.onReceive(app, Intent("android.net.conn.CONNECTIVITY_CHANGE"))
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
            assertEquals(listOf(NetworkType.NETWORK_WIFI), connected)
            shadowOf(manager).setActiveNetworkInfo(null)
            receiver.onReceive(app, Intent("android.net.conn.CONNECTIVITY_CHANGE"))
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
            assertEquals(1, disconnected.get())
        } finally {
            receiver.unregisterListener(listener)
        }
        assertFalse(receiver.isRegistered(listener))
        assertEquals(0, shadowOf(manager).networkCallbacks.size)
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun networkFacadeReleasesOwner() {
        val seen = AtomicInteger()
        val listener = object : OnNetworkStatusChangedListener {
            override fun onConnected(networkType: NetworkType?) { seen.incrementAndGet() }
            override fun onDisconnected() { seen.incrementAndGet() }
        }
        try {
            NetworkUtils.registerNetworkStatusChangedListener(listener)
            assertTrue(NetworkUtils.isRegisteredNetworkStatusChangedListener(listener))
            assertTrue(NetworkChangedReceiver.instance.isRegistered(listener))
        } finally {
            NetworkUtils.unregisterNetworkStatusChangedListener(listener)
        }
        assertFalse(NetworkUtils.isRegisteredNetworkStatusChangedListener(listener))
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun wifiScanContainerPreservesPublicResults() {
        val results = WifiScanResults()
        assertEquals(emptyList<ScanResult>(), results.allResults)
        val first = ScanResult()
        val second = ScanResult()
        results.allResults = listOf(first, second)
        assertEquals(2, results.allResults.size)
        assertSame(first, results.allResults[0])
        assertSame(second, results.allResults[1])
        results.allResults = emptyList()
        assertTrue(results.allResults.isEmpty())
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun wifiStateAndScanAreOnlyVirtual() {
        val manager = app.getSystemService(Context.WIFI_SERVICE) as WifiManager
        val before = manager.isWifiEnabled
        try {
            NetworkUtils.wifiEnabled = false
            assertFalse(NetworkUtils.wifiEnabled)
            assertEquals(emptyList<ScanResult>(), NetworkUtils.wifiScanResult!!.allResults)
            NetworkUtils.wifiEnabled = true
            assertTrue(NetworkUtils.wifiEnabled)
            shadowOf(app).denyPermissions(android.Manifest.permission.ACCESS_FINE_LOCATION)
            assertNull(NetworkUtils.wifiScanResult)
            shadowOf(app).grantPermissions(android.Manifest.permission.ACCESS_FINE_LOCATION)
            shadowOf(manager).setScanResults(emptyList())
            assertEquals(emptyList<ScanResult>(), NetworkUtils.wifiScanResult!!.allResults)
        } finally {
            manager.isWifiEnabled = before
        }
    }

    /** 验证公开调用在当前输入下的固定预期。 */
    @Test
    fun wirelessSettingsIntentIsOnlyRecorded() {
        NetworkUtils.openWirelessSettings()
        assertEquals(android.provider.Settings.ACTION_WIRELESS_SETTINGS, shadowOf(app).nextStartedActivity.action)
    }
}
