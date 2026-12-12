/**
 * @projectName com.lzq.dusk.navigation
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12
 * @version 2.3.0
 * @description: H5 目的地拦截状态随策略变化测试
 *
 * 白名单在运行期更新时，目的地必须重新判定：拒绝→允许要真正创建 WebView 并加载，
 * 允许→拒绝要卸载 WebView 并上报拒绝事件，不能停在旧状态。
 */
package com.lzq.dusk.navigation

import android.app.Application
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.navigation3.runtime.NavBackStack
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.navigation.config.DuskNavigationOptions
import com.lzq.dusk.navigation.config.DuskNavigationRuntime
import com.lzq.dusk.navigation.controller.DuskNavController
import com.lzq.dusk.navigation.controller.DuskNavEvent
import com.lzq.dusk.navigation.h5.DuskH5Destination
import com.lzq.dusk.navigation.h5.DuskH5Route
import com.lzq.dusk.webview.core.DuskWebViewRuntime
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DuskH5DestinationPolicyTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var application: Application
    private val events = mutableListOf<DuskNavEvent>()
    private val url = "https://example.com/page"

    @Before
    fun setUp() {
        application = ApplicationProvider.getApplicationContext()
        DuskNavigationRuntime.reset()
        DuskWebViewRuntime.reset()
        events.clear()
    }

    @After
    fun tearDown() {
        DuskNavigationRuntime.reset()
        DuskWebViewRuntime.reset()
    }

    @Test
    fun rejectedUrlAppearsWhenPolicyAllowsIt() {
        // 空白名单表示不限制主机，必须用非空白名单把 example.com 排除在外才算拒绝。
        installWhitelist(setOf("other.com"))
        setContent()
        assertEquals("拒绝时不得创建 WebView", 0, DuskWebViewRuntime.kernelInitializations)
        assertTrue("拒绝必须上报事件", events.any { it is DuskNavEvent.H5UrlRejected })

        installWhitelist(setOf("example.com"))
        compose.waitUntil(timeoutMillis = 5_000) { DuskWebViewRuntime.kernelInitializations == 1 }

        assertEquals("策略放行后必须真正创建并加载 WebView", 1, DuskWebViewRuntime.kernelInitializations)
        assertEquals("放行后不得继续渲染占位页", 1, webViewCount())
    }

    @Test
    fun allowedUrlIsUnloadedWhenPolicyTightens() {
        installWhitelist(setOf("example.com"))
        setContent()
        assertEquals("允许时创建 WebView", 1, DuskWebViewRuntime.kernelInitializations)
        assertEquals(1, webViewCount())

        // 收紧到不含 example.com 的白名单；空白名单等于不限制，不能用来模拟拒绝。
        installWhitelist(setOf("other.com"))
        compose.waitUntil(timeoutMillis = 5_000) { webViewCount() == 0 }

        assertEquals("策略收紧后 WebView 必须离开组合", 0, webViewCount())
        assertEquals(
            "策略收紧必须上报一次拒绝事件",
            1,
            events.count { it is DuskNavEvent.H5UrlRejected },
        )
    }

    private fun setContent() {
        val controller = DuskNavController(NavBackStack(DuskH5Route(url)))
        compose.setContent {
            DuskH5Destination(route = DuskH5Route(url), controller = controller)
        }
        compose.waitForIdle()
    }

    private fun installWhitelist(hosts: Set<String>) {
        DuskNavigationRuntime.install(
            DuskNavigationOptions(
                onEvent = { events += it },
                h5Whitelist = hosts,
            ),
            application,
        )
        // install 会把状态重置为默认值；刷新一次让状态流带上非零时间戳，
        // 这样后续 install 重置状态时一定能触发目的地重组。
        runBlocking { DuskNavigationRuntime.refreshAwait() }
    }

    /** 统计当前窗口里真实挂载的 WebView 数量。 */
    private fun webViewCount(): Int {
        var count = 0
        fun walk(view: View) {
            if (view is WebView) count++
            if (view is ViewGroup) {
                for (index in 0 until view.childCount) walk(view.getChildAt(index))
            }
        }
        walk(compose.activity.window.decorView)
        return count
    }
}
