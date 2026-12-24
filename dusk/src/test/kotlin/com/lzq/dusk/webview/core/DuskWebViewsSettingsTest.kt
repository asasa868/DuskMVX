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

import android.content.Intent
import android.net.Uri
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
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

    @Test
    fun applySettingsUsesPolicyAssociatedWithViewInsteadOfRuntimePolicy() {
        val custom = DuskWebViewPolicy(darkMode = DuskWebViewDarkMode.NONE, timeoutSeconds = 60L)
        val runtime = DuskWebViewPolicy(darkMode = DuskWebViewDarkMode.ALGORITHMIC, timeoutSeconds = 5L)
        DuskWebViewRuntime.install(runtime)
        try {
            val web = DuskWebViews.create(context = RuntimeEnvironment.getApplication(), policy = custom)
            assertSame(custom, DuskWebViews.policyFor(web))

            DuskWebViews.applySettings(web, DuskWebViewSettings(textZoom = 140))
            assertEquals(140, web.settings.textZoom)
            assertSame("公开 applySettings 必须沿用视图自己的策略", custom, DuskWebViews.policyFor(web))

            DuskWebViews.applySettings(web, DuskWebViewSettings(textZoom = 150), runtime)
            assertSame("显式传入策略时应更新关联策略", runtime, DuskWebViews.policyFor(web))

            val foreign = WebView(RuntimeEnvironment.getApplication())
            assertSame("未经工厂创建的视图回退到运行时策略", runtime, DuskWebViews.policyFor(foreign))
        } finally {
            DuskWebViewRuntime.reset()
        }
    }

    @Test
    fun fileChooserCancelDeliversNullAndSelectionDeliversUris() {
        lateinit var resolve: (List<Uri>) -> Unit
        var requestedAccepts: List<String> = emptyList()
        var requestedMultiple: Boolean? = null
        val web = DuskWebViews.create(
            context = RuntimeEnvironment.getApplication(),
            hooks = DuskWebViewHooks(
                fileChooser = object : DuskWebViewFileChooserHandler {
                    override fun onShowFileChooser(
                        acceptTypes: List<String>,
                        allowMultiple: Boolean,
                        onResult: (List<Uri>) -> Unit,
                    ): Boolean {
                        requestedAccepts = acceptTypes
                        requestedMultiple = allowMultiple
                        resolve = onResult
                        return true
                    }
                },
            ),
        )
        var received: Array<Uri>? = null
        var delivered = false
        val callback = ValueCallback<Array<Uri>> { value ->
            received = value
            delivered = true
        }

        assertTrue(web.webChromeClient!!.onShowFileChooser(web, callback, chooserParams(WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE)))
        assertEquals(listOf("image/*"), requestedAccepts)
        assertEquals(true, requestedMultiple)

        resolve(emptyList())
        assertTrue(delivered)
        assertNull("取消选择必须向 WebView 回传 null 以复位文件输入框", received)

        var secondValue: Array<Uri>? = null
        var secondDelivered = false
        assertTrue(
            web.webChromeClient!!.onShowFileChooser(
                web,
                ValueCallback { value ->
                    secondValue = value
                    secondDelivered = true
                },
                chooserParams(WebChromeClient.FileChooserParams.MODE_OPEN),
            ),
        )
        resolve(listOf(Uri.parse("https://example.com/a.txt"), Uri.parse("https://example.com/b.txt")))
        assertTrue(secondDelivered)
        assertEquals(listOf("https://example.com/a.txt", "https://example.com/b.txt"), secondValue!!.map { it.toString() })
    }

    private fun chooserParams(mode: Int): WebChromeClient.FileChooserParams = object : WebChromeClient.FileChooserParams() {
        override fun getMode(): Int = mode

        override fun getAcceptTypes(): Array<String> = arrayOf("image/*")

        override fun isCaptureEnabled(): Boolean = false

        override fun getTitle(): CharSequence = "选择文件"

        override fun getFilenameHint(): String? = null

        override fun createIntent(): Intent = Intent()
    }
}
