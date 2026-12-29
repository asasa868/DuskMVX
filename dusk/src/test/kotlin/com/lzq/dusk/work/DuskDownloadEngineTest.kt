/**
 * @projectName com.lzq.dusk.work
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 20:02
 * @version 2.1.0
 * @description: 断点续传下载实现测试
 *
 * 通过真实 MockWebServer 覆盖 206 续传、200 回退、416 重下、SHA-256 校验失败清理、
 * 普通失败保留半成品、协程取消清理、进度单调递增与宿主自定义客户端生效。
 */
package com.lzq.dusk.work

import com.lzq.dusk.Dusk
import com.lzq.dusk.network.failover.DuskFailoverPolicy
import com.lzq.dusk.network.http.DuskNetworkDebugHooks
import com.lzq.dusk.network.http.DuskNetworkOptions
import com.lzq.dusk.network.http.DuskNetworkRuntime
import com.lzq.dusk.work.download.DuskDownloadEngine
import com.lzq.dusk.work.download.deletePartFile
import com.lzq.dusk.work.runtime.DuskWorkException
import java.io.File
import java.net.ServerSocket
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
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

class DuskDownloadEngineTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private lateinit var server: MockWebServer

    private val engine = DuskDownloadEngine(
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
    fun resumesFromExistingPartFileWithRangeHeader() = runBlocking {
        val body = "0123456789abcdef".toByteArray()
        val part = File(temporaryFolder.newFolder("resume"), "payload.part")
        part.writeBytes(body.copyOfRange(0, 6))
        server.enqueue(
            MockResponse()
                .setResponseCode(206)
                .setHeader("Content-Range", "bytes 6-15/16")
                .setBody(String(body.copyOfRange(6, body.size))),
        )
        val progress = mutableListOf<Long>()

        engine.download(server.url("/file").toString(), part, emptyMap(), resume = true, expectedSha256 = null) { done, _ ->
            progress += done
        }

        assertEquals("续传必须带 Range 头", "bytes=6-", server.takeRequest().getHeader("Range"))
        assertArrayEquals("续传后内容必须与服务端完整内容一致", body, part.readBytes())
        assertEquals("续传进度应从已有长度开始", 6L, progress.first())
        assertEquals("最后一次进度应等于文件长度", body.size.toLong(), progress.last())
        assertEquals("进度必须单调递增", progress.sorted(), progress)
    }

    @Test
    fun fallsBackToFullRewriteWhenServerIgnoresRange() = runBlocking {
        val body = "full-body-content".toByteArray()
        val part = File(temporaryFolder.newFolder("fallback"), "payload.part")
        part.writeBytes("stale".toByteArray())
        server.enqueue(MockResponse().setResponseCode(200).setBody(String(body)))

        engine.download(server.url("/file").toString(), part, emptyMap(), resume = true, expectedSha256 = null) { _, _ -> }

        assertEquals("仍需发送 Range 头尝试续传", "bytes=5-", server.takeRequest().getHeader("Range"))
        assertArrayEquals("服务端返回 200 时必须整体重写，不得拼接旧内容", body, part.readBytes())
    }

    @Test
    fun restartsFromScratchWhenRangeIsNotSatisfiable() = runBlocking {
        val body = "fresh-content".toByteArray()
        val part = File(temporaryFolder.newFolder("restart"), "payload.part")
        part.writeBytes("outdated".toByteArray())
        server.enqueue(MockResponse().setResponseCode(416))
        server.enqueue(MockResponse().setResponseCode(200).setBody(String(body)))

        engine.download(server.url("/file").toString(), part, emptyMap(), resume = true, expectedSha256 = null) { _, _ -> }

        assertEquals("第一次请求应尝试续传", "bytes=8-", server.takeRequest().getHeader("Range"))
        assertEquals("第二次请求必须从头下载", null, server.takeRequest().getHeader("Range"))
        assertArrayEquals(body, part.readBytes())
    }

    @Test
    fun verifiesSha256AndDeletesCorruptedPartFile() = runBlocking {
        server.enqueue(MockResponse().setBody("payload"))
        val part = File(temporaryFolder.newFolder("sha-mismatch"), "payload.part")

        val error = runCatching {
            engine.download(
                server.url("/file").toString(),
                part,
                emptyMap(),
                resume = true,
                expectedSha256 = "0".repeat(64),
            ) { _, _ -> }
        }.exceptionOrNull()

        assertTrue("校验失败应抛出后台能力异常", error is DuskWorkException)
        val workError = error as DuskWorkException
        assertEquals("dusk_error_download_sha256_mismatch", workError.errorKey.value)
        assertTrue(workError.message.orEmpty().contains("0".repeat(64)))
        assertFalse("校验失败不得保留文件", part.exists())
    }

    @Test
    fun acceptsMatchingSha256AndKeepsPartFile() = runBlocking {
        val body = "verified-payload"
        server.enqueue(MockResponse().setBody(body))
        val part = File(temporaryFolder.newFolder("sha-match"), "payload.part")
        val digest = MessageDigest.getInstance("SHA-256").digest(body.toByteArray())
            .joinToString(separator = "") { byte -> "%02x".format(byte) }

        val result = engine.download(
            server.url("/file").toString(),
            part,
            emptyMap(),
            resume = true,
            expectedSha256 = digest.uppercase(),
        ) { _, _ -> }

        assertEquals("校验通过后应返回同一个 .part 文件", part, result)
        assertEquals(body, part.readText())
    }

    @Test
    fun keepsPartFileForNextAttemptWhenServerFails() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(503))
        val part = File(temporaryFolder.newFolder("http-error"), "payload.part")
        part.writeBytes("already-downloaded".toByteArray())

        val error = runCatching {
            engine.download(server.url("/file").toString(), part, emptyMap(), resume = true, expectedSha256 = null) { _, _ -> }
        }.exceptionOrNull()

        assertTrue(error is DuskWorkException)
        val workError = error as DuskWorkException
        assertEquals("dusk_error_update_download_failed_http", workError.errorKey.value)
        assertTrue("异常信息应包含响应码", workError.message.orEmpty().contains("503"))
        assertEquals("普通失败必须保留半成品供下次续传", "already-downloaded", part.readText())
    }

    @Test
    fun usesHostProvidedClientForDownload() = runBlocking {
        server.enqueue(MockResponse().setBody("custom-client"))
        val part = File(temporaryFolder.newFolder("custom-client"), "payload.part")
        val custom = OkHttpClient.Builder()
            .addInterceptor { chain ->
                chain.proceed(chain.request().newBuilder().header("X-Dusk-Test", "custom").build())
            }
            .build()
        val customEngine = DuskDownloadEngine(
            clientProvider = { custom },
            connectTimeoutMillis = 5_000,
            readTimeoutMillis = 5_000,
        )

        customEngine.download(server.url("/file").toString(), part, emptyMap(), resume = true, expectedSha256 = null) { _, _ -> }

        assertEquals("必须使用宿主提供的客户端", "custom", server.takeRequest().getHeader("X-Dusk-Test"))
    }

    @Test
    fun concurrentDownloadsOfSamePartFileAreSerialized() = runBlocking {
        val body = "a".repeat(64 * 1024)
        server.enqueue(MockResponse().setBody(body).throttleBody(8 * 1024, 20, TimeUnit.MILLISECONDS))
        server.enqueue(MockResponse().setBody(body).throttleBody(8 * 1024, 20, TimeUnit.MILLISECONDS))
        val part = File(temporaryFolder.newFolder("concurrent"), "payload.part")
        val events = java.util.Collections.synchronizedList(mutableListOf<String>())

        val first = launch(Dispatchers.IO) {
            engine.download(server.url("/file").toString(), part, emptyMap(), resume = true, expectedSha256 = null) { _, _ ->
                events += "first"
            }
        }
        val second = launch(Dispatchers.IO) {
            engine.download(server.url("/file").toString(), part, emptyMap(), resume = true, expectedSha256 = null) { _, _ ->
                events += "second"
            }
        }
        first.join()
        second.join()

        assertEquals("并发写同一 .part 后内容必须完整", body.length.toLong(), part.length())
        // 未串行时两路进度会交替出现；串行后事件按任务分段连续。
        val runs = events.toList().fold(mutableListOf<String>()) { acc, event ->
            if (acc.lastOrNull() != event) acc += event
            acc
        }
        assertEquals("同一 .part 的并发下载必须串行执行，实际进度序列：$runs", 2, runs.size)
        assertEquals("使用结束的 part 锁条目必须回收", 0, DuskDownloadEngine.activePartLockCount())
    }

    @Test
    fun rejectsPartialResponseWithMismatchedContentRangeWithoutAppending() = runBlocking {
        val body = "0123456789extra".toByteArray()
        val part = File(temporaryFolder.newFolder("range-mismatch"), "payload.part")
        part.writeBytes(body.copyOfRange(0, 6))
        server.enqueue(
            MockResponse()
                .setResponseCode(206)
                .setHeader("Content-Range", "bytes 0-9/16")
                .setBody(String(body.copyOfRange(0, 10))),
        )

        val error = runCatching {
            engine.download(server.url("/file").toString(), part, emptyMap(), resume = true, expectedSha256 = null) { _, _ -> }
        }.exceptionOrNull()

        assertTrue("206 起始偏移不匹配必须失败", error is DuskWorkException)
        assertEquals("dusk_error_download_range_start_mismatch", (error as DuskWorkException).errorKey.value)
        assertTrue("异常信息应保留期望和实际偏移：${error.message}", error.message.orEmpty().contains("6"))
        assertArrayEquals("失败时不得把错误响应拼到旧半成品后", body.copyOfRange(0, 6), part.readBytes())
    }

    @Test
    fun rejectsPartialResponseWithoutContentRange() = runBlocking {
        val body = "0123456789abcdef".toByteArray()
        val part = File(temporaryFolder.newFolder("no-range-header"), "payload.part")
        part.writeBytes(body.copyOfRange(0, 6))
        server.enqueue(
            MockResponse()
                .setResponseCode(206)
                .setBody(String(body.copyOfRange(6, body.size))),
        )

        val error = runCatching {
            engine.download(server.url("/file").toString(), part, emptyMap(), resume = true, expectedSha256 = null) { _, _ -> }
        }.exceptionOrNull()

        assertTrue("206 缺少 Content-Range 必须失败", error is DuskWorkException)
        assertArrayEquals("失败时旧半成品保持不变", body.copyOfRange(0, 6), part.readBytes())
    }

    @Test
    fun rejectsPartialResponseWithMalformedContentRange() = runBlocking {
        val body = "0123456789abcdef".toByteArray()
        val invalidHeaders = listOf(
            "items 6-15/16",
            "bytes 6-15/10",
            "bytes 15-6/16",
            "bytes a-b/16",
        )
        invalidHeaders.forEachIndexed { index, header ->
            val part = File(temporaryFolder.newFolder("bad-range-$index"), "payload.part")
            part.writeBytes(body.copyOfRange(0, 6))
            server.enqueue(
                MockResponse()
                    .setResponseCode(206)
                    .setHeader("Content-Range", header)
                    .setBody(String(body.copyOfRange(6, body.size))),
            )

            val error = runCatching {
                engine.download(server.url("/file").toString(), part, emptyMap(), resume = true, expectedSha256 = null) { _, _ -> }
            }.exceptionOrNull()

            assertTrue("非法 Content-Range($header) 必须失败", error is DuskWorkException)
            assertArrayEquals("非法响应不得改动半成品：$header", body.copyOfRange(0, 6), part.readBytes())
        }
    }

    @Test
    fun acceptsPartialResponseWithUnknownTotal() = runBlocking {
        val body = "0123456789abcdef".toByteArray()
        val part = File(temporaryFolder.newFolder("range-star"), "payload.part")
        part.writeBytes(body.copyOfRange(0, 6))
        server.enqueue(
            MockResponse()
                .setResponseCode(206)
                .setHeader("Content-Range", "bytes 6-15/*")
                .setBody(String(body.copyOfRange(6, body.size))),
        )

        engine.download(server.url("/file").toString(), part, emptyMap(), resume = true, expectedSha256 = null) { _, _ -> }

        assertArrayEquals("总量未知时仍按区间长度校验并拼接正确", body, part.readBytes())
    }

    @Test
    fun cancellationUnblocksBlockedResponseBeforeReadTimeout() = runBlocking {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        val slowEngine = DuskDownloadEngine(connectTimeoutMillis = 5_000, readTimeoutMillis = 3_000)
        val part = File(temporaryFolder.newFolder("cancel-blocked"), "payload.part")
        val job = launch(Dispatchers.IO) {
            slowEngine.download(server.url("/file").toString(), part, emptyMap(), resume = true, expectedSha256 = null) { _, _ -> }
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
        assertFalse("取消后不得残留半截文件", part.exists())
    }

    @Test
    fun deletePartFileReportsFailureForUndeletablePath() {
        val dir = temporaryFolder.newFolder("undeletable")
        File(dir, "child").writeText("x")

        assertFalse("非空目录无法删除时必须返回失败以便记录日志", deletePartFile(dir, "测试清理失败"))
    }

    @Test
    fun cancellationDeletesPartialFile() = runBlocking {
        server.enqueue(
            MockResponse()
                .setBody("z".repeat(128 * 1024))
                .throttleBody(8, 20, TimeUnit.MILLISECONDS),
        )
        val part = File(temporaryFolder.newFolder("cancel"), "payload.part")
        val job = launch(Dispatchers.IO) {
            engine.download(server.url("/file").toString(), part, emptyMap(), resume = true, expectedSha256 = null) { _, _ -> }
        }

        val deadline = System.currentTimeMillis() + 5_000
        while ((!part.exists() || part.length() == 0L) && System.currentTimeMillis() < deadline) {
            delay(10)
        }
        assertTrue("取消前应已开始写入", part.exists() && part.length() > 0L)

        job.cancel()
        job.join()

        assertFalse("取消后不得残留半截文件", part.exists())
    }

    @Test
    fun usesFailoverBackupFromNetworkRuntime() = runBlocking {
        val primary = closedBaseUrl()
        DuskNetworkRuntime.install(
            DuskNetworkOptions(baseUrl = primary).apply {
                failover = DuskFailoverPolicy(listOf(server.url("/").toString()))
            },
            null,
        )
        try {
            server.enqueue(MockResponse().setBody("failover-payload"))
            val part = File(temporaryFolder.newFolder("failover"), "payload.part")

            engine.download(primary + "file", part, emptyMap(), resume = true, expectedSha256 = null) { _, _ -> }

            assertEquals("failover-payload", part.readText())
            assertEquals("/file", server.takeRequest().path)
        } finally {
            DuskNetworkRuntime.reset()
        }
    }

    @Test
    fun usesDebugBaseUrlOverrideFromNetworkRuntime() = runBlocking {
        DuskNetworkRuntime.install(DuskNetworkOptions(baseUrl = server.url("/").toString()), null)
        val overrideServer = MockWebServer().apply { start() }
        overrideServer.enqueue(MockResponse().setBody("override-payload"))
        try {
            DuskNetworkDebugHooks.baseUrlOverride = overrideServer.url("/").toString()
            val part = File(temporaryFolder.newFolder("override"), "payload.part")

            engine.download(server.url("/file").toString(), part, emptyMap(), resume = true, expectedSha256 = null) { _, _ -> }

            assertEquals("override-payload", part.readText())
            assertEquals("/file", overrideServer.takeRequest().path)
            assertEquals("覆盖生效时不得请求主地址", 0, server.requestCount)
        } finally {
            DuskNetworkDebugHooks.reset()
            overrideServer.shutdown()
            DuskNetworkRuntime.reset()
        }
    }

    private fun closedBaseUrl(): String {
        val port = ServerSocket(0).use { it.localPort }
        return "http://127.0.0.1:$port/"
    }
}
