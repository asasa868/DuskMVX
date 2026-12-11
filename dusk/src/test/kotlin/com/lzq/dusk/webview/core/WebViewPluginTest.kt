/**
 * @projectName com.lzq.dusk.webview
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 02:22
 * @version 2.0.0
 * @description: WebView 内置插件冷启动与 Custom Tabs 测试
 *
 * 断言默认安装零内核初始化、配置冻结与回滚，并验证 Custom Tabs 只打开白名单地址。
 */
package com.lzq.dusk.webview.core

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.plugin.DuskPluginContext
import com.lzq.dusk.core.plugin.PluginSource
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import com.lzq.dusk.webview.tabs.DuskCustomTabs

@RunWith(RobolectricTestRunner::class)
class WebViewPluginTest {
    private lateinit var application: Application

    @Before
    fun setUp() {
        DuskContainer.reset()
        DuskWebViewRuntime.reset()
        application = ApplicationProvider.getApplicationContext()
    }

    @After
    fun tearDown() {
        DuskWebViewRuntime.reset()
        DuskContainer.reset()
    }

    private fun context(): DuskPluginContext = object : DuskPluginContext {
        override val application: Application = this@WebViewPluginTest.application
        override val container: DuskContainer = DuskContainer.current()
        override val source: PluginSource = PluginSource.DEFAULT
        override val isMainProcess: Boolean = true
        override fun onRollback(action: () -> Unit) = Unit
    }

    @Test
    fun installFreezesPolicyWithoutTouchingChromium() {
        val config = WebViewPlugin.createConfig().apply {
            timeoutSeconds = 12L
            allowedSchemes = mutableSetOf("https")
            dataDirectorySuffix = "dusk_web"
        }

        WebViewPlugin.install(context(), config)

        assertTrue(DuskWebViewRuntime.isInstalled)
        assertEquals(0, DuskWebViewRuntime.kernelInitializations)
        assertEquals(12L, DuskWebViewRuntime.policy().timeoutSeconds)
        assertEquals(setOf("https"), DuskWebViewRuntime.policy().allowedSchemes)
        assertEquals("dusk_web", DuskWebViewRuntime.policy().dataDirectorySuffix)
    }

    @Test
    fun configurationIsSnapshotAtInstallTime() {
        val config = WebViewPlugin.createConfig().apply { timeoutSeconds = 20L }
        WebViewPlugin.install(context(), config)

        config.timeoutSeconds = 99L

        assertEquals(20L, DuskWebViewRuntime.policy().timeoutSeconds)
    }

    @Test
    fun rollbackRestoresDefaultPolicy() {
        var rollback: (() -> Unit)? = null
        val installing = object : DuskPluginContext {
            override val application: Application = this@WebViewPluginTest.application
            override val container: DuskContainer = DuskContainer.current()
            override val source: PluginSource = PluginSource.DEFAULT
            override val isMainProcess: Boolean = true
            override fun onRollback(action: () -> Unit) {
                rollback = action
            }
        }

        WebViewPlugin.install(installing, WebViewPlugin.createConfig().apply { timeoutSeconds = 5L })
        rollback!!.invoke()

        assertFalse(DuskWebViewRuntime.isInstalled)
        assertEquals(20L, DuskWebViewRuntime.policy().timeoutSeconds)
    }

    @Test
    fun customTabsOpensOnlyWhitelistedAddresses() {
        assertTrue(DuskCustomTabs.open(application, Uri.parse("https://example.com/article"), DuskWebViewPolicy()))
        val started = shadowOf(application).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, started.action)
        assertEquals(Uri.parse("https://example.com/article"), started.data)

        assertFalse(DuskCustomTabs.open(application, Uri.parse("javascript:alert(1)"), DuskWebViewPolicy()))
        assertNull(shadowOf(application).nextStartedActivity)
    }
}
