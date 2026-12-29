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
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.navigation3.runtime.NavBackStack
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.i18n.DuskErrorKey
import com.lzq.dusk.core.i18n.DuskErrorText
import com.lzq.dusk.navigation.config.DuskNavigationOptions
import com.lzq.dusk.navigation.config.DuskNavigationRuntime
import com.lzq.dusk.navigation.controller.DuskNavController
import com.lzq.dusk.navigation.controller.DuskNavEvent
import com.lzq.dusk.navigation.h5.DuskH5Destination
import com.lzq.dusk.navigation.h5.DUSK_H5_RECOVERY_EXHAUSTED_KEY
import com.lzq.dusk.navigation.h5.DuskH5PageFailure
import com.lzq.dusk.navigation.h5.DuskH5Route
import com.lzq.dusk.navigation.h5.H5_MESSAGE_NAVIGATE
import com.lzq.dusk.navigation.h5.classifyDuskH5PageFailure
import com.lzq.dusk.webview.bridge.DuskJsMessage
import com.lzq.dusk.webview.core.DuskTokenJsInterface
import com.lzq.dusk.webview.core.DuskWebViewRuntime
import com.lzq.dusk.webview.core.DuskWebViews
import kotlinx.serialization.json.Json
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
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
        DuskContainer.reset()
        application = ApplicationProvider.getApplicationContext()
        DuskNavigationRuntime.reset()
        DuskWebViewRuntime.reset()
        events.clear()
    }

    @After
    fun tearDown() {
        DuskContainer.reset()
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


    @Test
    fun policyChangeUpdatesSubsequentNavigationAndBridgeOrigins() {
        installWhitelist(setOf("example.com"))
        setContent()
        assertEquals(1, DuskWebViewRuntime.kernelInitializations)
        assertEquals(1, webViewCount())

        // 放宽白名单：桥与新 WebView 一并更新，新来源可以发送协议消息。
        // install 会触发两次状态发射（重置 + 刷新时间戳），以组合空闲为准而不是内核计数。
        installWhitelist(setOf("example.com", "second.example.com"))
        compose.waitForIdle()
        assertTrue("放宽策略必须重建 WebView 以更换桥", DuskWebViewRuntime.kernelInitializations > 1)
        val widened = singleWebView()
        val interfaceOfWidened = shadowOf(widened).getJavascriptInterface(DuskWebViews.JS_INTERFACE_NAME) as DuskTokenJsInterface
        widened.webViewClient.onPageStarted(widened, "https://second.example.com/page", null)
        interfaceOfWidened.postMessage(
            interfaceOfWidened.token,
            Json.encodeToString(
                DuskJsMessage.serializer(),
                DuskJsMessage(H5_MESSAGE_NAVIGATE, """{"page":"missing"}"""),
            ),
        )
        widened.webViewClient.onPageFinished(widened, "https://second.example.com/page")
        assertTrue(
            "放宽后的来源必须进入新桥处理器",
            events.any { it is DuskNavEvent.H5MessageIgnored && it.type == H5_MESSAGE_NAVIGATE },
        )
        // 让页面回到下一版白名单仍允许的地址，才谈得上收紧后的「后续」站内跳转。
        widened.webViewClient.onPageStarted(widened, url, null)
        widened.webViewClient.onPageFinished(widened, url)

        // 收紧白名单后，已存在页面的后续站内跳转必须按新策略拦截并卸载 WebView。
        val createdBeforeTighten = DuskWebViewRuntime.kernelInitializations
        installWhitelist(setOf("example.com"))
        compose.waitForIdle()
        assertTrue("收紧策略必须重建 WebView 以更换桥", DuskWebViewRuntime.kernelInitializations > createdBeforeTighten)
        val tightened = singleWebView()
        tightened.webViewClient.onPageStarted(tightened, "https://second.example.com/again", null)
        // 以组合空闲为准：拦截状态由 WebViewClient 回调写入，下一次重组才会卸载视图。
        compose.waitForIdle()
        assertEquals(
            "收紧后的站内跳转必须按回调给出的真实地址拒绝",
            1,
            events.count { it is DuskNavEvent.H5UrlRejected && it.url == "https://second.example.com/again" },
        )
        compose.waitForIdle()
        assertEquals("收紧后的拒绝必须卸载 WebView", 0, webViewCount())
    }

    @Test
    fun policyTighteningUnloadsDisallowedCurrentPage() {
        installWhitelist(setOf("example.com", "second.example.com"))
        setContent()
        val web = singleWebView()
        // 站内跳转不改变 route.url，当前页地址只能来自 WebViewClient 回调。
        web.webViewClient.onPageStarted(web, "https://second.example.com/page", null)
        web.webViewClient.onPageFinished(web, "https://second.example.com/page")
        compose.waitForIdle()

        installWhitelist(setOf("example.com"))
        compose.waitForIdle()

        assertEquals("当前页不再被允许时必须卸载 WebView", 0, webViewCount())
        assertEquals(
            "策略收紧必须按回调记录的当前地址上报拒绝",
            1,
            events.count { it is DuskNavEvent.H5UrlRejected && it.url == "https://second.example.com/page" },
        )
    }

    @Test
    fun sameWhitelistRefreshKeepsPageWithoutRebuild() {
        installWhitelist(setOf("example.com"))
        setContent()
        val web = singleWebView()
        val created = DuskWebViewRuntime.kernelInitializations

        // install 会产生新的策略对象与事件回调，但白名单内容不变。
        installWhitelist(setOf("example.com"))

        assertSame("白名单内容未变时不得重建 WebView，页面不应被打断", web, singleWebView())
        assertEquals(created, DuskWebViewRuntime.kernelInitializations)
    }

    @Test
    fun sameWhitelistRefreshDoesNotRedispatchRejection() {
        installWhitelist(setOf("other.com"))
        setContent()

        assertEquals(1, events.count { it is DuskNavEvent.H5UrlRejected })

        installWhitelist(setOf("other.com"))

        assertEquals("同一地址在配置刷新后不得重复上报拒绝", 1, events.count { it is DuskNavEvent.H5UrlRejected })
        assertEquals("仍被拒绝的地址不得重新创建 WebView", 0, webViewCount())
    }

    @Test
    fun rendererRecoveryLimitShowsFailurePlaceholder() {
        installWhitelist(setOf("example.com"))
        setContent()
        val first = singleWebView()

        first.webViewClient.onRenderProcessGone(first, null)
        compose.waitForIdle()

        val second = singleWebView()
        assertEquals("首次崩溃必须重建一次", 2, DuskWebViewRuntime.kernelInitializations)
        second.webViewClient.onRenderProcessGone(second, null)
        compose.waitForIdle()

        assertEquals("恢复次数用尽后不得再次创建 WebView", 2, DuskWebViewRuntime.kernelInitializations)
        assertEquals("恢复次数用尽后必须卸载已销毁的 WebView", 0, webViewCount())
        compose.onNodeWithText(
            DuskErrorText.resolve(
                application,
                DuskErrorKey("dusk_error_webview_recovery_exhausted"),
            ),
        ).assertIsDisplayed()
    }

    @Test
    fun pageFailureClassifierRecognizesStableKeyAcrossLocales() {
        DuskContainer.current().application = application
        assertEquals(
            DuskH5PageFailure.RecoveryExhausted,
            classifyDuskH5PageFailure(DUSK_H5_RECOVERY_EXHAUSTED_KEY),
        )
        DuskContainer.current().appearanceController.setAppLocales(listOf("zh-CN"))
        assertEquals(
            DuskH5PageFailure.RecoveryExhausted,
            classifyDuskH5PageFailure(
                DuskErrorText.resolveKey(DUSK_H5_RECOVERY_EXHAUSTED_KEY),
            ),
        )
        DuskContainer.current().appearanceController.setAppLocales(listOf("en"))
        assertEquals(
            DuskH5PageFailure.RecoveryExhausted,
            classifyDuskH5PageFailure(
                DuskErrorText.resolveKey(DUSK_H5_RECOVERY_EXHAUSTED_KEY),
            ),
        )
        assertTrue(
            classifyDuskH5PageFailure("other page error") is DuskH5PageFailure.Message,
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
    private fun webViewCount(): Int = webViews().size

    private fun singleWebView(): WebView = webViews().single()

    private fun webViews(): List<WebView> {
        val result = mutableListOf<WebView>()
        fun walk(view: View) {
            if (view is WebView) result += view
            if (view is ViewGroup) {
                for (index in 0 until view.childCount) walk(view.getChildAt(index))
            }
        }
        walk(compose.activity.window.decorView)
        return result
    }
}
