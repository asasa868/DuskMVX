/**
 * @projectName com.lzq.dusk.webview
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12 13:40
 * @version 2.3.1
 * @description: 渲染进程崩溃真机回归
 *
 * 用 `chrome://crash` 真实杀掉渲染进程：崩溃实例必须从视图树摘除，宿主拿到回调后
 * 重建的新实例仍能正常加载页面（旧实例的销毁由 Robolectric 用例断言）。
 */
package com.lzq.dusk.webview

import android.webkit.WebView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.lzq.dusk.webview.core.DuskWebViews
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DuskWebViewRendererCrashInstrumentedTest {
    private lateinit var server: MockWebServer
    private lateinit var scenario: ActivityScenario<DuskWebViewTestActivity>

    @Before
    fun setUp() {
        // chrome://crash 只在可调试的 WebView 上可用。
        WebView.setWebContentsDebuggingEnabled(true)
        server = MockWebServer().apply {
            start()
            dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse =
                    MockResponse().setBody("<!doctype html><html><body>crash-fixture</body></html>")
            }
        }
        scenario = ActivityScenario.launch(DuskWebViewTestActivity::class.java)
    }

    @After
    fun tearDown() {
        scenario.close()
        server.shutdown()
    }

    @Test
    fun rendererCrashDetachesOldViewAndReplacementStillLoads() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val firstLoaded = CountDownLatch(1)
        val crashed = CountDownLatch(1)
        var oldView: WebView? = null
        scenario.onActivity { activity ->
            val view = DuskWebViews.create(
                context = activity,
                onPageFinished = { firstLoaded.countDown() },
                onRenderProcessGone = { crashed.countDown() },
            )
            oldView = view
            activity.container.addView(view)
            view.loadUrl(server.url("/").toString())
        }
        assertTrue("旧实例必须先正常加载一次", firstLoaded.await(20, TimeUnit.SECONDS))

        instrumentation.runOnMainSync { requireNotNull(oldView).loadUrl("chrome://crash") }
        assertTrue("渲染进程崩溃必须回调宿主", crashed.await(30, TimeUnit.SECONDS))
        instrumentation.runOnMainSync {
            assertNull("崩溃实例必须从视图树摘除", oldView?.parent)
        }

        val replacementLoaded = CountDownLatch(1)
        scenario.onActivity { activity ->
            val replacement = DuskWebViews.create(
                context = activity,
                onPageFinished = { replacementLoaded.countDown() },
            )
            activity.container.addView(replacement)
            replacement.loadUrl(server.url("/").toString())
        }
        assertTrue("宿主重建的新实例必须能继续加载", replacementLoaded.await(20, TimeUnit.SECONDS))
        scenario.onActivity { activity ->
            val container = activity.container
            assertTrue("崩溃实例不得残留在视图树中，实际子视图数=${container.childCount}", container.childCount == 1)
        }
    }
}
