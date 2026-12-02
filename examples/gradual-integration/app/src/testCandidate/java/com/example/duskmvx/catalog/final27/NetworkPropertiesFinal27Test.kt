package com.example.duskmvx.catalog.final27

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.provider.Settings
import android.telephony.TelephonyManager
import com.lzq.dawn.DawnBridge
import com.lzq.dawn.util.network.NetworkType
import com.lzq.dawn.util.network.NetworkUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * @projectName DuskMVX
 * @author DuskMVX 示例
 * @date 2026-12-01T22:20:00+08:00
 * @version 1.0.0
 * @description NetworkUtils 连接/传输类型/代理/VPN/WiFi/移动网络/运营商/网络类型/IP 属性与无线设置入口的外部消费者示例。
 *
 * 前置条件：消费者声明 ACCESS_NETWORK_STATE、ACCESS_WIFI_STATE；Robolectric API 28 影子服务提供平台状态。
 * 限制：ICMP/异步探测依赖真实外网与线程调度，不在本类断言；IPv4 只校验格式。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class NetworkPropertiesFinal27Test {
    private val app: Application get() = RuntimeEnvironment.getApplication()
    private val connectivity: ConnectivityManager get() = app.getSystemService(ConnectivityManager::class.java)
    private val wifi: WifiManager get() = app.getSystemService(WifiManager::class.java)

    @Before fun initializeBridge() = DawnBridge.init(app, true)

    /** 当前活动网络是否声明了指定传输类型。 */
    private fun hasTransport(transport: Int): Boolean {
        val network = connectivity.activeNetwork ?: return false
        return connectivity.getNetworkCapabilities(network)?.hasTransport(transport) == true
    }

    private val ipv4 = Regex("\\d{1,3}(?:\\.\\d{1,3}){3}")

    @Test fun connectedFlagMatchesActiveNetwork() {
        assertEquals(connectivity.activeNetwork != null, NetworkUtils.isConnected)
    }

    @Test fun wifiConnectedMatchesWifiTransport() {
        assertEquals(hasTransport(NetworkCapabilities.TRANSPORT_WIFI), NetworkUtils.isWifiConnected)
    }

    @Test fun mobileDataMatchesCellularTransport() {
        assertEquals(hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR), NetworkUtils.isMobileData)
    }

    @Test fun vpnFlagMatchesAnyVpnTransport() {
        val expected = connectivity.allNetworks.any {
            connectivity.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
        }
        assertEquals(expected, NetworkUtils.isUsingVPN)
    }

    @Test fun proxyFlagMatchesSystemProperties() {
        val expected = System.getProperty("http.proxyHost") != null && System.getProperty("http.proxyPort") != null
        assertEquals(expected, NetworkUtils.isBehindProxy)
    }

    @Test fun wifiEnabledMatchesPlatformManager() {
        assertEquals(wifi.isWifiEnabled, NetworkUtils.wifiEnabled)
    }

    @Test fun mobileDataEnabledMatchesTelephonyManager() {
        val telephony = app.getSystemService(TelephonyManager::class.java)
        assertEquals(telephony.isDataEnabled, NetworkUtils.mobileDataEnabled)
    }

    @Test fun networkOperatorNameMatchesTelephonyManager() {
        val telephony = app.getSystemService(TelephonyManager::class.java)
        assertEquals(telephony.networkOperatorName, NetworkUtils.networkOperatorName)
    }

    @Test fun networkTypeFollowsAvailability() {
        val info = connectivity.activeNetworkInfo
        if (info == null || !info.isAvailable) {
            assertEquals(NetworkType.NETWORK_NO, NetworkUtils.networkType)
        } else {
            assertTrue(NetworkUtils.networkType != NetworkType.NETWORK_NO)
        }
    }

    @Test fun wifiAddressesFormatDhcpInfoInLegacyByteOrder() {
        val dhcp = android.net.DhcpInfo()
        dhcp.ipAddress = 0x0100007F
        dhcp.gateway = 0x0101A8C0
        dhcp.netmask = 0x00FFFFFF
        dhcp.serverAddress = 0x0201A8C0
        shadowOf(wifi).setDhcpInfo(dhcp)
        assertEquals("127.0.0.1", NetworkUtils.ipAddressByWifi)
        assertEquals("192.168.1.1", NetworkUtils.gatewayByWifi)
        assertEquals("255.255.255.0", NetworkUtils.netMaskByWifi)
        assertEquals("192.168.1.2", NetworkUtils.serverAddressByWifi)
    }

    @Test fun broadcastAddressIsNullOrIpv4() {
        val actual = NetworkUtils.broadcastIpAddress
        assertTrue(actual == null || actual.matches(ipv4))
    }

    @Test fun ssidMatchesConnectionInfoWithoutQuotes() {
        val raw = wifi.connectionInfo?.ssid ?: ""
        val expected = if (raw.length > 2 && raw.startsWith("\"") && raw.endsWith("\"")) raw.substring(1, raw.length - 1) else raw
        assertEquals(expected, NetworkUtils.sSID)
    }

    @Test fun scanResultPresenceFollowsWifiAndLocationPermission() {
        val granted = app.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val expectedPresent = !wifi.isWifiEnabled || granted
        assertEquals(expectedPresent, NetworkUtils.wifiScanResult != null)
    }

    @Test fun openWirelessSettingsStartsPlatformSettings() {
        NetworkUtils.openWirelessSettings()
        val started: Intent = shadowOf(app).nextStartedActivity
        assertEquals(Settings.ACTION_WIRELESS_SETTINGS, started.action)
    }
}
