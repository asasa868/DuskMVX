/**
 * @projectName com.lzq.dusk.webview
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 01:58
 * @version 2.0.0
 * @description: WebView 安全控制器测试
 *
 * 通过假视图断言导航拦截、SSL 取消、超时只重载一次、崩溃恢复阈值
 * 与「解绑客户端 → 移除视图 → 销毁」的释放顺序。
 */
package com.lzq.dusk.webview.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private class RecordingHost : DuskWebViewHost {
    val calls = mutableListOf<String>()
    var destroyed = false

    override fun loadUrl(url: String) {
        calls += "load:$url"
    }

    override fun reload() {
        calls += "reload"
    }

    override fun recreate() {
        calls += "recreate"
    }

    override fun detachClient() {
        calls += "detachClient"
    }

    override fun removeFromParent() {
        calls += "removeFromParent"
    }

    override fun destroy() {
        calls += "destroy"
        destroyed = true
    }

    override fun isDestroyed(): Boolean = destroyed
}

class DuskWebViewControllerTest {
    @Test
    fun blocksUntrustedSchemesAndFallsBackToBlankPage() {
        val host = RecordingHost()
        val controller = DuskWebViewController(host)

        assertTrue(controller.shouldInterceptNavigation("javascript:alert(1)"))
        assertTrue(controller.shouldInterceptNavigation("file:///etc/passwd"))
        assertFalse(controller.shouldInterceptNavigation("https://example.com/page"))

        controller.onPageStarted("file:///etc/passwd")
        assertEquals(listOf("load:${DuskWebViewController.BLANK_PAGE}"), host.calls)
    }

    @Test
    fun sslErrorsAlwaysCancel() {
        val controller = DuskWebViewController(RecordingHost())

        assertEquals(DuskSslDecision.CANCEL, controller.onSslError("https://example.com", 3))
        assertEquals(DuskSslDecision.CANCEL, controller.onSslError("https://expired.example.com", 4))
    }

    @Test
    fun timeoutReloadsOnlyOnceAfterThreshold() {
        val host = RecordingHost()
        var now = 0L
        val controller = DuskWebViewController(
            host = host,
            policy = DuskWebViewPolicy(timeoutSeconds = 1L),
            clockMillis = { now },
        )

        controller.onPageStarted("https://example.com")
        now = 999L
        assertEquals(DuskWebViewTimeoutAction.IGNORE, controller.onTimeout())
        assertTrue(host.calls.isEmpty())

        now = 1_000L
        assertEquals(DuskWebViewTimeoutAction.RELOAD, controller.onTimeout())
        assertEquals(listOf("reload"), host.calls)

        now = 5_000L
        assertEquals(DuskWebViewTimeoutAction.IGNORE, controller.onTimeout())
        assertEquals(listOf("reload"), host.calls)
    }

    @Test
    fun finishedPageClearsTimeoutWindow() {
        val host = RecordingHost()
        var now = 0L
        val controller = DuskWebViewController(
            host = host,
            policy = DuskWebViewPolicy(timeoutSeconds = 1L),
            clockMillis = { now },
        )

        controller.onPageStarted("https://example.com")
        controller.onPageFinished()
        now = 10_000L

        assertEquals(DuskWebViewTimeoutAction.IGNORE, controller.onTimeout())
        assertTrue(host.calls.isEmpty())
    }

    @Test
    fun renderProcessGoneRecoversOnceThenGivesUp() {
        val host = RecordingHost()
        val controller = DuskWebViewController(host, maxRecoveries = 1)

        assertEquals(DuskWebViewRecovery.RECREATE, controller.onRenderProcessGone())
        assertEquals(DuskWebViewRecovery.GIVE_UP, controller.onRenderProcessGone())
        assertEquals(listOf("recreate"), host.calls)
        assertEquals(1, controller.recoveryCount)
    }

    @Test
    fun releaseCancelsDeadlineAndPreservesHistoricalRecoveryCount() {
        var now = 0L
        val host = RecordingHost()
        val controller = DuskWebViewController(host, DuskWebViewPolicy(timeoutSeconds = 1), { now })
        assertEquals(DuskWebViewRecovery.RECREATE, controller.onRenderProcessGone())
        controller.onPageStarted("https://example.com/a")
        controller.onPageFinished()
        assertEquals("成功完成页面后必须重置恢复预算", 0, controller.recoveryCount)
        assertEquals(DuskWebViewRecovery.RECREATE, controller.onRenderProcessGone())
        controller.onPageStarted("https://example.com/b")
        controller.onSslError("https://example.com/b", 3)
        controller.onPageFinished()
        assertEquals("证书拒绝后的迟到完成事件不得重置预算", 1, controller.recoveryCount)

        controller.onPageStarted("https://example.com/b")
        controller.release()
        controller.onPageStarted("file:///blocked")
        controller.onPageFinished()
        now = 1_001L
        assertEquals(DuskWebViewTimeoutAction.IGNORE, controller.onTimeout())
        assertEquals(listOf("recreate", "recreate", "detachClient", "removeFromParent", "destroy"), host.calls)
    }

    @Test
    fun completionWithoutStartedPageDoesNotResetRecoveryBudget() {
        val controller = DuskWebViewController(RecordingHost())
        assertEquals(DuskWebViewRecovery.RECREATE, controller.onRenderProcessGone())

        controller.onPageFinished()

        assertEquals(1, controller.recoveryCount)
    }

    @Test
    fun releaseRunsCanonicalOrderExactlyOnce() {
        val host = RecordingHost()
        val controller = DuskWebViewController(host)

        controller.release()
        controller.release()

        assertEquals(listOf("detachClient", "removeFromParent", "destroy"), host.calls)
        assertTrue(controller.isReleased)
        assertEquals(DuskWebViewRecovery.GIVE_UP, controller.onRenderProcessGone())
        assertEquals(3, host.calls.size)
    }

    @Test
    fun destroyedHostPreventsRecovery() {
        val host = RecordingHost()
        host.destroyed = true
        val controller = DuskWebViewController(host)

        assertEquals(DuskWebViewRecovery.GIVE_UP, controller.onRenderProcessGone())
        assertTrue(host.calls.isEmpty())
    }
}
