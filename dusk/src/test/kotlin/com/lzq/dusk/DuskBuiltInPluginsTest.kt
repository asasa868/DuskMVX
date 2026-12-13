/**
 * @projectName com.lzq.dusk
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 03:36
 * @version 2.0.0
 * @description: 根包内置插件装配测试
 *
 * 验证 `Network` / `Storage` / `WebView` / `Work` / `Navigation` / `Auth` / `Media` / `Camera` 八个能力插件随默认全装登记，
 * 安装阶段只冻结配置且冷启动零客户端、零磁盘、零内核触碰。
 */
package com.lzq.dusk

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.auth.credential.DuskAuthRuntime
import com.lzq.dusk.camera.plugin.DuskCameraRuntime
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.plugin.BuiltInPluginIds
import com.lzq.dusk.core.plugin.PluginInstallState
import com.lzq.dusk.core.plugin.PluginSource
import com.lzq.dusk.core.plugin.builtin.CorePlugin
import com.lzq.dusk.media.config.DuskMediaRuntime
import com.lzq.dusk.navigation.config.DuskNavigationRuntime
import com.lzq.dusk.network.http.DuskNetworkRuntime
import com.lzq.dusk.network.http.NetworkPlugin
import com.lzq.dusk.storage.plugin.DuskStorageRuntime
import com.lzq.dusk.storage.plugin.StoragePlugin
import com.lzq.dusk.webview.core.DuskWebViewRuntime
import com.lzq.dusk.webview.core.WebViewPlugin
import com.lzq.dusk.work.runtime.DuskWorkRuntime
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DuskBuiltInPluginsTest {
    private lateinit var application: Application

    @Before
    fun setUp() {
        DuskContainer.reset()
        DuskNetworkRuntime.reset()
        DuskStorageRuntime.reset()
        DuskWebViewRuntime.reset()
        DuskWorkRuntime.reset()
        DuskNavigationRuntime.reset()
        DuskAuthRuntime.reset()
        DuskMediaRuntime.reset()
        DuskCameraRuntime.reset()
        application = ApplicationProvider.getApplicationContext()
    }

    @After
    fun tearDown() {
        DuskContainer.reset()
        DuskNetworkRuntime.reset()
        DuskStorageRuntime.reset()
        DuskWebViewRuntime.reset()
        DuskWorkRuntime.reset()
        DuskNavigationRuntime.reset()
        DuskAuthRuntime.reset()
        DuskMediaRuntime.reset()
        DuskCameraRuntime.reset()
    }

    @Test
    fun zeroConfigInitializationInstallsAllElevenCapabilityPlugins() {
        val snapshot = DuskMVX.initialize(application)

        listOf(
            BuiltInPluginIds.NETWORK,
            BuiltInPluginIds.STORAGE,
            BuiltInPluginIds.WEBVIEW,
            BuiltInPluginIds.WORK,
            BuiltInPluginIds.NAVIGATION,
            BuiltInPluginIds.AUTH,
            BuiltInPluginIds.MEDIA,
            BuiltInPluginIds.CAMERA,
            BuiltInPluginIds.DEBUG,
        ).forEach { id ->
            val plugin = snapshot.plugins.getValue(id)
            assertEquals(PluginSource.DEFAULT, plugin.source)
            assertEquals(PluginInstallState.INSTALLED, plugin.state)
        }
        assertEquals(12, snapshot.plugins.values.count { it.state == PluginInstallState.INSTALLED })

        assertTrue(DuskNetworkRuntime.isInstalled)
        assertTrue(DuskStorageRuntime.isInstalled)
        assertTrue(DuskWebViewRuntime.isInstalled)
        assertTrue(DuskWorkRuntime.isInstalled)
        assertTrue(DuskNavigationRuntime.isInstalled)
        assertTrue(DuskAuthRuntime.isInstalled)
        assertTrue(DuskMediaRuntime.isInstalled)
        assertTrue(DuskCameraRuntime.isInstalled)

        assertEquals(0, DuskNetworkRuntime.clientInitializations)
        assertEquals(0, DuskStorageRuntime.storeCreations)
        assertEquals(0, DuskWebViewRuntime.kernelInitializations)
        assertEquals("安装后台能力插件不得创建 WorkManager", 0, DuskWorkRuntime.workManagerCreations)
        assertEquals("安装媒体插件不得创建播放缓存", 0, DuskMediaRuntime.cacheCreations)
        assertEquals("安装相机插件不得创建相机实例", 0, DuskCameraRuntime.cameraCreations)
    }

    @Test
    fun hostCanOverrideNetworkConfiguration() {
        val snapshot = DuskMVX.initialize(application) {
            install(NetworkPlugin) { baseUrl = "https://api.example.com" }
        }

        assertEquals(PluginSource.HOST_OVERRIDE, snapshot.plugins.getValue(BuiltInPluginIds.NETWORK).source)
        assertEquals("https://api.example.com", DuskNetworkRuntime.network().configuration.baseUrl)
        assertEquals(0, DuskNetworkRuntime.clientInitializations)
        DuskNetworkRuntime.network().client
        assertEquals(1, DuskNetworkRuntime.clientInitializations)
    }

    @Test
    fun hostCanDisableCapabilityPlugin() {
        val snapshot = DuskMVX.initialize(application) { disable(WebViewPlugin) }

        assertEquals(PluginInstallState.DISABLED, snapshot.plugins.getValue(BuiltInPluginIds.WEBVIEW).state)
        assertFalse(DuskWebViewRuntime.isInstalled)
        assertTrue(DuskNetworkRuntime.isInstalled)
    }

    @Test
    fun manualModeInstallsOnlyExplicitPlugins() {
        val snapshot = DuskMVX.initialize(application) {
            autoInstallDefaults = false
            install(CorePlugin)
            install(StoragePlugin)
        }

        assertEquals(listOf(BuiltInPluginIds.CORE, BuiltInPluginIds.STORAGE), snapshot.plugins.keys.toList())
        assertEquals(PluginSource.HOST_CUSTOM, snapshot.plugins.getValue(BuiltInPluginIds.STORAGE).source)
        assertTrue(DuskStorageRuntime.isInstalled)
        assertFalse(DuskNetworkRuntime.isInstalled)
    }

    @Test
    fun registrationSurvivesContainerResetAndReinitialization() {
        DuskMVX.initialize(application)
        DuskContainer.reset()
        DuskNetworkRuntime.reset()
        DuskStorageRuntime.reset()
        DuskWebViewRuntime.reset()
        DuskWorkRuntime.reset()

        val snapshot = DuskMVX.initialize(application)

        assertEquals(12, snapshot.plugins.values.count { it.state == PluginInstallState.INSTALLED })
    }
}
