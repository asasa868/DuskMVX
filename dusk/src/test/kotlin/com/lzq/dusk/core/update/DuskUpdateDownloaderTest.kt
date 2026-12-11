/**
 * @projectName com.lzq.dusk
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 19:00
 * @version 2.1.0
 * @description: HttpURLConnection 默认下载实现测试
 *
 * 通过真实 MockWebServer 覆盖完整写入、HTTP 失败清理、进度单调递增、
 * 回调异常清理与协程取消时断开连接并删除半截文件。
 */
package com.lzq.dusk.core.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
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
import java.io.File
import java.util.concurrent.TimeUnit

class DuskUpdateDownloaderTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private lateinit var server: MockWebServer
    private val downloader = HttpUrlConnectionUpdateDownloader(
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
    fun cancellationDisconnectsAndDeletesPartialFile() = runBlocking {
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
    }
}
