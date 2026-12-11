/**
 * @projectName com.lzq.dusk.network
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 21:25
 * @version 2.0.0
 * @description: 网络内置插件冷启动与配置冻结测试
 *
 * 断言默认安装只冻结配置、零 OkHttpClient 实例化；首次取用才创建一次并复用宿主客户端工厂。
 */
package com.lzq.dusk.network.http

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.plugin.DuskPluginContext
import com.lzq.dusk.core.plugin.PluginSource
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
class NetworkPluginTest {
    private lateinit var application: Application

    @Before
    fun setUp() {
        DuskContainer.reset()
        DuskNetworkRuntime.reset()
        application = ApplicationProvider.getApplicationContext()
    }

    @After
    fun tearDown() {
        DuskNetworkRuntime.reset()
        DuskContainer.reset()
    }

    private fun context(): DuskPluginContext = object : DuskPluginContext {
        override val application: Application = this@NetworkPluginTest.application
        override val container: DuskContainer = DuskContainer.current()
        override val source: PluginSource = PluginSource.DEFAULT
        override val isMainProcess: Boolean = true
        override fun onRollback(action: () -> Unit) = Unit
    }

    @Test
    fun installFreezesConfigurationWithoutCreatingClient() {
        val providerCalls = AtomicInteger()
        val config = NetworkPlugin.createConfig().apply {
            baseUrl = "https://example.com"
            clientProvider = {
                providerCalls.incrementAndGet()
                OkHttpClient()
            }
        }

        NetworkPlugin.install(context(), config)

        assertTrue(DuskNetworkRuntime.isInstalled)
        assertEquals(0, providerCalls.get())
        assertEquals(0, DuskNetworkRuntime.clientInitializations)
    }

    @Test
    fun hostClientIsCreatedOnceOnFirstUseAndReused() {
        val providerCalls = AtomicInteger()
        val hostClient = OkHttpClient()
        val config = NetworkPlugin.createConfig().apply {
            clientProvider = {
                providerCalls.incrementAndGet()
                hostClient
            }
        }
        NetworkPlugin.install(context(), config)

        assertSame(hostClient, DuskNetworkRuntime.network().client)
        assertSame(hostClient, DuskNetworkRuntime.network().client)

        assertEquals(1, providerCalls.get())
        assertEquals(1, DuskNetworkRuntime.clientInitializations)
    }

    @Test
    fun configurationIsSnapshotAtInstallTime() {
        val config = NetworkPlugin.createConfig().apply { baseUrl = "https://first.example.com" }
        NetworkPlugin.install(context(), config)

        config.baseUrl = "https://second.example.com"

        assertEquals("https://first.example.com", DuskNetworkRuntime.network().configuration.baseUrl)
    }

    @Test
    fun rollbackClearsRuntimeRegistration() {
        var rollback: (() -> Unit)? = null
        val installing = object : DuskPluginContext {
            override val application: Application = this@NetworkPluginTest.application
            override val container: DuskContainer = DuskContainer.current()
            override val source: PluginSource = PluginSource.DEFAULT
            override val isMainProcess: Boolean = true
            override fun onRollback(action: () -> Unit) {
                rollback = action
            }
        }

        NetworkPlugin.install(installing, NetworkPlugin.createConfig())
        assertTrue(DuskNetworkRuntime.isInstalled)

        rollback!!.invoke()

        assertFalse(DuskNetworkRuntime.isInstalled)
    }
}
