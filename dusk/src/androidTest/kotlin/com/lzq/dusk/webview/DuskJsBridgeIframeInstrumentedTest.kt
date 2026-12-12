/**
 * @projectName com.lzq.dusk.webview
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 12:20
 * @version 2.3.1
 * @description: JS 桥跨域防护仪器测试
 *
 * 用两个本地端口构造跨域 iframe：iframe 页面直接调用自己窗口里的桥对象。
 * 修复前 `@JavascriptInterface` 对子框架可见、来源又取主页面地址，消息会被当成主页面放行；
 * 修复后消息要么拿不到桥对象（消息监听通道），要么缺少主框架 token（兜底通道），必须被拒。
 */
package com.lzq.dusk.webview

import android.os.SystemClock
import android.webkit.WebView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.lzq.dusk.webview.bridge.DuskJsBridge
import com.lzq.dusk.webview.core.DuskWebViews
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DuskJsBridgeIframeInstrumentedTest {
    private lateinit var mainServer: MockWebServer
    private lateinit var frameServer: MockWebServer
    private lateinit var scenario: ActivityScenario<DuskWebViewTestActivity>
    private val received = CopyOnWriteArrayList<String>()
    private val frameAttempts = CopyOnWriteArrayList<String>()

    @Before
    fun setUp() {
        WebView.setWebContentsDebuggingEnabled(true)
        mainServer = MockWebServer().apply { start() }
        frameServer = MockWebServer().apply { start() }
        frameServer.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                if (path.startsWith("/attempted")) {
                    frameAttempts += path
                    return MockResponse().setBody("")
                }
                return MockResponse().setBody(framePage())
            }
        }
        val html = mainPage(frameServer.url("/frame").toString())
        mainServer.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = MockResponse().setBody(html)
        }
        scenario = ActivityScenario.launch(DuskWebViewTestActivity::class.java)
    }

    @After
    fun tearDown() {
        scenario.close()
        mainServer.shutdown()
        frameServer.shutdown()
    }

    @Test
    fun crossOriginIframeMessageIsRejectedWhileMainFrameStillWorks() {
        val allowedOrigin = requireNotNull(DuskJsBridge.normalizeOrigin(mainServer.url("/").toString()))
        val bridge = DuskJsBridge(
            allowedOrigins = setOf(allowedOrigin),
            handlers = mapOf(
                "ping" to { message: com.lzq.dusk.webview.bridge.DuskJsMessage ->
                    received += message.payload.orEmpty()
                    null
                },
            ),
        )
        val finished = CountDownLatch(1)
        var web: WebView? = null
        scenario.onActivity { activity ->
            val view = DuskWebViews.create(
                context = activity,
                jsBridge = bridge,
                onPageFinished = { finished.countDown() },
            )
            web = view
            activity.container.addView(view)
            view.loadUrl(mainServer.url("/").toString())
        }
        assertTrue("主页面必须在 20 秒内加载完成", finished.await(20, TimeUnit.SECONDS))

        val view = requireNotNull(web)
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            view.evaluateJavascript(
                "window.DuskNative.postMessage(JSON.stringify({type:'ping',payload:'main'}))",
                null,
            )
        }
        awaitPayload("main", "主框架消息必须能到达处理器")

        val deadline = SystemClock.uptimeMillis() + 15_000L
        while (frameAttempts.isEmpty() && SystemClock.uptimeMillis() < deadline) {
            Thread.sleep(50L)
        }
        assertTrue("跨域 iframe 必须真实运行并尝试调用桥", frameAttempts.isNotEmpty())
        // 给 iframe 的消息留出跨进程投递时间，再确认它没有进入桥。
        Thread.sleep(1_000L)

        android.util.Log.i("DuskBridgeTest", "iframe 尝试记录：$frameAttempts，桥收到：$received")
        assertFalse("跨域 iframe 的消息不得进入 JS 桥：$received（iframe 尝试：$frameAttempts）", received.contains("iframe"))
        assertEquals("只有主框架消息应该被处理：$received", listOf("main"), received.toList())
    }

    /** 轮询等待处理器收到指定负载。 */
    private fun awaitPayload(payload: String, message: String) {
        val deadline = SystemClock.uptimeMillis() + 10_000L
        while (!received.contains(payload) && SystemClock.uptimeMillis() < deadline) {
            Thread.sleep(20L)
        }
        assertTrue("$message，实际收到：$received", received.contains(payload))
    }

    /** 主页面：只负责被测试驱动发消息。 */
    private fun mainPage(frameUrl: String): String = """
        <!doctype html>
        <html><body>
        <iframe id="cross" src="$frameUrl" width="200" height="120"></iframe>
        </body></html>
    """.trimIndent()

    /** 跨域 iframe 页面：直接调用自己窗口里的桥对象，并把尝试结果回传给测试服务。 */
    private fun framePage(): String = """
        <!doctype html>
        <html><body><script>
        var hasBridge = !!(window.DuskNative && window.DuskNative.postMessage);
        if (hasBridge) {
            try {
                window.DuskNative.postMessage(JSON.stringify({type:'ping',payload:'iframe'}));
            } catch (e) {}
        }
        new Image().src = '/attempted?has=' + hasBridge;
        </script></body></html>
    """.trimIndent()
}
