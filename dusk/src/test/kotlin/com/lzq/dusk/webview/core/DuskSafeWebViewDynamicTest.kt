/**
 * @projectName com.lzq.dusk.webview
 * @author Lzq
 * @date : Created by Lzq on 2026/12/24 10:10
 * @version 2.11.0
 * @description: Compose WebView 承载动态更新回归
 *
 * 覆盖运行时策略变化对已有客户端生效、页面回调使用最新闭包，以及桥实例变化后
 * 重建视图并切换到新桥来源规则，避免首次组合闭包陈旧导致白名单失效。
 */
package com.lzq.dusk.webview.core

import android.net.Uri
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import com.lzq.dusk.webview.bridge.DuskJsBridge
import com.lzq.dusk.webview.bridge.DuskJsMessage
import java.io.ByteArrayInputStream
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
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
@Config(sdk = [34], qualifiers = "zh-rCN")
class DuskSafeWebViewDynamicTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun setUp() {
        DuskWebViewRuntime.reset()
    }

    @After
    fun tearDown() {
        DuskWebViewRuntime.reset()
    }

    @Test
    fun policyTighteningAndLeavingCompositionCancelInFlightLoads() {
        val policy = mutableStateOf(DuskWebViewPolicy(timeoutSeconds = 2))
        val visible = mutableStateOf(true)
        val events = mutableListOf<String>()
        val initial = "http://example.com/start"
        compose.setContent {
            if (visible.value) {
                DuskSafeWebView(
                    url = initial,
                    policy = policy.value,
                    onPageStarted = { events += "start" },
                    onPageFinished = { events += "finish" },
                    onPageError = { events += it },
                )
            }
        }
        compose.waitForIdle()
        val web = findWebViews(compose.activity.window.decorView).single()
        val client = web.webViewClient
        client.onPageStarted(web, initial, null)
        compose.runOnIdle { policy.value = DuskWebViewPolicy(setOf("https"), timeoutSeconds = 1) }
        compose.waitForIdle()
        assertEquals(DuskWebViewController.BLANK_PAGE, shadowOf(web).lastLoadedUrl)
        shadowOf(Looper.getMainLooper()).idleFor(2_001, TimeUnit.MILLISECONDS)
        assertEquals(0, shadowOf(web).reloadInvocations)

        val next = "https://example.com/next"
        client.onPageStarted(web, next, null)
        shadowOf(Looper.getMainLooper()).idleFor(1_001, TimeUnit.MILLISECONDS)
        assertEquals("新文档应读取最新超时策略", 1, shadowOf(web).reloadInvocations)
        client.onPageStarted(web, next, null)
        compose.runOnIdle { visible.value = false }
        compose.waitForIdle()
        client.onPageFinished(web, next)
        shadowOf(Looper.getMainLooper()).idleFor(1_001, TimeUnit.MILLISECONDS)
        assertTrue(shadowOf(web).wasDestroyCalled())
        assertEquals(1, shadowOf(web).reloadInvocations)
        assertEquals(listOf("start", "start", "start"), events)
    }

    @Test
    fun policyChangeAppliesToExistingWebViewWithoutRebuild() {
        val policyState = mutableStateOf(
            DuskWebViewPolicy(allowedSchemes = setOf("https", "http"), timeoutSeconds = 60L),
        )
        var started = 0
        compose.setContent {
            DuskSafeWebView(
                url = "http://example.com/start",
                policy = policyState.value,
                onPageStarted = { started += 1 },
            )
        }
        compose.waitForIdle()
        val web = findWebViews(compose.activity.window.decorView).single()
        assertEquals(1, DuskWebViewRuntime.kernelInitializations)
        assertFalse(
            "初始策略允许 http",
            web.webViewClient.shouldOverrideUrlLoading(web, request("http://example.com/a")),
        )
        // Robolectric 的 loadUrl 不派发页面事件，这里按真实时序补一次主文档开始与完成。
        web.webViewClient.onPageStarted(web, "http://example.com/start", null)
        web.webViewClient.onPageFinished(web, "http://example.com/start")
        assertEquals(1, started)

        compose.runOnIdle {
            policyState.value = DuskWebViewPolicy(allowedSchemes = setOf("https"), timeoutSeconds = 60L)
        }
        compose.waitForIdle()

        val current = findWebViews(compose.activity.window.decorView).single()
        assertSame("策略变化不得重建已有 WebView", web, current)
        assertEquals(1, DuskWebViewRuntime.kernelInitializations)
        assertTrue(
            "收紧后的策略必须对已有客户端生效",
            web.webViewClient.shouldOverrideUrlLoading(web, request("http://example.com/a")),
        )
        assertFalse(
            "新策略允许 https",
            web.webViewClient.shouldOverrideUrlLoading(web, request("https://example.com/a")),
        )
        assertEquals("当前已加载页面不再被允许时必须卸载到空白页", DuskWebViewController.BLANK_PAGE, shadowOf(web).lastLoadedUrl)

        web.webViewClient.onPageStarted(web, "http://example.com/blocked", null)
        assertEquals("被拦截的主文档不得回调宿主", 1, started)
        assertEquals(DuskWebViewController.BLANK_PAGE, shadowOf(web).lastLoadedUrl)
    }

    @Test
    fun consecutiveRenderCrashesStopRebuildingAfterRecoveryLimit() {
        var recovered = 0
        val errors = mutableListOf<String>()
        compose.setContent {
            DuskSafeWebView(
                url = "https://example.com/crash",
                policy = DuskWebViewPolicy(timeoutSeconds = 60L),
                onRenderProcessGone = { recovered += 1 },
                onPageError = { errors += it },
            )
        }
        compose.waitForIdle()
        val first = findWebViews(compose.activity.window.decorView).single()

        first.webViewClient.onRenderProcessGone(first, null)
        compose.waitForIdle()

        val second = findWebViews(compose.activity.window.decorView).single()
        assertNotSame("首次崩溃必须重建一个新的 WebView", first, second)
        assertEquals(2, DuskWebViewRuntime.kernelInitializations)
        assertEquals(1, recovered)

        // 新代际在页面成功加载前再次崩溃：不得继续重建，改为错误回调收口。
        second.webViewClient.onRenderProcessGone(second, null)
        compose.waitForIdle()

        assertEquals("达到恢复上限后不得再次触发重建回调", 1, recovered)
        assertEquals(listOf(DuskWebViews.RECOVERY_EXHAUSTED_MESSAGE), errors)
        assertEquals("连续崩溃的重建次数必须受限", 2, DuskWebViewRuntime.kernelInitializations)
    }

    @Test
    fun pageCallbacksUseLatestClosureAfterRecomposition() {
        val versionState = mutableStateOf(1)
        val events = mutableListOf<String>()
        compose.setContent {
            val version = versionState.value
            DuskSafeWebView(
                url = "https://example.com/start",
                policy = DuskWebViewPolicy(timeoutSeconds = 60L),
                onPageStarted = { events += "started-v$version" },
                onPageFinished = { events += "finished-v$version" },
                onPageError = { message -> events += "error-v$version:$message" },
            )
        }
        compose.waitForIdle()
        val web = findWebViews(compose.activity.window.decorView).single()

        compose.runOnIdle { versionState.value = 2 }
        compose.waitForIdle()

        web.webViewClient.onPageStarted(web, "https://example.com/a", null)
        web.webViewClient.onPageFinished(web, "https://example.com/a")
        web.webViewClient.onReceivedHttpError(
            web,
            request("https://example.com/a"),
            WebResourceResponse("text/html", "utf-8", 500, "error", emptyMap(), ByteArrayInputStream(ByteArray(0))),
        )

        assertEquals(
            listOf("started-v2", "finished-v2", "error-v2:原文服务器返回 500，请重试"),
            events,
        )
    }

    @Test
    fun jsBridgeChangeRebuildsViewAndUsesNewBridge() {
        val oldCalls = mutableListOf<String>()
        val newCalls = mutableListOf<String>()
        val oldBridge = DuskJsBridge(
            allowedOrigins = setOf("https://example.com"),
            handlers = mapOf(
                "ping" to { message: DuskJsMessage ->
                    oldCalls += message.type
                    "old"
                },
            ),
        )
        val newBridge = DuskJsBridge(
            allowedOrigins = setOf("https://new.example.com"),
            handlers = mapOf(
                "ping" to { message: DuskJsMessage ->
                    newCalls += message.type
                    "new"
                },
            ),
        )
        val bridgeState = mutableStateOf(oldBridge)
        compose.setContent {
            DuskSafeWebView(
                url = "https://example.com/start",
                policy = DuskWebViewPolicy(timeoutSeconds = 60L),
                jsBridge = bridgeState.value,
            )
        }
        compose.waitForIdle()
        val first = findWebViews(compose.activity.window.decorView).single()
        val firstInterface = shadowOf(first).getJavascriptInterface(DuskWebViews.JS_INTERFACE_NAME) as DuskTokenJsInterface
        first.webViewClient.onPageStarted(first, "https://example.com/page", null)
        firstInterface.postMessage(firstInterface.token, """{"type":"ping"}""")
        assertEquals(listOf("ping"), oldCalls)
        assertTrue(newCalls.isEmpty())

        compose.runOnIdle { bridgeState.value = newBridge }
        compose.waitForIdle()
        val rebuilt = findWebViews(compose.activity.window.decorView)
        assertEquals(
            "桥实例变化后窗口里应只有一个新 WebView：数量=${rebuilt.size}，是否仍为旧实例=${rebuilt.contains(first)}",
            1,
            rebuilt.size,
        )
        val second = rebuilt.single()
        assertNotSame("桥实例变化必须重建视图以替换来源规则", first, second)

        val secondInterface = shadowOf(second).getJavascriptInterface(DuskWebViews.JS_INTERFACE_NAME) as DuskTokenJsInterface
        second.webViewClient.onPageStarted(second, "https://new.example.com/page", null)
        secondInterface.postMessage(secondInterface.token, """{"type":"ping"}""")

        assertEquals("新桥必须接管消息", listOf("ping"), newCalls)
        assertEquals("旧桥不得继续接收新视图消息", listOf("ping"), oldCalls)
    }

    private fun request(url: String): WebResourceRequest = object : WebResourceRequest {
        override fun getUrl(): Uri = Uri.parse(url)

        override fun isForMainFrame(): Boolean = true

        override fun isRedirect(): Boolean = false

        override fun hasGesture(): Boolean = false

        override fun getMethod(): String = "GET"

        override fun getRequestHeaders(): MutableMap<String, String> = mutableMapOf()
    }

    private fun findWebViews(root: View): List<WebView> {
        val result = mutableListOf<WebView>()
        fun walk(view: View) {
            if (view is WebView) result += view
            if (view is ViewGroup) {
                for (index in 0 until view.childCount) walk(view.getChildAt(index))
            }
        }
        walk(root)
        return result
    }
}
