/**
 * @projectName com.lzq.dusk.work
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 20:18
 * @version 2.1.0
 * @description: 断点续传下载 Worker 测试
 *
 * 覆盖「下载到 .part → 复制到目标 Uri → 清理临时文件」的完整链路、
 * 进度数据映射以及服务端失败时的重试与最终失败语义。
 */
package com.lzq.dusk.work

import android.app.Application
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.work.Data
import androidx.work.ListenableWorker
import androidx.work.hasKeyWithValueOfType
import androidx.work.testing.TestListenableWorkerBuilder
import com.lzq.dusk.work.download.DuskDownloadEngine
import com.lzq.dusk.work.download.DuskDownloadWorker
import com.lzq.dusk.work.runtime.DuskWorkRuntime
import com.lzq.dusk.work.runtime.WorkConfig
import java.io.File
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DuskDownloadWorkerTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private lateinit var application: Application
    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        DuskWorkRuntime.reset()
        application = ApplicationProvider.getApplicationContext()
        // 进度通知在 Robolectric 下没有真实前台服务，单独用 DuskWorkNotificationsTest 断言。
        DuskWorkRuntime.install(WorkConfig().apply { progressNotificationEnabled = false }.snapshot(), application)
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
        DuskWorkRuntime.reset()
    }

    @Test
    fun downloadsPartFileThenCopiesToTargetAndCleansUp() = runBlocking {
        val body = "dusk-work-download-payload"
        server.enqueue(MockResponse().setBody(body))
        val url = server.url("/file.bin").toString()
        val target = File(temporaryFolder.newFolder("target"), "result.bin")

        val result = worker(url, Uri.fromFile(target), attempt = 0).doWork()

        assertTrue("下载成功应返回成功结果", result is ListenableWorker.Result.Success)
        assertEquals("目标文件内容必须完整", body, target.readText())
        assertEquals(1L, result.outputData.getLong(DuskDownloadWorker.PROGRESS_KEY, -1L))
        assertEquals(1L, result.outputData.getLong(DuskDownloadWorker.TOTAL_KEY, -1L))
        assertFalse("完成后必须删除 .part 临时文件", partFileOf(url, Uri.fromFile(target)).exists())
    }

    @Test
    fun progressDataCarriesDownloadedAndTotalBytes() {
        val data = worker("https://example.com/a.bin", Uri.EMPTY, attempt = 0).progressData(42L, 100L)

        assertEquals(42L, data.getLong(DuskDownloadWorker.PROGRESS_KEY, -1L))
        assertEquals(100L, data.getLong(DuskDownloadWorker.TOTAL_KEY, -1L))
    }

    @Test
    fun progressDataOmitsTotalWhenLengthIsUnknown() {
        val data = worker("https://example.com/a.bin", Uri.EMPTY, attempt = 0).progressData(42L, null)

        assertEquals(42L, data.getLong(DuskDownloadWorker.PROGRESS_KEY, -1L))
        assertFalse("长度未知时不得写入总量键", data.hasKeyWithValueOfType<Long>(DuskDownloadWorker.TOTAL_KEY))
    }

    @Test
    fun serverErrorRetriesWhileRetriesRemain() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(503))
        val url = server.url("/fail.bin").toString()
        val target = File(temporaryFolder.newFolder("retry"), "result.bin")

        val result = worker(url, Uri.fromFile(target), attempt = 0).doWork()

        assertTrue("仍有重试次数时应要求重试", result is ListenableWorker.Result.Retry)
        assertFalse("尚未成功不得写目标文件", target.exists())
    }

    @Test
    fun serverErrorFailsAfterRetriesExhaustedAndCleansPartFile() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(503))
        val url = server.url("/fail.bin").toString()
        val target = File(temporaryFolder.newFolder("failed"), "result.bin")

        val result = worker(url, Uri.fromFile(target), attempt = 3).doWork()

        assertTrue("达到重试上限后应置为失败", result is ListenableWorker.Result.Failure)
        assertTrue(
            result.outputData.getString(DuskDownloadWorker.ERROR_KEY).orEmpty().contains("503"),
        )
        assertFalse("最终失败后不得残留 .part 文件", partFileOf(url, Uri.fromFile(target)).exists())
        assertFalse("最终失败时调用方不应看到半截目标文件", target.exists())
    }

    /** 按 Worker 的入参语义推导 .part 文件，供清理断言使用。 */
    private fun partFileOf(url: String, target: Uri, headers: Map<String, String> = emptyMap(), sha256: String? = null): File =
        DuskDownloadEngine.partFile(application, url, headers, target.toString(), sha256)

    /** 用测试构造器直接驱动 Worker，避免依赖真实调度。 */
    private fun worker(url: String, target: Uri, attempt: Int): DuskDownloadWorker =
        TestListenableWorkerBuilder<DuskDownloadWorker>(application)
            .setInputData(
                Data.Builder()
                    .putString(DuskDownloadWorker.INPUT_URL, url)
                    .putString(DuskDownloadWorker.INPUT_TARGET, target.toString())
                    .putString(DuskDownloadWorker.INPUT_SHA256, null)
                    .putBoolean(DuskDownloadWorker.INPUT_RESUME, true)
                    .build(),
            )
            .setRunAttemptCount(attempt)
            .build()
}
