/**
 * @projectName com.lzq.dusk.webview
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11
 * @version 2.0.0
 * @description: WebView 释放回归
 *
 * 离开组合后的销毁流程会加载空白页；必须先摘掉页面客户端，否则宿主会在销毁期间
 * 收到 `onPageStarted` 并清空刚展示的错误状态，导致错误页反复重建。
 */
package com.lzq.dusk.webview.core

import android.app.Activity
import android.net.http.SslError
import android.os.Looper
import android.webkit.SslErrorHandler
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import com.lzq.dusk.core.di.DuskContainer
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowWebView

/** 验证释放后不再向宿主派发页面事件。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE, qualifiers = "zh-rCN")
class DuskWebViewsReleaseTest {
    private val url = "https://example.com/a"
    private val context = RuntimeEnvironment.getApplication()
    private val policy = DuskWebViewPolicy(timeoutSeconds = 1)

    private fun advance(millis: Long = 1_001) {
        shadowOf(Looper.getMainLooper()).idleFor(millis, TimeUnit.MILLISECONDS)
    }

    @Implements(WebView::class)
    class CountingWebView : ShadowWebView() {
        var destroys = 0

        @Implementation
        override fun destroy() {
            destroys++
            super.destroy()
        }
    }

    @Implements(WebView::class)
    class FailingStopWebView : ShadowWebView() {
        var destroys = 0

        @Implementation
        fun stopLoading() {
            throw IllegalStateException("模拟停止失败")
        }

        @Implementation
        override fun destroy() {
            destroys++
            super.destroy()
        }
    }

    @Test
    @Config(sdk = [26, 34], shadows = [CountingWebView::class])
    fun releaseDuringLoadCancelsDeadlineAndIgnoresOldClient() {
        val events = mutableListOf<String>()
        val web = DuskWebViews.create(
            context, policy,
            onPageStarted = { events += "start" },
            onPageFinished = { events += "finish" },
            onPageError = { events += it },
            onRenderProcessGone = { events += "recover" },
        )
        val client = web.webViewClient
        client.onPageStarted(web, url, null)
        DuskWebViews.release(web)
        DuskWebViews.release(web)
        advance()

        assertEquals(0, shadowOf(web).reloadInvocations)
        web.webViewClient.onRenderProcessGone(web, null)
        assertEquals("已释放实例的崩溃不得回调宿主", listOf("start"), events)
        client.onPageFinished(web, url)
        client.onPageStarted(web, url, null)
        assertTrue(client.onRenderProcessGone(web, null))
        advance()
        assertEquals(listOf("start"), events)
        assertEquals(0, shadowOf(web).reloadInvocations)
        assertEquals(1, Shadow.extract<CountingWebView>(web).destroys)
    }

    @Test
    fun completedLoadDoesNotReloadAfterDeadline() {
        val web = DuskWebViews.create(context, policy)
        web.webViewClient.onPageStarted(web, url, null)
        web.webViewClient.onPageFinished(web, url)
        advance()
        assertEquals(0, shadowOf(web).reloadInvocations)
        DuskWebViews.release(web)
    }

    @Test
    fun releaseInsideStartCallbackCannotRearmDeadline() {
        lateinit var web: WebView
        web = DuskWebViews.create(context, policy, onPageStarted = { DuskWebViews.release(web) })

        web.webViewClient.onPageStarted(web, url, null)
        advance()

        assertTrue(shadowOf(web).wasDestroyCalled())
        assertEquals(0, shadowOf(web).reloadInvocations)
    }

    @Test
    fun removingAttachedViewCancelsOnlyItsPendingLoad() {
        Robolectric.buildActivity(Activity::class.java).setup().use { controller ->
            val activity = controller.get()
            val parent = FrameLayout(activity)
            activity.setContentView(parent)
            val removed = DuskWebViews.create(activity, policy)
            val active = DuskWebViews.create(activity, policy)
            for (web in listOf(removed, active)) {
                parent.addView(web)
                assertTrue(web.isAttachedToWindow)
                web.webViewClient.onPageStarted(web, url, null)
            }

            parent.removeView(removed)
            advance()
            assertEquals(0, shadowOf(removed).reloadInvocations)
            assertEquals(1, shadowOf(active).reloadInvocations)

            parent.addView(removed)
            removed.webViewClient.onPageStarted(removed, url, null)
            advance()
            assertEquals(1, shadowOf(removed).reloadInvocations)
            DuskWebViews.release(active)
            DuskWebViews.release(removed)
        }
    }

    @Test
    @Config(shadows = [CountingWebView::class])
    fun crashDuringLoadAndRepeatedReleaseDestroyOnceWithoutBlankPage() {
        val events = mutableListOf<String>()
        val web = DuskWebViews.create(
            context, policy,
            onRenderProcessGone = { events += "recover" },
            onPageError = { events += it },
            onPageFinished = { events += "finish" },
        )
        val client = web.webViewClient
        web.loadUrl(url)
        client.onPageStarted(web, url, null)
        assertTrue(client.onRenderProcessGone(web, null))
        DuskWebViews.release(web)
        client.onPageFinished(web, url)
        assertTrue(client.onRenderProcessGone(web, null))
        web.destroy()
        advance()

        assertEquals(listOf("recover"), events)
        assertEquals(url, shadowOf(web).lastLoadedUrl)
        assertEquals(1, Shadow.extract<CountingWebView>(web).destroys)
        assertEquals(0, shadowOf(web).reloadInvocations)
    }

    @Test
    fun clientReplacementAndManualDestructionCancelPendingLoads() {
        var finished = 0
        val web = DuskWebViews.create(context, policy, onPageFinished = { finished++ })
        val client = web.webViewClient
        client.onPageStarted(web, url, null)
        web.webViewClient = WebViewClient()
        advance()
        client.onPageFinished(web, url)
        assertEquals(0, shadowOf(web).reloadInvocations)
        assertEquals(0, finished)
        web.destroy()

        val manual = DuskWebViews.create(context, policy)
        manual.webViewClient.onPageStarted(manual, url, null)
        manual.destroy()
        advance()
        assertEquals(0, shadowOf(manual).reloadInvocations)
    }

    @Test
    fun htmlReplacementCancelsPreviousNetworkDeadline() {
        val web = DuskWebViews.create(context, policy)
        web.webViewClient.onPageStarted(web, url, null)
        web.loadDataWithBaseURL(url, "<html>cache</html>", "text/html", "utf-8", null)
        advance()
        assertEquals(0, shadowOf(web).reloadInvocations)
        DuskWebViews.release(web)
    }

    @Test
    @Config(shadows = [FailingStopWebView::class])
    fun releaseStillAttemptsDestroyAfterStopFailure() {
        val web = DuskWebViews.create(context, policy)

        org.junit.Assert.assertThrows(IllegalStateException::class.java) { DuskWebViews.release(web) }

        assertTrue(shadowOf(web).wasDestroyCalled())
        assertEquals(1, Shadow.extract<FailingStopWebView>(web).destroys)
        DuskWebViews.release(web)
        assertEquals(1, Shadow.extract<FailingStopWebView>(web).destroys)
    }

    @Test
    fun stopBlankAndRejectedNavigationCancelOnlyTheCurrentLoad() {
        val web = DuskWebViews.create(context, policy)
        val client = web.webViewClient
        client.onPageStarted(web, url, null)
        web.stopLoading()
        advance()
        assertEquals(0, shadowOf(web).reloadInvocations)
        client.onPageStarted(web, url, null)
        web.loadUrl(DuskWebViewController.BLANK_PAGE)
        advance()
        assertEquals(0, shadowOf(web).reloadInvocations)
        client.onPageStarted(web, url, null)
        web.loadUrl(DuskWebViewController.BLANK_PAGE, emptyMap())
        advance()
        assertEquals(0, shadowOf(web).reloadInvocations)
        client.onPageStarted(web, url, null)
        client.onPageStarted(web, "file:///blocked", null)
        advance()
        assertEquals(0, shadowOf(web).reloadInvocations)
        assertEquals(DuskWebViewController.BLANK_PAGE, shadowOf(web).lastLoadedUrl)

        client.onPageStarted(web, url, null)
        advance(500)
        client.onPageStarted(web, "https://example.com/b", null)
        advance(999)
        assertEquals(0, shadowOf(web).reloadInvocations)
        advance(1)
        advance()
        assertEquals(1, shadowOf(web).reloadInvocations)
        DuskWebViews.release(web)
    }

    @Implements(SslErrorHandler::class)
    class CertificateHandler {
        var cancellations = 0
        var approvals = 0

        @Implementation
        fun cancel() { cancellations++ }

        @Implementation
        fun proceed() { approvals++ }
    }

    @Test
    @Config(shadows = [CertificateHandler::class])
    fun certificateFailureCancelsLoadingAndAlwaysRejectsEvenAfterRelease() {
        val errors = mutableListOf<String>()
        val web = DuskWebViews.create(context, policy, onPageError = { errors += it })
        val client = web.webViewClient
        val handler = Shadow.newInstanceOf(SslErrorHandler::class.java)
        val certificate = Shadow.extract<CertificateHandler>(handler)
        val error = Shadow.newInstanceOf(SslError::class.java)
        client.onPageStarted(web, url, null)
        client.onReceivedSslError(web, handler, error)
        advance()
        assertEquals(1, certificate.cancellations)
        assertEquals(0, shadowOf(web).reloadInvocations)

        DuskWebViews.release(web)
        client.onReceivedSslError(web, handler, error)
        assertEquals(2, certificate.cancellations)
        assertEquals(0, certificate.approvals)
        assertEquals(listOf("证书校验失败，请检查原文地址"), errors)
    }

    @Test
    @Config(shadows = [CertificateHandler::class])
    fun certificateFailureUsesCurrentAppLanguage() {
        DuskContainer.reset()
        DuskContainer.current().application = context
        DuskContainer.current().appearanceController.setAppLocales(listOf("en"))
        try {
            val errors = mutableListOf<String>()
            val web = DuskWebViews.create(context, policy, onPageError = { errors += it })
            val client = web.webViewClient
            val handler = Shadow.newInstanceOf(SslErrorHandler::class.java)
            val error = Shadow.newInstanceOf(SslError::class.java)

            client.onPageStarted(web, url, null)
            client.onReceivedSslError(web, handler, error)

            assertEquals(listOf("Certificate verification failed; check the source URL."), errors)
        } finally {
            DuskContainer.reset()
        }
    }

    @Test
    fun releaseDetachesHostCallbacksBeforeLoadingBlankPage() {
        val events = mutableListOf<String>()
        val web = DuskWebViews.create(
            context = RuntimeEnvironment.getApplication(),
            onPageStarted = { events += "start" },
            onPageFinished = { events += "finish" },
        )
        web.webViewClient.onPageStarted(web, "https://example.com/a", null)
        web.webViewClient.onPageFinished(web, "https://example.com/a")
        assertEquals(listOf("start", "finish"), events)

        DuskWebViews.release(web)
        events.clear()

        // 销毁过程会加载空白页：客户端已摘掉，宿主回调不得再次触发。
        web.webViewClient.onPageStarted(web, DuskWebViewController.BLANK_PAGE, null)
        web.webViewClient.onPageFinished(web, DuskWebViewController.BLANK_PAGE)
        assertTrue("释放后仍向宿主派发了页面事件：$events", events.isEmpty())
    }
}
