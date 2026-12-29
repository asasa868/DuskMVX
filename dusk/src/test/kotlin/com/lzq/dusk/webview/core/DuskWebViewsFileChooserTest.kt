/**
 * @projectName com.lzq.dusk.webview
 * @author Lzq
 * @date : Created by Lzq on 2026/12/29
 * @version 2.12.0
 * @description: WebView 文件选择生命周期回归
 *
 * 宿主回调必须绑定当前视图代次并保持一次性：释放、销毁、重复请求与视图替换后，
 * 旧回调不得继续触达已销毁视图或新页面。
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
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** 验证文件选择回调的一次性、生命周期隔离与重复请求处理。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class DuskWebViewsFileChooserTest {
    private val context = RuntimeEnvironment.getApplication()

    private fun webView(handler: DuskWebViewFileChooserHandler): WebView = DuskWebViews.create(
        context = context,
        hooks = DuskWebViewHooks(fileChooser = handler),
    )

    private fun recordCallback(): Pair<ValueCallback<Array<Uri>>, MutableList<Array<Uri>?>> {
        val received = mutableListOf<Array<Uri>?>()
        val callback = ValueCallback<Array<Uri>> { value -> received += value }
        return callback to received
    }

    @Test
    fun duplicateHostCallbacksDeliverOnlyFirstResult() {
        lateinit var resolve: (List<Uri>) -> Unit
        val web = webView(object : DuskWebViewFileChooserHandler {
            override fun onShowFileChooser(
                acceptTypes: List<String>,
                allowMultiple: Boolean,
                onResult: (List<Uri>) -> Unit,
            ): Boolean {
                resolve = onResult
                return true
            }
        })
        val (callback, received) = recordCallback()

        assertTrue(web.webChromeClient!!.onShowFileChooser(web, callback, chooserParams()))
        resolve(listOf(Uri.parse("https://example.com/first.txt")))
        resolve(listOf(Uri.parse("https://example.com/second.txt")))
        resolve(emptyList())

        assertEquals(1, received.size)
        assertEquals(listOf("https://example.com/first.txt"), received.single()!!.map { it.toString() })
    }

    @Test
    fun releaseCancelsPendingChooserOnceAndIgnoresLateHostCallback() {
        lateinit var resolve: (List<Uri>) -> Unit
        val web = webView(object : DuskWebViewFileChooserHandler {
            override fun onShowFileChooser(
                acceptTypes: List<String>,
                allowMultiple: Boolean,
                onResult: (List<Uri>) -> Unit,
            ): Boolean {
                resolve = onResult
                return true
            }
        })
        val (callback, received) = recordCallback()
        assertTrue(web.webChromeClient!!.onShowFileChooser(web, callback, chooserParams()))

        DuskWebViews.release(web)
        assertEquals(1, received.size)
        assertNull(received.single())

        resolve(listOf(Uri.parse("https://example.com/late.txt")))
        assertEquals(1, received.size)
        assertNull(received.single())
    }

    @Test
    fun directDestroyCancelsPendingChooserOnceAndIgnoresLateHostCallback() {
        lateinit var resolve: (List<Uri>) -> Unit
        val web = webView(object : DuskWebViewFileChooserHandler {
            override fun onShowFileChooser(
                acceptTypes: List<String>,
                allowMultiple: Boolean,
                onResult: (List<Uri>) -> Unit,
            ): Boolean {
                resolve = onResult
                return true
            }
        })
        val (callback, received) = recordCallback()
        assertTrue(web.webChromeClient!!.onShowFileChooser(web, callback, chooserParams()))

        web.destroy()
        assertEquals(1, received.size)
        assertNull(received.single())

        resolve(listOf(Uri.parse("https://example.com/late.txt")))
        assertEquals(1, received.size)
        assertNull(received.single())
    }

    @Test
    fun secondChooserOnSameViewCancelsPreviousPendingRequest() {
        val resolvers = mutableListOf<(List<Uri>) -> Unit>()
        val web = webView(object : DuskWebViewFileChooserHandler {
            override fun onShowFileChooser(
                acceptTypes: List<String>,
                allowMultiple: Boolean,
                onResult: (List<Uri>) -> Unit,
            ): Boolean {
                resolvers += onResult
                return true
            }
        })
        val (firstCallback, firstReceived) = recordCallback()
        val (secondCallback, secondReceived) = recordCallback()

        assertTrue(web.webChromeClient!!.onShowFileChooser(web, firstCallback, chooserParams()))
        assertTrue(web.webChromeClient!!.onShowFileChooser(web, secondCallback, chooserParams()))
        assertEquals(1, firstReceived.size)
        assertNull("新请求开始时旧请求必须按取消结算", firstReceived.single())
        assertTrue(secondReceived.isEmpty())

        resolvers[0](listOf(Uri.parse("https://example.com/stale.txt")))
        resolvers[1](listOf(Uri.parse("https://example.com/current.txt")))

        assertEquals(1, firstReceived.size)
        assertEquals(1, secondReceived.size)
        assertEquals(listOf("https://example.com/current.txt"), secondReceived.single()!!.map { it.toString() })
    }

    @Test
    fun rebuiltViewUsesIndependentChooserState() {
        val resolvers = mutableListOf<(List<Uri>) -> Unit>()
        val handler = object : DuskWebViewFileChooserHandler {
            override fun onShowFileChooser(
                acceptTypes: List<String>,
                allowMultiple: Boolean,
                onResult: (List<Uri>) -> Unit,
            ): Boolean {
                resolvers += onResult
                return true
            }
        }
        val oldWeb = webView(handler)
        val newWeb = webView(handler)
        val (oldCallback, oldReceived) = recordCallback()
        val (newCallback, newReceived) = recordCallback()

        assertTrue(oldWeb.webChromeClient!!.onShowFileChooser(oldWeb, oldCallback, chooserParams()))
        assertTrue(newWeb.webChromeClient!!.onShowFileChooser(newWeb, newCallback, chooserParams()))
        DuskWebViews.release(oldWeb)

        resolvers[0](listOf(Uri.parse("https://example.com/old.txt")))
        assertEquals(1, oldReceived.size)
        assertNull(oldReceived.single())
        assertTrue(newReceived.isEmpty())

        resolvers[1](listOf(Uri.parse("https://example.com/new.txt")))
        assertEquals(1, newReceived.size)
        assertEquals(listOf("https://example.com/new.txt"), newReceived.single()!!.map { it.toString() })
        DuskWebViews.release(newWeb)
    }

    @Test
    fun replacingChromeClientCancelsPendingChooser() {
        lateinit var resolve: (List<Uri>) -> Unit
        val web = webView(object : DuskWebViewFileChooserHandler {
            override fun onShowFileChooser(
                acceptTypes: List<String>,
                allowMultiple: Boolean,
                onResult: (List<Uri>) -> Unit,
            ): Boolean {
                resolve = onResult
                return true
            }
        })
        val (callback, received) = recordCallback()
        assertTrue(web.webChromeClient!!.onShowFileChooser(web, callback, chooserParams()))

        web.webChromeClient = WebChromeClient()
        assertEquals(1, received.size)
        assertNull(received.single())

        resolve(listOf(Uri.parse("https://example.com/stale.txt")))
        assertEquals(1, received.size)
        assertNull(received.single())
        DuskWebViews.release(web)
    }

    @Test
    fun handlerReturningFalseInvalidatesCapturedCallback() {
        lateinit var resolve: (List<Uri>) -> Unit
        val web = webView(object : DuskWebViewFileChooserHandler {
            override fun onShowFileChooser(
                acceptTypes: List<String>,
                allowMultiple: Boolean,
                onResult: (List<Uri>) -> Unit,
            ): Boolean {
                resolve = onResult
                return false
            }
        })
        val (callback, received) = recordCallback()

        assertFalse(web.webChromeClient!!.onShowFileChooser(web, callback, chooserParams()))
        resolve(listOf(Uri.parse("https://example.com/fallback.txt")))

        assertTrue("宿主未接管后不得再使用已交出的回调", received.isEmpty())
        DuskWebViews.release(web)
    }

    private fun chooserParams(): WebChromeClient.FileChooserParams = object : WebChromeClient.FileChooserParams() {
        override fun getMode(): Int = MODE_OPEN

        override fun getAcceptTypes(): Array<String> = arrayOf("image/*")

        override fun isCaptureEnabled(): Boolean = false

        override fun getTitle(): CharSequence = "选择文件"

        override fun getFilenameHint(): String? = null

        override fun createIntent(): Intent = Intent()
    }
}
