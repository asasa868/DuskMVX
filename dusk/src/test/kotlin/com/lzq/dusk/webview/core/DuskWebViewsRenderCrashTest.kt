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

import android.webkit.WebView
import android.widget.FrameLayout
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
@Config(sdk = [34], manifest = Config.NONE)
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
