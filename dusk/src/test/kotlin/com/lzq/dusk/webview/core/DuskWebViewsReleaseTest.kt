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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** 验证释放后不再向宿主派发页面事件。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class DuskWebViewsReleaseTest {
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
