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
import com.lzq.dusk.work.download.DuskDownloadEngine
import com.lzq.dusk.work.runtime.DuskWorkException
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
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
        assertTrue("异常信息应说明校验失败", error?.message?.contains("SHA-256") == true)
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
        assertTrue("异常信息应包含响应码", error?.message?.contains("503") == true)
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
}
