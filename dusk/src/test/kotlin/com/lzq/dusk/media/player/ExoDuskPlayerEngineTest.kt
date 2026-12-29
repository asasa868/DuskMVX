/**
 * @projectName com.lzq.dusk.media
 * @author Lzq
 * @date : Created by Lzq on 2026/12/29
 * @version 2.12.0
 * @description: Exo 媒体数据源网络与请求头行为测试
 *
 * 覆盖默认网络有效调用工厂的容灾与调试改址、显式客户端优先级、认证头透传、
 * 底层调用取消以及网络错误分类。
 */
package com.lzq.dusk.media.player

import android.app.Application
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.media.config.DuskMediaConfig
import com.lzq.dusk.network.failover.DuskFailoverPolicy
import com.lzq.dusk.network.http.DuskNetwork
import com.lzq.dusk.network.http.DuskNetworkDebugHooks
import com.lzq.dusk.network.http.DuskNetworkRuntime
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.ServerSocket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.ResponseBody
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import okio.BufferedSource
import okio.ForwardingSource
import okio.buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ExoDuskPlayerEngineTest {
    private lateinit var application: Application
    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        application = ApplicationProvider.getApplicationContext()
        server = MockWebServer().apply { start() }
        DuskNetworkRuntime.reset()
        DuskNetworkDebugHooks.reset()
    }

    @After
    fun tearDown() {
        DuskNetworkRuntime.reset()
        DuskNetworkDebugHooks.reset()
        server.shutdown()
    }

    @Test
    fun defaultDataSourceUsesNetworkFailoverAndPreservesHeaders() {
        val backup = MockWebServer().apply { start() }
        backup.enqueue(mediaResponse("from-backup"))
        val primary = closedBaseUrl()
        DuskNetworkRuntime.install(
            DuskNetwork.builder()
                .baseUrl(primary)
                .withClient(OkHttpClient())
                .failover(DuskFailoverPolicy(listOf(backup.url("/").toString())))
                .build()
                .configuration,
            null,
        )
        val factory = mediaFactory().apply {
            setDefaultRequestProperties(mapOf("Authorization" to "Bearer failover-token"))
        }

        try {
            val body = readMedia(factory, primary + "video.mp4")

            assertEquals("from-backup", body)
            val request = backup.takeRequest()
            assertEquals("/video.mp4", request.path)
            assertEquals("Bearer failover-token", request.getHeader("Authorization"))
        } finally {
            backup.shutdown()
        }
    }

    @Test
    fun defaultDataSourceUsesDebugBaseUrlOverride() {
        val overrideServer = MockWebServer().apply { start() }
        overrideServer.enqueue(mediaResponse("from-override"))
        server.enqueue(mediaResponse("from-primary"))
        DuskNetworkRuntime.install(
            DuskNetwork.builder()
                .baseUrl(server.url("/").toString())
                .withClient(OkHttpClient())
                .build()
                .configuration,
            null,
        )
        DuskNetworkDebugHooks.baseUrlOverride = overrideServer.url("/").toString()

        try {
            val body = readMedia(mediaFactory(), server.url("/video.mp4").toString())

            assertEquals("from-override", body)
            assertEquals("/video.mp4", overrideServer.takeRequest().path)
            assertEquals("调试改址生效时不得请求主地址", 0, server.requestCount)
        } finally {
            overrideServer.shutdown()
        }
    }

    @Test
    fun explicitClientTakesPriorityOverNetworkEffectiveFactory() {
        val overrideServer = MockWebServer().apply { start() }
        overrideServer.enqueue(mediaResponse("wrong-override"))
        server.enqueue(mediaResponse("from-explicit"))
        DuskNetworkRuntime.install(
            DuskNetwork.builder()
                .baseUrl(server.url("/").toString())
                .withClient(OkHttpClient())
                .build()
                .configuration,
            null,
        )
        DuskNetworkDebugHooks.baseUrlOverride = overrideServer.url("/").toString()
        val explicitClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                chain.proceed(
                    chain.request().newBuilder()
                        .header("X-Explicit-Media-Client", "yes")
                        .build(),
                )
            }
            .build()

        try {
            val body = readMedia(mediaFactory(explicitClient), server.url("/video.mp4").toString())

            assertEquals("from-explicit", body)
            val request = server.takeRequest()
            assertEquals("yes", request.getHeader("X-Explicit-Media-Client"))
            assertEquals("显式客户端不得被调试覆盖绕开", 0, overrideServer.requestCount)
        } finally {
            overrideServer.shutdown()
        }
    }

    @Test
    fun mediaRequestHeadersPassThroughToActualDataSource() {
        server.enqueue(mediaResponse("authorized"))
        DuskNetworkRuntime.install(
            DuskNetwork.builder()
                .baseUrl(server.url("/").toString())
                .withClient(OkHttpClient())
                .build()
                .configuration,
            null,
        )
        val factory = mediaFactory().apply {
            setDefaultRequestProperties(
                mapOf(
                    "Authorization" to "Bearer media-token",
                    "X-Media-Request" to "yes",
                ),
            )
        }

        val body = readMedia(factory, server.url("/auth.mp4").toString())

        assertEquals("authorized", body)
        val request = server.takeRequest()
        assertEquals("Bearer media-token", request.getHeader("Authorization"))
        assertEquals("yes", request.getHeader("X-Media-Request"))
    }

    @Test
    fun interruptingMediaOpenCancelsUnderlyingCall() {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        val callSeen = CountDownLatch(1)
        var call: Call? = null
        val trackingClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                call = chain.call()
                callSeen.countDown()
                chain.proceed(chain.request())
            }
            .build()
        DuskNetworkRuntime.install(
            DuskNetwork.builder()
                .baseUrl(server.url("/").toString())
                .withClient(trackingClient)
                .build()
                .configuration,
            null,
        )
        val dataSource = mediaFactory().createDataSource()
        val worker = Thread {
            try {
                dataSource.open(DataSpec(Uri.parse(server.url("/hang.mp4").toString())))
            } catch (_: IOException) {
                // 中断会由 Media3 转换为 IOException，测试只关心底层 Call 是否取消。
            }
        }.apply { isDaemon = true }

        worker.start()
        assertTrue("媒体请求应已进入调用链", callSeen.await(5, TimeUnit.SECONDS))
        worker.interrupt()
        worker.join(5_000)
        dataSource.close()

        assertFalse("中断后媒体打开线程应退出", worker.isAlive)
        assertTrue("中断媒体打开必须取消底层 Call", call?.isCanceled() == true)
    }

    @Test
    fun mediaNetworkFailureKeepsIOExceptionAndMapsToNetworkError() {
        val primary = closedBaseUrl()
        DuskNetworkRuntime.install(
            DuskNetwork.builder()
                .baseUrl(primary)
                .withClient(OkHttpClient())
                .build()
                .configuration,
            null,
        )
        val dataSource = mediaFactory().createDataSource()

        val error = runCatching {
            dataSource.open(DataSpec(Uri.parse(primary + "video.mp4")))
        }.exceptionOrNull()
        val playbackError = PlaybackException(
            "媒体网络失败",
            error,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
        )

        assertTrue("数据源应抛出 HttpDataSourceException，实际 $error", error is HttpDataSource.HttpDataSourceException)
        assertTrue("底层原因必须保留 IOException，实际 ${error?.cause}", error?.cause is IOException)
        assertEquals(DuskMediaError.NETWORK, DuskMediaErrorMapper.map(playbackError))
    }

    @Test
    fun closingPartiallyReadDataSourceClosesResponseBody() {
        server.enqueue(
            mediaResponse("x".repeat(64 * 1024))
                .throttleBody(1024, 20, TimeUnit.MILLISECONDS),
        )
        val tracking = TrackingResponseClient()
        DuskNetworkRuntime.install(
            DuskNetwork.builder()
                .baseUrl(server.url("/").toString())
                .withClient(tracking.client)
                .build()
                .configuration,
            null,
        )
        val dataSource = mediaFactory().createDataSource()

        val opened = dataSource.open(DataSpec(Uri.parse(server.url("/partial.mp4").toString())))
        assertTrue(opened > 0L || opened == C.LENGTH_UNSET.toLong())
        dataSource.close()

        assertTrue("关闭数据源必须关闭底层响应体", tracking.bodyClosed)
    }

    private fun mediaFactory(okHttpClient: OkHttpClient? = null): DuskMediaHttpDataSourceFactory {
        val config = DuskMediaConfig().apply { this.okHttpClient = okHttpClient }
        return DuskMediaHttpDataSourceFactory(config.snapshot(application))
    }

    private fun readMedia(factory: DuskMediaHttpDataSourceFactory, url: String): String {
        val dataSource = factory.createDataSource()
        val opened = dataSource.open(DataSpec(Uri.parse(url)))
        return try {
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(8 * 1024)
            var remaining = opened
            while (remaining != 0L) {
                val max = if (remaining > 0L) minOf(buffer.size.toLong(), remaining).toInt() else buffer.size
                val read = dataSource.read(buffer, 0, max)
                if (read == -1) break
                output.write(buffer, 0, read)
                if (remaining > 0L) remaining -= read.toLong()
            }
            output.toByteArray().toString(Charsets.UTF_8)
        } finally {
            dataSource.close()
        }
    }

    private fun mediaResponse(body: String): MockResponse =
        MockResponse()
            .setHeader("Content-Type", "application/octet-stream")
            .setBody(body)

    private fun closedBaseUrl(): String {
        val port = ServerSocket(0).use { it.localPort }
        return "http://127.0.0.1:$port/"
    }

    private class TrackingResponseClient {
        @Volatile
        var bodyClosed: Boolean = false

        val client: OkHttpClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val response = chain.proceed(chain.request())
                val original = response.body
                val trackedSource = object : ForwardingSource(original.source()) {
                    override fun close() {
                        bodyClosed = true
                        super.close()
                    }
                }
                val trackedBody = object : ResponseBody() {
                    private val source: BufferedSource = trackedSource.buffer()

                    override fun contentType() = original.contentType()

                    override fun contentLength(): Long = original.contentLength()

                    override fun source(): BufferedSource = source
                }
                response.newBuilder().body(trackedBody).build()
            }
            .build()
    }
}
