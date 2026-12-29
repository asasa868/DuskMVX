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
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.i18n.DuskErrorKey
import com.lzq.dusk.core.i18n.DuskErrorText
import com.lzq.dusk.work.download.DuskDownloadEngine
import com.lzq.dusk.work.download.DuskDownloadProgressThrottle
import com.lzq.dusk.work.download.DuskDownloadRequest
import com.lzq.dusk.work.download.DuskDownloadWorker
import com.lzq.dusk.work.download.DuskTargetCopier
import com.lzq.dusk.work.download.redactDownloadUrl
import com.lzq.dusk.work.runtime.DuskWorkException
import com.lzq.dusk.work.runtime.DuskWorkRuntime
import com.lzq.dusk.work.runtime.WorkConfig
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.OutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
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
    fun missingDownloadUrlOrTargetUsesLocalizedFailureData() = runBlocking {
        DuskContainer.reset()
        val missingUrl = TestListenableWorkerBuilder<DuskDownloadWorker>(application)
            .setInputData(Data.EMPTY)
            .build()
            .doWork() as ListenableWorker.Result.Failure
        assertEquals(
            DuskErrorText.resolve(
                application,
                DuskErrorKey("dusk_error_work_download_missing_download_url"),
            ),
            missingUrl.outputData.getString(DuskDownloadWorker.ERROR_KEY),
        )

        val missingTarget = TestListenableWorkerBuilder<DuskDownloadWorker>(application)
            .setInputData(
                Data.Builder()
                    .putString(DuskDownloadWorker.INPUT_URL, "https://example.com/a.bin")
                    .build(),
            )
            .build()
            .doWork() as ListenableWorker.Result.Failure
        assertEquals(
            DuskErrorText.resolve(
                application,
                DuskErrorKey("dusk_error_work_download_missing_target_uri"),
            ),
            missingTarget.outputData.getString(DuskDownloadWorker.ERROR_KEY),
        )

        DuskContainer.current().appearanceController.setAppLocales(listOf("zh-CN"))
        val zh = TestListenableWorkerBuilder<DuskDownloadWorker>(application)
            .setInputData(Data.EMPTY)
            .build()
            .doWork() as ListenableWorker.Result.Failure
        assertEquals("缺少下载地址", zh.outputData.getString(DuskDownloadWorker.ERROR_KEY))
        DuskContainer.reset()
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

    @Test
    fun downloadRetryBudgetRetainsPartUntilRetriesAreExhausted() = runBlocking {
        DuskWorkRuntime.install(WorkConfig().apply {
            progressNotificationEnabled = false
            maxDownloadRetries = 1
        }.snapshot(), application)
        repeat(2) { server.enqueue(MockResponse().setResponseCode(503)) }
        val url = server.url("/resume.bin").toString()
        val target = Uri.fromFile(File(temporaryFolder.newFolder("resume"), "result.bin"))
        val part = seedPartFile(url, target)

        assertTrue(worker(url, target, attempt = 0).doWork() is ListenableWorker.Result.Retry)
        assertEquals("半截内容", part.readText())
        val exhausted = worker(url, target, attempt = 1).doWork()

        assertTrue(exhausted is ListenableWorker.Result.Failure)
        assertTrue(exhausted.outputData.getString("dusk_work_error").orEmpty().contains("503"))
        assertFalse(part.exists())
    }

    @Test
    fun finalDownloadFailureRedactsUrlBeforeTruncatingAndRemovesPartFile() = runBlocking {
        val url = "https://test-user:test-pass@example.com/file.bin?token=test-token#test-fragment"
        val safeMessage = DuskErrorText.resolve(
            application,
            DuskErrorKey("dusk_error_work_download_failed"),
            "https://example.com/file.bin " + "甲".repeat(520),
        )
        val target = Uri.fromFile(File(temporaryFolder.newFolder("redaction"), "result.bin"))
        val part = seedPartFile(url, target)
        DuskWorkRuntime.install(WorkConfig().apply {
            progressNotificationEnabled = false
            maxDownloadRetries = 0
            clientProvider = { throw IOException("$url " + "甲".repeat(520)) }
        }.snapshot(), application)

        val result = worker(url, target, attempt = 0).doWork()

        assertTrue(result is ListenableWorker.Result.Failure)
        val errorMessage = result.outputData.getString(DuskDownloadWorker.ERROR_KEY).orEmpty()
        assertEquals(safeMessage.take(512), errorMessage)
        assertFalse("失败数据不得泄漏原始下载地址", errorMessage.contains(url))
        assertFalse(part.exists())
    }

    @Test
    fun downloadCancellationPropagatesAndRemovesPartFileWithRetriesRemaining() = runBlocking {
        val cancellation = CancellationException("主动取消")
        val url = "https://example.com/cancel.bin"
        val target = Uri.fromFile(File(temporaryFolder.newFolder("cancel"), "result.bin"))
        val part = seedPartFile(url, target)
        DuskWorkRuntime.install(WorkConfig().apply {
            progressNotificationEnabled = false
            maxDownloadRetries = 1
            clientProvider = { throw cancellation }
        }.snapshot(), application)

        val thrown = runCatching { worker(url, target, attempt = 0).doWork() }.exceptionOrNull()

        assertTrue(thrown is CancellationException)
        assertEquals(cancellation.message, thrown?.message)
        assertTrue(thrown === cancellation || thrown?.cause === cancellation)
        assertFalse(part.exists())
    }

    @Test
    fun retriesWhenRuntimeNotYetInitialized() = runBlocking {
        DuskWorkRuntime.reset()
        val target = File(temporaryFolder.newFolder("not-init"), "result.bin")

        val result = worker("https://example.com/a.bin", Uri.fromFile(target), attempt = 0).doWork()

        assertTrue("尚未初始化时应重试而不是永久消费队列", result is ListenableWorker.Result.Retry)
        val beforeLimit = worker("https://example.com/a.bin", Uri.fromFile(target), attempt = 9).doWork()
        assertTrue(beforeLimit is ListenableWorker.Result.Retry)
        assertFalse(target.exists())
    }

    @Test
    fun failsAfterRetryLimitWhenRuntimeNeverInitialized() = runBlocking {
        DuskWorkRuntime.reset()
        val target = File(temporaryFolder.newFolder("never-init"), "result.bin")

        val result = worker("https://example.com/a.bin", Uri.fromFile(target), attempt = 10).doWork()

        assertTrue("重试到上限后插件仍未安装应转为失败", result is ListenableWorker.Result.Failure)
        assertEquals(
            DuskErrorText.resolve(application, DuskErrorKey("dusk_error_work_not_installed")),
            result.outputData.getString(DuskDownloadWorker.ERROR_KEY),
        )
    }

    @Test
    fun failsWhenPluginExplicitlyDisabled() = runBlocking {
        DuskWorkRuntime.markDisabled()
        val target = File(temporaryFolder.newFolder("disabled"), "result.bin")

        val result = worker("https://example.com/a.bin", Uri.fromFile(target), attempt = 0).doWork()

        assertTrue("配置显式关闭时应直接失败", result is ListenableWorker.Result.Failure)
        assertEquals(
            DuskErrorText.resolve(application, DuskErrorKey("dusk_error_work_not_installed")),
            result.outputData.getString(DuskDownloadWorker.ERROR_KEY),
        )
    }

    @Test
    fun downloadRequestRejectsOversizedTarget() {
        val longTarget = Uri.parse("content://dusk/" + "a".repeat(2_100))

        assertThrows(IllegalArgumentException::class.java) {
            DuskDownloadRequest(url = "https://example.com/a.bin", target = longTarget)
        }
    }

    @Test
    fun redactDownloadUrlStripsCredentialsQueryAndFragment() {
        val redacted = redactDownloadUrl(
            "https://user:pass@cdn.example.com/app.apk?token=secret&X-Amz-Signature=sig#part",
        )

        assertEquals("https://cdn.example.com/app.apk", redacted)
        assertFalse(redacted.contains("secret"))
        assertFalse(redacted.contains("user"))
        assertEquals("https://cdn.example.com/app.apk", redactDownloadUrl("https://cdn.example.com/app.apk"))
        assertEquals(
            "无法解析的地址同样要去掉用户信息、查询串与片段",
            "https://bad host/app.apk",
            redactDownloadUrl("https://user:pass@bad host/app.apk?token=secret#frag"),
        )
    }

    @Test
    fun copyToFileTargetKeepsExistingTargetWhenSourceMissing() {
        val dir = temporaryFolder.newFolder("atomic-target")
        val target = File(dir, "result.bin").apply { writeText("old-content") }
        val missingSource = File(dir, "missing.part")

        assertThrows(IOException::class.java) {
            DuskTargetCopier.copyToFileTarget(missingSource, target)
        }

        assertEquals("失败时原有目标内容保持不变", "old-content", target.readText())
        assertTrue(
            "不得残留临时文件：${dir.list()?.toList()}",
            dir.list()?.none { it.endsWith(".tmp") } == true,
        )
    }

    @Test
    fun copyToFileTargetReplacesExistingContentAndLeavesNoTempFile() {
        val dir = temporaryFolder.newFolder("atomic-replace")
        val target = File(dir, "result.bin").apply { writeText("old-content-longer-than-new") }
        val source = File(dir, "source.part").apply { writeText("new") }

        DuskTargetCopier.copyToFileTarget(source, target)

        assertEquals("新内容必须完整覆盖旧内容", "new", target.readText())
        assertEquals("不得残留临时文件", listOf("result.bin", "source.part"), dir.list()?.sorted())
    }

    @Test
    fun copyWithRollbackWritesContentWithoutReopeningWhenTargetAcceptsIt() {
        val source = temporaryFolder.newFile("rollback-ok-src.bin").apply { writeBytes(ByteArray(64)) }
        val target = FakeTarget()

        DuskTargetCopier.copyWithRollback(source, "content://dusk/target", target::open)

        assertEquals(listOf("w"), target.openedModes)
        assertEquals(64, target.size)
    }

    @Test
    fun copyWithRollbackClearsWrittenBytesAfterWriteFailure() {
        val source = temporaryFolder.newFile("rollback-src.bin").apply { writeBytes(ByteArray(64)) }
        val target = FakeTarget(failWritesOnFirstOpen = true)

        val error = runCatching {
            DuskTargetCopier.copyWithRollback(source, "content://dusk/target", target::open)
        }.exceptionOrNull()

        assertTrue(error is IOException)
        assertEquals("清空时优先使用保证截断的模式", listOf("w", "wt"), target.openedModes)
        assertEquals("失败后目标不得留下半截内容", 0, target.size)
    }

    @Test
    fun copyWithRollbackFallsBackToPlainWriteModeWhenTruncateModeUnsupported() {
        val source = temporaryFolder.newFile("rollback-fallback-src.bin").apply { writeBytes(ByteArray(64)) }
        val target = FakeTarget(failWritesOnFirstOpen = true, unsupportedModes = setOf("wt"))

        val error = runCatching {
            DuskTargetCopier.copyWithRollback(source, "content://dusk/target", target::open)
        }.exceptionOrNull()

        assertTrue(error is IOException)
        assertEquals("不识别截断模式时退回普通写模式清空", listOf("w", "wt", "w"), target.openedModes)
        assertEquals(0, target.size)
    }

    @Test
    fun copyWithRollbackFailsFastWhenTargetCannotBeOpened() {
        val source = temporaryFolder.newFile("rollback-closed-src.bin").apply { writeBytes(ByteArray(64)) }

        val error = assertThrows(DuskWorkException::class.java) {
            DuskTargetCopier.copyWithRollback(source, "content://dusk/missing") { null }
        }

        assertEquals(
            "dusk_error_work_download_cannot_open_target_uri",
            error.errorKey.value,
        )
        assertEquals(
            DuskErrorText.resolve(
                application,
                DuskErrorKey("dusk_error_work_download_cannot_open_target_uri"),
                "content://dusk/missing",
            ),
            error.localizedMessage(application),
        )
    }

    @Test
    fun copyWithRollbackKeepsOriginalErrorWhenTargetCannotBeCleared() {
        val source = temporaryFolder.newFile("rollback-stuck-src.bin").apply { writeBytes(ByteArray(64)) }
        val target = FakeTarget(failWritesOnFirstOpen = true, rejectAfterFirstOpen = true)

        val error = runCatching {
            DuskTargetCopier.copyWithRollback(source, "content://dusk/target", target::open)
        }.exceptionOrNull()

        assertTrue("清理失败不得覆盖原始错误", error is IOException)
        assertEquals("磁盘已满", error?.message)
    }

    @Test
    fun progressThrottleLimitsUpdatesButAlwaysReportsFirstAndFinal() {
        var now = 0L
        val throttle = DuskDownloadProgressThrottle(intervalMillis = 200, nowMillis = { now })

        assertTrue("首次进度必须上报", throttle.shouldReport(0, 1_000))
        now = 50
        assertFalse(throttle.shouldReport(10, 1_000))
        now = 199
        assertFalse(throttle.shouldReport(20, 1_000))
        now = 200
        assertTrue("间隔达到后放行一次", throttle.shouldReport(30, 1_000))
        now = 250
        assertFalse(throttle.shouldReport(40, 1_000))
        now = 260
        assertTrue("最终完成必须立即上报", throttle.shouldReport(1_000, 1_000))
    }

    /**
     * 可注入故障的目标，模拟只能按输出流写入的 `content://` 地址。
     *
     * @param failWritesOnFirstOpen 首次打开后的写入是否中途失败，用于制造半截内容。
     * @param unsupportedModes 不识别的打开模式，用于模拟不保证截断的 Provider。
     * @param rejectAfterFirstOpen 首次打开之后是否拒绝再次打开，用于模拟回滚失败。
     */
    private class FakeTarget(
        private val failWritesOnFirstOpen: Boolean = false,
        private val unsupportedModes: Set<String> = emptySet(),
        private val rejectAfterFirstOpen: Boolean = false,
    ) {
        val openedModes = mutableListOf<String>()
        private val buffer = ByteArrayOutputStream()
        private var opens = 0

        /** 目标当前的字节数。 */
        val size: Int
            get() = buffer.size()

        /** 按模式打开目标；再次打开时先清空已有字节。 */
        fun open(mode: String): OutputStream {
            openedModes += mode
            if (mode in unsupportedModes) throw FileNotFoundException("Unsupported mode: $mode")
            if (rejectAfterFirstOpen && opens > 0) throw FileNotFoundException("Provider 已断开")
            val first = opens++ == 0
            if (!first) buffer.reset()
            if (!first || !failWritesOnFirstOpen) return buffer
            return object : OutputStream() {
                override fun write(b: Int) {
                    throw IOException("磁盘已满")
                }

                override fun write(b: ByteArray, off: Int, len: Int) {
                    // 先落下一段字节再失败，模拟中途失败留下半截内容。
                    buffer.write(b, off, len / 2)
                    throw IOException("磁盘已满")
                }
            }
        }
    }

    /** 按 Worker 的入参语义推导 .part 文件，供清理断言使用。 */
    private fun partFileOf(url: String, target: Uri, headers: Map<String, String> = emptyMap(), sha256: String? = null): File =
        DuskDownloadEngine.partFile(application, url, headers, target.toString(), sha256)

    private fun seedPartFile(url: String, target: Uri): File = partFileOf(url, target).apply {
        parentFile?.mkdirs()
        writeText("半截内容")
    }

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
