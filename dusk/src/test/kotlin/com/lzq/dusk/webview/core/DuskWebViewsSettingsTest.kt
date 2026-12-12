/**
 * @projectName com.lzq.dusk.webview
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10
 * @version 2.0.0
 * @description: WebView 设置与加载回调回归
 *
 * 阅读器依赖字号、图片开关与加载完成回调；工厂必须把设置落到 WebSettings 并转发页面事件。
 */
package com.lzq.dusk.webview.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** 验证 WebView 工厂的设置与页面回调接线。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class DuskWebViewsSettingsTest {
    @Test
    fun settingsAndPageCallbacksAreApplied() {
        val events = mutableListOf<String>()
        val web = DuskWebViews.create(
            context = RuntimeEnvironment.getApplication(),
            settings = DuskWebViewSettings(textZoom = 130, loadsImagesAutomatically = false, blockNetworkImage = true),
            onPageStarted = { events += "start" },
            onPageFinished = { events += "finish" },
        )
        assertEquals(130, web.settings.textZoom)
        assertFalse(web.settings.loadsImagesAutomatically)
        assertTrue(web.settings.blockNetworkImage)

        web.webViewClient.onPageStarted(web, "https://example.com/a", null)
        web.webViewClient.onPageFinished(web, "https://example.com/a")
        assertEquals(listOf("start", "finish"), events)

        // 阅读器中途调整字号/图片开关：已有实例必须立即生效且不丢失网页状态。
        DuskWebViews.applySettings(web, DuskWebViewSettings(textZoom = 145, loadsImagesAutomatically = true, blockNetworkImage = false))
        assertEquals(145, web.settings.textZoom)
        assertTrue(web.settings.loadsImagesAutomatically)
        assertFalse(web.settings.blockNetworkImage)
    }

    @Test
    fun clearingCustomUserAgentRestoresSystemDefault() {
        val web = DuskWebViews.create(context = RuntimeEnvironment.getApplication())
        val systemDefault = web.settings.userAgentString

        DuskWebViews.applySettings(web, DuskWebViewSettings(userAgent = "DuskTest/1.0"))
        assertEquals("DuskTest/1.0", web.settings.userAgentString)

        DuskWebViews.applySettings(web, DuskWebViewSettings(userAgent = null))

        assertEquals("清空自定义 UA 必须恢复系统默认值", systemDefault, web.settings.userAgentString)
    }
}
