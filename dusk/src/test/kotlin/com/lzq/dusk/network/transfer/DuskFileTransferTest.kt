/**
 * @projectName com.lzq.dusk.network
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 21:15
 * @version 2.0.0
 * @description: 流式下载与上传行为测试
 *
 * 覆盖完整下载的原子替换、取消后清理半截文件、以及上传进度与完成事件。
 */
package com.lzq.dusk.network.transfer

import com.lzq.dusk.network.failover.DuskFailoverPolicy
import com.lzq.dusk.network.http.DuskNetwork
import com.lzq.dusk.network.http.DuskNetworkDebugHooks
import java.net.ServerSocket
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import okio.BufferedSink
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.TimeUnit

class DuskFileTransferTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private lateinit var server: MockWebServer
    private lateinit var client: OkHttpClient

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        client = OkHttpClient.Builder()
            .connectTimeout(2, TimeUnit.SECONDS)
            .readTimeout(2, TimeUnit.SECONDS)
            .build()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun uploadKeepsDuplexFlagOfWrappedBody() = runBlocking {
        var observed: Boolean? = null
        val intercepting = OkHttpClient.Builder()
            .addInterceptor { chain ->
                observed = chain.request().body?.isDuplex()
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body("{}".toResponseBody())
                    .build()
            }
            .build()
        val duplex = object : RequestBody() {
            override fun contentType() = "application/octet-stream".toMediaType()

            override fun isDuplex(): Boolean = true

            override fun writeTo(sink: BufferedSink) {
                sink.writeUtf8("duplex-body")
            }
        }

        DuskFileTransfer(intercepting).upload(
            Request.Builder().url("https://example.com/upload").post(duplex).build(),
        ).toList()

        assertTrue("包装后的请求体必须保留 duplex 标记", observed == true)
    }

    @Test
    fun downloadWritesTargetAtomicallyAndLeavesNoPartFile() = runBlocking {
        server.enqueue(MockResponse().setBody("hello world"))
        val directory = temporaryFolder.newFolder("download")
        val target = File(directory, "result.txt")

        val progress = DuskFileTransfer(client).download(
            Request.Builder().url(server.url("/file")).build(),
            target,
        ).toList()

        assertEquals("hello world", target.readText())
        assertFalse(File(directory, "result.txt.part").exists())
        assertEquals(listOf(target), directory.listFiles()!!.toList())
        assertEquals(DuskTransferProgress(11L, 11L, true), progress.last())
        assertTrue(progress.any { !it.done && it.bytesTransferred > 0L })
    }

    @Test
    fun cancelledDownloadDeletesPartFileAndNeverPublishesTarget() = runBlocking {
        server.enqueue(
            MockResponse()
                .setBody("z".repeat(64 * 1024))
                .throttleBody(8, 50, TimeUnit.MILLISECONDS),
        )
        val directory = temporaryFolder.newFolder("cancelled")
        val target = File(directory, "partial.bin")

        val collected = DuskFileTransfer(client).download(
            Request.Builder().url(server.url("/file")).build(),
            target,
        ).take(1).toList()

        assertEquals(1, collected.size)
        val deadline = System.currentTimeMillis() + 3_000
        while (File(directory, "partial.bin.part").exists() && System.currentTimeMillis() < deadline) {
            Thread.sleep(20)
        }
        assertFalse("取消后必须删除临时文件", File(directory, "partial.bin.part").exists())
        assertFalse("取消后不得发布目标文件", target.exists())
        assertTrue(directory.listFiles()!!.isEmpty())
    }

    @Test
    fun uploadReportsProgressAndCompletion() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200))
        val payload = "payload".toRequestBody()

        val progress = DuskFileTransfer(client).upload(
            Request.Builder().url(server.url("/upload")).post(payload).build(),
        ).toList()

        assertEquals(DuskTransferProgress(7L, 7L, true), progress.last())
        assertEquals("payload", server.takeRequest().body.readUtf8())
    }

    @Test
    fun concurrentDownloadsToSameTargetDoNotInterleave() = runBlocking {
        val slowBody = "S".repeat(128 * 1024)
        val fastBody = "F".repeat(96 * 1024)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.path) {
                "/slow" -> MockResponse().setBody(slowBody).throttleBody(8 * 1024, 10, TimeUnit.MILLISECONDS)
                "/fast" -> MockResponse().setBody(fastBody).throttleBody(8 * 1024, 2, TimeUnit.MILLISECONDS)
                else -> MockResponse().setResponseCode(404)
            }
        }
        val directory = temporaryFolder.newFolder("concurrent")
        val target = File(directory, "result.bin")
        val transfer = DuskFileTransfer(client)

        // 两路的长度和内容都不同，用于核对最终文件和各自的完成进度。
        val jobs = mutableListOf<Deferred<List<DuskTransferProgress>>>()
        jobs += async(Dispatchers.IO) {
            transfer.download(Request.Builder().url(server.url("/slow")).build(), target).toList()
        }
        delay(60)
        jobs += async(Dispatchers.IO) {
            transfer.download(Request.Builder().url(server.url("/fast")).build(), target).toList()
        }
        jobs.awaitAll()

        val content = target.readText()
        assertTrue("并发下载同一目标后必须是其中一路的完整内容", content == slowBody || content == fastBody)
        assertTrue("两路都必须完整结束", jobs.all { it.await().last().done })
        assertFalse("完成后不得残留临时文件", File(directory, "result.bin.part").exists())
        assertEquals(listOf(target), directory.listFiles()!!.toList())
        assertEquals(slowBody.length.toLong(), jobs[0].await().last().bytesTransferred)
        assertEquals(fastBody.length.toLong(), jobs[1].await().last().bytesTransferred)
    }

    @Test
    fun networkBackedDownloadUsesFailoverBackupWhenPrimaryIsDown() = runBlocking {
        server.enqueue(MockResponse().setBody("backup-file"))
        val primary = closedBaseUrl()
        val network = DuskNetwork.builder()
            .baseUrl(primary)
            .withClient(client)
            .failover(DuskFailoverPolicy(listOf(server.url("/").toString())))
            .build()
        val directory = temporaryFolder.newFolder("failover-download")
        val target = File(directory, "result.txt")

        DuskFileTransfer(network).download(
            Request.Builder().url(primary + "file").build(),
            target,
        ).toList()

        assertEquals("backup-file", target.readText())
        assertEquals("/file", server.takeRequest().path)
    }

    @Test
    fun networkBackedDownloadUsesDebugBaseUrlOverride() = runBlocking {
        val overrideServer = MockWebServer().apply { start() }
        overrideServer.enqueue(MockResponse().setBody("override-file"))
        try {
            val network = DuskNetwork.builder()
                .baseUrl(server.url("/").toString())
                .withClient(client)
                .build()
            DuskNetworkDebugHooks.baseUrlOverride = overrideServer.url("/").toString()
            val directory = temporaryFolder.newFolder("override-download")
            val target = File(directory, "result.txt")

            DuskFileTransfer(network).download(
                Request.Builder().url(server.url("/file")).build(),
                target,
            ).toList()

            assertEquals("override-file", target.readText())
            assertEquals("/file", overrideServer.takeRequest().path)
            assertEquals("覆盖生效时不得请求主地址", 0, server.requestCount)
        } finally {
            DuskNetworkDebugHooks.reset()
            overrideServer.shutdown()
        }
    }

    private fun closedBaseUrl(): String {
        val port = ServerSocket(0).use { it.localPort }
        return "http://127.0.0.1:$port/"
    }
}
