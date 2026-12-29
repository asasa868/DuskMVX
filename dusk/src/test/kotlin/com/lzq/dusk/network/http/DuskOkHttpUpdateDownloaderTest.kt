/**
 * @projectName com.lzq.dusk.network
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 22:35
 * @version 2.1.0
 * @description: OkHttp 安装包下载实现测试
 *
 * 通过真实 MockWebServer 覆盖完整写入与进度单调、总长度上报、非 2xx 抛错并清理、
 * 回调异常清理、协程取消时取消请求并删除半截文件、非法地址校验。
 */
package com.lzq.dusk.network.http

import com.lzq.dusk.core.update.DuskUpdateError
import com.lzq.dusk.core.update.DuskUpdateException
import com.lzq.dusk.network.failover.DuskFailoverPolicy
import java.net.ServerSocket
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.TimeUnit

class DuskOkHttpUpdateDownloaderTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private lateinit var server: MockWebServer
    private val downloader = DuskOkHttpUpdateDownloader(
        clientProvider = { OkHttpClient() },
        connectTimeoutMillis = 5_000,
        readTimeoutMillis = 5_000,
    )

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun downloadWritesCompleteFileAndReportsMonotonicProgress() = runBlocking {
        val body = "dusk-update-payload".repeat(8_000)
        server.enqueue(MockResponse().setBody(body))
        val target = File(temporaryFolder.newFolder("success"), "app.apk")
        val progress = mutableListOf<Long>()

        downloader.download(server.url("/app.apk").toString(), target) { downloaded, total ->
            progress += downloaded
            assertEquals("总长度应与响应体一致", body.toByteArray().size.toLong(), total)
        }

        assertArrayEquals("下载内容必须与响应体完全一致", body.toByteArray(), target.readBytes())
        assertEquals("最后一次进度应等于文件长度", body.toByteArray().size.toLong(), progress.last())
        assertEquals("进度必须单调递增", progress.sorted(), progress)
    }

    @Test
    fun reportsNullTotalWhenServerOmitsContentLength() = runBlocking {
        val body = "chunked-update-payload"
        server.enqueue(MockResponse().setChunkedBody(body, 4))
        val target = File(temporaryFolder.newFolder("chunked"), "app.apk")
        val totals = mutableListOf<Long?>()

        downloader.download(server.url("/app.apk").toString(), target) { _, total ->
            totals += total
        }

        assertTrue("必须上报过进度", totals.isNotEmpty())
        assertTrue("长度未知时总量必须为空", totals.all { it == null })
        assertEquals(body, target.readText())
    }

    @Test
    fun httpErrorFailsWithDownloadReasonAndDeletesTarget() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(503))
        val target = File(temporaryFolder.newFolder("http-error"), "app.apk")

        val error = runCatching {
            downloader.download(server.url("/app.apk").toString(), target) { _, _ -> }
        }.exceptionOrNull()

        assertTrue("应抛出更新异常", error is DuskUpdateException)
        assertEquals("HTTP 错误应归类为下载失败", DuskUpdateError.DOWNLOAD_FAILED, (error as DuskUpdateException).reason)
        assertFalse("失败后不得留下文件", target.exists())
    }

    @Test
    fun invalidUrlFailsWithDownloadReason() = runBlocking {
        val target = File(temporaryFolder.newFolder("invalid-url"), "app.apk")

        val error = runCatching {
            downloader.download("not-a-valid-url", target) { _, _ -> }
        }.exceptionOrNull()

        assertTrue("地址非法应抛出更新异常", error is DuskUpdateException)
        assertEquals(DuskUpdateError.DOWNLOAD_FAILED, (error as DuskUpdateException).reason)
        assertFalse("失败后不得留下文件", target.exists())
    }

    @Test
    fun progressCallbackFailureFailsAndDeletesTarget() = runBlocking {
        server.enqueue(MockResponse().setBody("payload"))
        val target = File(temporaryFolder.newFolder("callback-error"), "app.apk")

        val error = runCatching {
            downloader.download(server.url("/app.apk").toString(), target) { _, _ -> error("宿主回调失败") }
        }.exceptionOrNull()

        assertTrue("回调异常应包装为更新异常", error is DuskUpdateException)
        assertEquals(DuskUpdateError.DOWNLOAD_FAILED, (error as DuskUpdateException).reason)
        assertFalse("失败后不得留下文件", target.exists())
    }

    @Test
    fun cancellationCancelsCallAndDeletesPartialFile() = runBlocking {
        server.enqueue(
            MockResponse()
                .setBody("z".repeat(128 * 1024))
                .throttleBody(8, 20, TimeUnit.MILLISECONDS),
        )
        val target = File(temporaryFolder.newFolder("cancel"), "app.apk")
        val job = launch(Dispatchers.IO) {
            downloader.download(server.url("/app.apk").toString(), target) { _, _ -> }
        }

        val deadline = System.currentTimeMillis() + 5_000
        while ((!target.exists() || target.length() == 0L) && System.currentTimeMillis() < deadline) {
            delay(10)
        }
        assertTrue("取消前应已开始写入", target.exists() && target.length() > 0L)

        job.cancel()
        job.join()

        assertFalse("取消后不得残留半截文件", target.exists())
        assertTrue("测试前应已收到请求", server.requestCount >= 1)
    }

    @Test
    fun cancellationUnblocksBlockedResponseBeforeReadTimeout() = runBlocking {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        val slowDownloader = DuskOkHttpUpdateDownloader(
            clientProvider = { OkHttpClient() },
            connectTimeoutMillis = 5_000,
            readTimeoutMillis = 3_000,
        )
        val target = File(temporaryFolder.newFolder("cancel-blocked"), "app.apk")
        val job = launch(Dispatchers.IO) {
            slowDownloader.download(server.url("/app.apk").toString(), target) { _, _ -> }
        }

        val deadline = System.currentTimeMillis() + 2_000
        while (server.requestCount == 0 && System.currentTimeMillis() < deadline) {
            delay(10)
        }
        assertTrue("请求应已到达服务端", server.requestCount >= 1)

        job.cancel()
        val completed = kotlinx.coroutines.withTimeoutOrNull(1_500) {
            job.join()
            true
        } ?: false
        if (!completed) job.join()
        assertTrue("取消必须立即中断阻塞响应，而不是等待读超时", completed)
        assertFalse("取消后不得残留半截文件", target.exists())
    }

    @Test
    fun defaultDownloaderUsesFailoverBackupWhenPrimaryIsDown() = runBlocking {
        val primary = closedBaseUrl()
        DuskNetworkRuntime.install(
            DuskNetworkOptions(baseUrl = primary).apply {
                failover = DuskFailoverPolicy(listOf(server.url("/").toString()))
            },
            null,
        )
        try {
            server.enqueue(MockResponse().setBody("update-from-backup"))
            val target = File(temporaryFolder.newFolder("failover"), "app.apk")

            DuskOkHttpUpdateDownloader().download(primary + "app.apk", target) { _, _ -> }

            assertEquals("update-from-backup", target.readText())
            assertEquals("/app.apk", server.takeRequest().path)
        } finally {
            DuskNetworkRuntime.reset()
        }
    }

    @Test
    fun defaultDownloaderUsesDebugBaseUrlOverride() = runBlocking {
        DuskNetworkRuntime.install(DuskNetworkOptions(baseUrl = server.url("/").toString()), null)
        val overrideServer = MockWebServer().apply { start() }
        overrideServer.enqueue(MockResponse().setBody("update-from-override"))
        try {
            DuskNetworkDebugHooks.baseUrlOverride = overrideServer.url("/").toString()
            val target = File(temporaryFolder.newFolder("override"), "app.apk")

            DuskOkHttpUpdateDownloader().download(server.url("/app.apk").toString(), target) { _, _ -> }

            assertEquals("update-from-override", target.readText())
            assertEquals("/app.apk", overrideServer.takeRequest().path)
            assertEquals("覆盖生效时不得请求主地址", 0, server.requestCount)
        } finally {
            DuskNetworkDebugHooks.reset()
            overrideServer.shutdown()
            DuskNetworkRuntime.reset()
        }
    }

    @Test
    fun crossProtocolRedirectIsNotFollowedAndFailsAsDownloadError() = runBlocking {
        val httpsServer = httpsServer()
        try {
            httpsServer.enqueue(
                MockResponse()
                    .setResponseCode(302)
                    .setHeader("Location", server.url("/app.apk").toString()),
            )
            val target = File(temporaryFolder.newFolder("cross-protocol"), "app.apk")

            val error = runCatching {
                tlsDownloader().download(httpsServer.url("/app.apk").toString(), target) { _, _ -> }
            }.exceptionOrNull()

            assertTrue("https→http 重定向不得跟随，应按下载失败处理", error is DuskUpdateException)
            val updateError = error as DuskUpdateException
            assertEquals(DuskUpdateError.DOWNLOAD_FAILED, updateError.reason)
            assertEquals("dusk_error_update_download_failed_http", updateError.errorKey.value)
            assertTrue("失败原因应指向未跟随的 302 响应", updateError.message.orEmpty().contains("302"))
            assertEquals("明文地址不得收到任何请求", 0, server.requestCount)
            assertFalse("失败后不得留下文件", target.exists())
        } finally {
            httpsServer.shutdown()
        }
    }

    @Test
    fun sameProtocolRedirectIsStillFollowed() = runBlocking {
        val httpsServer = httpsServer()
        try {
            httpsServer.enqueue(
                MockResponse()
                    .setResponseCode(302)
                    .setHeader("Location", httpsServer.url("/final/app.apk").toString()),
            )
            httpsServer.enqueue(MockResponse().setBody("https-redirected-payload"))
            val target = File(temporaryFolder.newFolder("same-protocol"), "app.apk")

            tlsDownloader().download(httpsServer.url("/app.apk").toString(), target) { _, _ -> }

            assertEquals("同协议重定向必须照常跟随并写入最终内容", "https-redirected-payload", target.readText())
            assertEquals("/app.apk", httpsServer.takeRequest().path)
            assertEquals("/final/app.apk", httpsServer.takeRequest().path)
        } finally {
            httpsServer.shutdown()
        }
    }

    private fun httpsServer(): MockWebServer = MockWebServer().apply {
        useHttps(DuskUpdateRedirectTls.serverSocketFactory(), false)
        start()
    }

    private fun tlsDownloader(): DuskOkHttpUpdateDownloader = DuskOkHttpUpdateDownloader(
        clientProvider = {
            OkHttpClient.Builder()
                .sslSocketFactory(
                    DuskUpdateRedirectTls.sslContext().socketFactory,
                    DuskUpdateRedirectTls.clientTrustManager(),
                )
                .build()
        },
        connectTimeoutMillis = 5_000,
        readTimeoutMillis = 5_000,
    )

    private fun closedBaseUrl(): String {
        val port = ServerSocket(0).use { it.localPort }
        return "http://127.0.0.1:$port/"
    }
}
