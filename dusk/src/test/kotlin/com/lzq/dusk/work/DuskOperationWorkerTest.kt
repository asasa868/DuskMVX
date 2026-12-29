/**
 * @projectName com.lzq.dusk.work
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 20:14
 * @version 2.1.0
 * @description: 离线操作 Worker 测试
 *
 * 覆盖处理器分发、注册等待、失败分类与重试上限。
 */
package com.lzq.dusk.work

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.workDataOf
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.work.operation.DuskOperationHandler
import com.lzq.dusk.work.operation.DuskOperationWorker
import com.lzq.dusk.work.runtime.DuskWorkRuntime
import com.lzq.dusk.work.runtime.NOT_INITIALIZED_RETRY_LIMIT
import com.lzq.dusk.work.runtime.WorkConfig
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.CancellationException
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "zh-rCN")
class DuskOperationWorkerTest {
    private lateinit var application: Application

    @Before
    fun setUp() {
        DuskWorkRuntime.reset()
        application = ApplicationProvider.getApplicationContext()
        DuskContainer.reset()
        DuskContainer.current().application = application
        DuskWorkRuntime.install(WorkConfig().snapshot(), application)
    }

    @After
    fun tearDown() {
        DuskWorkRuntime.reset()
        DuskContainer.reset()
    }

    @Test
    fun registeredHandlerReceivesPayloadAndSucceeds() = runBlocking {
        val received = mutableListOf<String>()
        DuskWorkRuntime.registerHandler(
            "favorite",
            object : DuskOperationHandler {
                override suspend fun execute(payload: String): Result<Unit> {
                    received += payload
                    return Result.success(Unit)
                }
            },
        )

        val result = worker("favorite", "{\"articleId\":7}").doWork()

        assertTrue("处理器成功时任务应成功", result is ListenableWorker.Result.Success)
        assertEquals(listOf("{\"articleId\":7}"), received)
    }

    @Test
    fun handlerNotYetRegisteredFailsWithExplicitMessageAfterGracePeriod() = runBlocking {
        val result = worker("missing", "", attempt = NOT_INITIALIZED_RETRY_LIMIT).doWork()

        assertTrue("等待注册超过上限后应失败", result is ListenableWorker.Result.Failure)
        val message = result.outputData.getString(DuskOperationWorker.ERROR_KEY).orEmpty()
        assertTrue("失败信息应说明处理器缺失：$message", message.contains("未注册的处理器"))
    }

    @Test
    fun restoredOperationWaitsForLateHandlerRegistration() = runBlocking {
        assertTrue(worker("favorite", "{}").doWork() is ListenableWorker.Result.Retry)
        DuskWorkRuntime.registerHandler("favorite", DuskOperationHandler { Result.success(Unit) })

        assertTrue(worker("favorite", "{}", attempt = 1).doWork() is ListenableWorker.Result.Success)
    }

    @Test
    fun invalidBusinessInputFailsImmediatelyWhetherReturnedOrThrown() = runBlocking {
        val failure = IllegalArgumentException("文章标识无效")
        DuskWorkRuntime.registerHandler("returned", DuskOperationHandler { Result.failure(failure) })
        DuskWorkRuntime.registerHandler("thrown", DuskOperationHandler { throw failure })

        for (handler in listOf("returned", "thrown")) {
            val result = worker(handler, "{}").doWork()
            assertTrue(result is ListenableWorker.Result.Failure)
            assertEquals(failure.message, result.outputData.getString(DuskOperationWorker.ERROR_KEY))
        }
    }

    @Test
    fun failedHandlerRetriesUntilAttemptsExhausted() = runBlocking {
        DuskWorkRuntime.registerHandler(
            "favorite",
            object : DuskOperationHandler {
                override suspend fun execute(payload: String): Result<Unit> =
                    Result.failure(IllegalStateException("网络不可用"))
            },
        )

        val first = worker("favorite", "{}", attempt = 0).doWork()
        val second = worker("favorite", "{}", attempt = 1).doWork()
        val last = worker("favorite", "{}", attempt = 2).doWork()

        assertTrue("首次失败应要求重试", first is ListenableWorker.Result.Retry)
        assertTrue("第二次失败仍应重试", second is ListenableWorker.Result.Retry)
        assertTrue("达到尝试上限后应置为失败", last is ListenableWorker.Result.Failure)
        assertTrue(
            last.outputData.getString(DuskOperationWorker.ERROR_KEY).orEmpty().contains("网络不可用"),
        )
    }

    @Test
    fun handlerThrowingExceptionIsTreatedAsFailure() = runBlocking {
        DuskWorkRuntime.registerHandler(
            "favorite",
            object : DuskOperationHandler {
                override suspend fun execute(payload: String): Result<Unit> = throw IllegalStateException("崩溃")
            },
        )

        val result = worker("favorite", "{}", attempt = 2).doWork()

        assertTrue(result is ListenableWorker.Result.Failure)
        assertTrue(result.outputData.getString(DuskOperationWorker.ERROR_KEY).orEmpty().contains("崩溃"))
    }

    @Test
    fun oneTotalAttemptFailsOnFirstExecutionAndPreservesBusinessErrorText() = runBlocking {
        DuskWorkRuntime.install(WorkConfig().apply { operationMaxAttempts = 1 }.snapshot(), application)
        val expected = "业务地址 https://example.com/a?ref=42 " + "甲".repeat(512)
        DuskWorkRuntime.registerHandler("favorite", DuskOperationHandler {
            Result.failure(IllegalStateException(expected))
        })

        val result = worker("favorite", "{}", attempt = 0).doWork()

        assertTrue(result is ListenableWorker.Result.Failure)
        assertEquals(expected.take(512), result.outputData.getString(DuskOperationWorker.ERROR_KEY))
    }

    @Test
    fun missingHandlerIdFailsImmediatelyWithItsOwnMessage() = runBlocking {
        val result = TestListenableWorkerBuilder<DuskOperationWorker>(application).build().doWork()

        assertTrue(result is ListenableWorker.Result.Failure)
        assertEquals("缺少处理器标识", result.outputData.getString(DuskOperationWorker.ERROR_KEY))
    }

    @Test
    fun workerFailureDataFollowsAppLanguage() = runBlocking {
        DuskContainer.current().appearanceController.setAppLocales(listOf("en"))

        val result = TestListenableWorkerBuilder<DuskOperationWorker>(application).build().doWork()

        assertTrue(result is ListenableWorker.Result.Failure)
        assertEquals("Missing handler ID.", result.outputData.getString(DuskOperationWorker.ERROR_KEY))
    }

    @Test
    fun thrownCancellationEscapesWorkerInsteadOfBecomingRetry() = runBlocking {
        val cancellation = CancellationException("主动取消")
        DuskWorkRuntime.registerHandler("favorite", DuskOperationHandler { throw cancellation })

        val error = runCatching { worker("favorite", "{}").doWork() }.exceptionOrNull()

        assertEquals(cancellation, error)
    }

    @Test
    fun boxedCancellationUsesBusinessFailureRetryPolicy() = runBlocking {
        DuskWorkRuntime.registerHandler(
            "favorite",
            DuskOperationHandler { Result.failure(CancellationException("装箱取消")) },
        )

        val result = worker("favorite", "{}").doWork()

        assertTrue("装箱取消属于处理器返回的业务失败，应按旧重试策略处理", result is ListenableWorker.Result.Retry)
    }

    @Test
    fun retriesWhenRuntimeNotYetInitialized() = runBlocking {
        DuskWorkRuntime.reset()

        val result = worker("favorite", "{}").doWork()

        assertTrue("尚未初始化时应重试而不是永久失败", result is ListenableWorker.Result.Retry)
        assertTrue(worker("favorite", "{}", attempt = 9).doWork() is ListenableWorker.Result.Retry)
    }

    @Test
    fun failsAfterRetryLimitWhenRuntimeNeverInitialized() = runBlocking {
        DuskWorkRuntime.reset()

        val result = worker("favorite", "{}", attempt = 10).doWork()

        assertTrue("重试到上限后插件仍未安装应转为失败", result is ListenableWorker.Result.Failure)
    }

    @Test
    fun failsWhenPluginExplicitlyDisabled() = runBlocking {
        DuskWorkRuntime.markDisabled()

        val result = worker("favorite", "{}").doWork()

        assertTrue("显式关闭后残留任务应直接失败", result is ListenableWorker.Result.Failure)
        assertTrue(
            result.outputData.getString(DuskOperationWorker.ERROR_KEY).orEmpty().contains("Work 插件未安装"),
        )
    }

    /** 用测试构造器直接驱动 Worker，避免依赖真实调度。 */
    private fun worker(handlerId: String, payload: String, attempt: Int = 0): DuskOperationWorker =
        TestListenableWorkerBuilder<DuskOperationWorker>(application)
            .setInputData(
                workDataOf(
                    DuskOperationWorker.INPUT_HANDLER to handlerId,
                    DuskOperationWorker.INPUT_PAYLOAD to payload,
                ),
            )
            .setRunAttemptCount(attempt)
            .build()
}
