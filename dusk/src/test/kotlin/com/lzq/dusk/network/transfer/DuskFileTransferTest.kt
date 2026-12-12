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
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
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
}
