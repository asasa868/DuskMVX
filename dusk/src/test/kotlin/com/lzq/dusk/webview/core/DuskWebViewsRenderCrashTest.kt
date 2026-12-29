/**
 * @projectName com.lzq.dusk.webview
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 13:20
 * @version 2.3.1
 * @description: 渲染进程崩溃清理测试
 *
 * 崩溃后的 WebView 不可再用：只从父容器摘掉会把死实例连同它的客户端、渲染资源一起留住，
 * 反复崩溃就会持续累积。清理必须摘客户端、停加载、脱离视图树并销毁，且重复清理无副作用。
 */
package com.lzq.dusk.webview.core

import android.net.Uri
import android.os.Looper
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.widget.FrameLayout
import com.lzq.dusk.core.di.DuskContainer
import java.io.ByteArrayInputStream
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE, qualifiers = "zh-rCN")
class DuskWebViewsRenderCrashTest {
    private val context = RuntimeEnvironment.getApplication()

    @Test
    fun renderProcessGoneDestroysViewAndDetachesItFromParent() {
        var crashed = 0
        val parent = FrameLayout(context)
        val web = DuskWebViews.create(context = context, onRenderProcessGone = { crashed++ })
        val originalClient = web.webViewClient
        parent.addView(web)

        val handled = web.webViewClient.onRenderProcessGone(web, null)

        assertTrue("必须拦截崩溃避免进程退出", handled)
        assertEquals("宿主必须收到一次崩溃回调", 1, crashed)
        assertNull("崩溃实例必须从父容器摘除", web.parent)
        assertTrue("崩溃实例必须被销毁", shadowOf(web).wasDestroyCalled())
        assertNotSame("崩溃实例的页面客户端必须清空", originalClient, web.webViewClient)
        assertNull("崩溃实例的 WebChromeClient 必须清空", web.webChromeClient)
    }

    @Test
    fun repeatedCrashesDestroyEveryInstanceWithoutAccumulation() {
        val parent = FrameLayout(context)
        val crashed = mutableListOf<WebView>()
        lateinit var current: WebView

        repeat(3) {
            current = DuskWebViews.create(context = context, onRenderProcessGone = { crashed += current })
            parent.addView(current)
            current.webViewClient.onRenderProcessGone(current, null)

            assertTrue("第 ${it + 1} 次崩溃的实例必须销毁", shadowOf(current).wasDestroyCalled())
        }

        assertEquals("每次崩溃都必须回调宿主", 3, crashed.size)
        assertEquals("父容器不得残留崩溃实例", 0, parent.childCount)
    }

    @Test
    fun renderProcessGoneHonorsRecoveryBudgetPerView() {
        var recovered = 0
        val errors = mutableListOf<String>()
        val web = DuskWebViews.create(
            context = context,
            onRenderProcessGone = { recovered++ },
            onPageError = { errors += it },
        )
        // 崩溃销毁会替换实例上的客户端，这里保留原客户端模拟同一代际内连续崩溃。
        val client = web.webViewClient

        assertTrue(client.onRenderProcessGone(web, null))
        assertEquals("首次崩溃必须触发一次宿主恢复回调", 1, recovered)
        assertTrue("首次崩溃不得上报恢复耗尽", errors.isEmpty())

        assertTrue(client.onRenderProcessGone(web, null))
        assertEquals("超过恢复上限后不得继续触发重建回调", 1, recovered)
        assertEquals(listOf(DuskWebViews.RECOVERY_EXHAUSTED_MESSAGE), errors)
    }

    @Test
    fun recoveryExhaustedMessageFollowsAppLanguage() {
        DuskContainer.reset()
        DuskContainer.current().application = context
        DuskContainer.current().appearanceController.setAppLocales(listOf("en"))
        try {
            val errors = mutableListOf<String>()
            val web = DuskWebViews.create(
                context = context,
                onPageError = { errors += it },
            )
            val client = web.webViewClient

            client.onRenderProcessGone(web, null)
            client.onRenderProcessGone(web, null)

            assertEquals(
                listOf("The page renderer exited unexpectedly repeatedly. Please try again later."),
                errors,
            )
            assertEquals(DuskWebViews.RECOVERY_EXHAUSTED_MESSAGE, errors.single())
        } finally {
            DuskContainer.reset()
        }
    }

    @Test
    fun sharedRecoveryBudgetCapsRebuildsAcrossGenerations() {
        val budget = DuskWebViewRecoveryBudget(maxRecoveries = DuskWebViewController.DEFAULT_MAX_RECOVERIES)
        var recovered = 0
        val errors = mutableListOf<String>()

        fun createWithBudget(): WebView = DuskWebViews.createManaged(
            context = context,
            policyProvider = { DuskWebViewPolicy() },
            settings = DuskWebViewSettings(),
            hooks = DuskWebViewHooks(),
            jsBridge = null,
            recoveryBudget = budget,
            onRenderProcessGone = { recovered++ },
            onPageStarted = null,
            onPageFinished = null,
            onPageError = { errors += it },
        )

        val first = createWithBudget()
        val original = first.webViewClient
        original.onPageStarted(first, "https://example.com/page", null)
        original.onRenderProcessGone(first, null)
        assertEquals(1, recovered)
        assertEquals(1, budget.used)

        // 模拟 Compose 代际重建：新 WebView 复用同一预算，未成功加载前再次崩溃必须放弃。
        val second = createWithBudget()
        original.onPageFinished(first, "https://example.com/page")
        original.onRenderProcessGone(first, null)
        assertTrue("旧代际回调不得向新页面派发错误", errors.isEmpty())
        assertEquals("旧代际迟到的完成事件不得清零预算", 1, budget.used)
        second.webViewClient.onRenderProcessGone(second, null)
        assertEquals("跨代际不得无限触发重建", 1, recovered)
        assertEquals(listOf(DuskWebViews.RECOVERY_EXHAUSTED_MESSAGE), errors)

        // 页面成功后预算清零，后续崩溃可以再次恢复一次。
        val third = createWithBudget()
        third.webViewClient.onPageStarted(third, "https://example.com/page", null)
        third.webViewClient.onPageFinished(third, "https://example.com/page")
        assertEquals("成功加载后必须清零恢复预算", 0, budget.used)
        third.webViewClient.onRenderProcessGone(third, null)
        assertEquals(2, recovered)
    }

    @Test
    fun failedLoadDoesNotResetRecoveryBudget() {
        val budget = DuskWebViewRecoveryBudget()
        var recovered = 0
        val errors = mutableListOf<String>()

        fun create(): WebView = DuskWebViews.createManaged(
            context = context,
            policyProvider = { DuskWebViewPolicy() },
            settings = DuskWebViewSettings(),
            hooks = DuskWebViewHooks(),
            jsBridge = null,
            recoveryBudget = budget,
            onRenderProcessGone = { recovered++ },
            onPageStarted = null,
            onPageFinished = null,
            onPageError = { errors += it },
        )

        val first = create()
        first.webViewClient.onRenderProcessGone(first, null)
        assertEquals(1, recovered)

        val second = create()
        val url = "https://example.com/page"
        second.webViewClient.onPageStarted(second, url, null)
        second.webViewClient.onReceivedHttpError(
            second,
            mainFrameRequest(url),
            WebResourceResponse("text/html", "utf-8", 500, "error", emptyMap(), ByteArrayInputStream(ByteArray(0))),
        )
        shadowOf(Looper.getMainLooper()).idleFor(21, TimeUnit.SECONDS)
        assertEquals(0, shadowOf(second).reloadInvocations)
        second.webViewClient.onPageFinished(second, url)

        assertEquals("加载失败的主文档不得清零恢复预算", 1, budget.used)

        second.webViewClient.onRenderProcessGone(second, null)

        assertEquals("失败页随后崩溃必须按连续崩溃收口", 1, recovered)
        assertEquals("恢复次数用尽必须通过错误回调通知", DuskWebViews.RECOVERY_EXHAUSTED_MESSAGE, errors.last())
    }

    @Test
    fun resourceFailureOnlyCancelsMainDocumentTimeout() {
        val errors = mutableListOf<String>()
        val web = DuskWebViews.create(context, DuskWebViewPolicy(timeoutSeconds = 1), onPageError = { errors += it })
        val client = web.webViewClient
        val url = "https://example.com/page"
        val failure = WebResourceResponse("text/html", "utf-8", 503, "error", emptyMap(), ByteArrayInputStream(ByteArray(0)))
        client.onPageStarted(web, url, null)
        client.onReceivedHttpError(web, mainFrameRequest(url + "/image", mainFrame = false), failure)
        shadowOf(Looper.getMainLooper()).idleFor(1_001, TimeUnit.MILLISECONDS)
        assertEquals(1, shadowOf(web).reloadInvocations)
        assertTrue(errors.isEmpty())

        client.onPageStarted(web, url, null)
        client.onReceivedHttpError(web, mainFrameRequest(url), failure)
        shadowOf(Looper.getMainLooper()).idleFor(1_001, TimeUnit.MILLISECONDS)
        assertEquals(1, shadowOf(web).reloadInvocations)
        assertEquals(listOf("原文服务器返回 503，请重试"), errors)
        DuskWebViews.release(web)
    }

    private fun mainFrameRequest(url: String, mainFrame: Boolean = true): WebResourceRequest = object : WebResourceRequest {
        override fun getUrl(): Uri = Uri.parse(url)

        override fun isForMainFrame(): Boolean = mainFrame

        override fun isRedirect(): Boolean = false

        override fun hasGesture(): Boolean = false

        override fun getMethod(): String = "GET"

        override fun getRequestHeaders(): MutableMap<String, String> = mutableMapOf()
    }

    @Test
    fun releaseAfterCrashIsNoOp() {
        val parent = FrameLayout(context)
        val web = DuskWebViews.create(context = context)
        parent.addView(web)
        web.webViewClient.onRenderProcessGone(web, null)

        // 宿主侧对旧实例的释放会晚于崩溃清理到达，重复清理不得报错或再次加载页面。
        DuskWebViews.release(web)

        assertNull(web.parent)
        assertTrue(shadowOf(web).wasDestroyCalled())
    }
}
