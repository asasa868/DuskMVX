/**
 * @projectName com.lzq.dusk.work
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 20:26
 * @version 2.1.0
 * @description: 离线队列行为测试
 *
 * 基于真实 `WorkManager` 与测试初始化器，覆盖幂等键去重、队列快照映射、
 * 失败状态可查询以及按标签取消。
 */
package com.lzq.dusk.work

import android.app.Application
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import com.lzq.dusk.DuskMVX
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.work.download.DuskDownloadRequest
import com.lzq.dusk.work.operation.DuskOperationHandler
import com.lzq.dusk.work.operation.DuskOperationRequest
import com.lzq.dusk.work.operation.DuskPendingOperation
import com.lzq.dusk.work.operation.DuskWorkState
import com.lzq.dusk.work.runtime.DuskWorkRuntime
import com.lzq.dusk.work.runtime.TAG_OPERATION
import com.lzq.dusk.work.runtime.observePendingOperations
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DuskOperationQueueTest {
    private lateinit var application: Application

    @Before
    fun setUp() {
        DuskContainer.reset()
        DuskWorkRuntime.reset()
        application = ApplicationProvider.getApplicationContext()
        WorkManagerTestInitHelper.initializeTestWorkManager(application)
    }

    @After
    fun tearDown() {
        DuskContainer.reset()
        DuskWorkRuntime.reset()
    }

    @Test
    fun sameIdempotencyKeyIsKeptOnce() {
        DuskMVX.initialize(application)

        val first = DuskWork.enqueueOperation(DuskOperationRequest("favorite-7", "favorite", "{}"))
        val second = DuskWork.enqueueOperation(DuskOperationRequest("favorite-7", "favorite", "{}"))

        assertNotEquals("每次入队都会生成新的请求标识", first, second)
        val infos = manager().getWorkInfosByTag(TAG_OPERATION).get(5, TimeUnit.SECONDS)
        assertEquals("同幂等键只能保留一条记录", 1, infos.size)
        assertEquals("保留的必须是首次入队的请求", first, infos.single().id)
    }

    @Test
    fun enqueueReceiptReturnsPersistedKeptIdAndCancelsThatWork() = runBlocking {
        DuskMVX.initialize(application)

        val first = DuskWork.enqueueOperationAndQuery(DuskOperationRequest("receipt-key", "favorite", "first"))
        val duplicate = DuskWork.enqueueOperationAndQuery(DuskOperationRequest("receipt-key", "favorite", "second"))
        val other = DuskWork.enqueueOperationAndQuery(DuskOperationRequest("other-key", "favorite", "other"))

        assertEquals("首次提交回执应确认真实入队记录", 1, first.size)
        assertEquals("KEEP 回执应指向原有持久化记录", first.single().id, duplicate.single().id)
        assertNotEquals("不同业务键必须保留独立任务", first.single().id, other.single().id)
        val kept = withTimeout(5_000) {
            DuskWork.pendingOperations.first { operations ->
                operations.any { it.idempotencyKey == "receipt-key" && it.state == DuskWorkState.ENQUEUED }
            }.single { it.idempotencyKey == "receipt-key" }
        }
        assertEquals("公开快照也应按业务键返回实际保留任务", duplicate.single().id, kept.id)
        DuskWork.cancel(kept.id)
        assertEquals(WorkInfo.State.CANCELLED, awaitState(first.single().id, WorkInfo.State.CANCELLED).state)
        assertEquals(WorkInfo.State.ENQUEUED, awaitState(other.single().id, WorkInfo.State.ENQUEUED).state)
    }

    @Test
    fun pendingOperationsExposesIdempotencyKeyStateAndAttempts() = runBlocking {
        DuskMVX.initialize(application)
        val id = DuskWork.enqueueOperation(DuskOperationRequest("favorite-7", "favorite", "{}"))

        val operations = withTimeout(5_000) { DuskWork.pendingOperations.first { it.isNotEmpty() } }

        assertEquals(1, operations.size)
        val operation = operations.single()
        assertEquals(id, operation.id)
        assertEquals("favorite-7", operation.idempotencyKey)
        assertEquals(DuskWorkState.ENQUEUED, operation.state)
        assertEquals(0, operation.attemptCount)
    }

    @Test
    fun failedOperationBecomesQueryable() {
        DuskMVX.initialize(application)
        DuskWork.registerHandler("invalid-favorite", DuskOperationHandler {
            Result.failure(IllegalArgumentException("载荷无效"))
        })
        val id = DuskWork.enqueueOperation(DuskOperationRequest("favorite-fail", "invalid-favorite", "{}"))

        val driver = requireNotNull(WorkManagerTestInitHelper.getTestDriver(application))
        driver.setAllConstraintsMet(id)

        awaitState(id, WorkInfo.State.FAILED)
        val operations = runBlocking {
            withTimeout(5_000) {
                DuskWork.pendingOperations.first { list -> list.any { it.id == id && it.state == DuskWorkState.FAILED } }
            }
        }
        assertEquals("favorite-fail", operations.single { it.id == id }.idempotencyKey)
    }

    @Test
    fun cancelAllCancelsDownloadsAndOperations() {
        DuskMVX.initialize(application)
        val download = DuskWork.enqueueDownload(
            DuskDownloadRequest("https://example.com/a.bin", Uri.parse("content://dusk/target")),
        )
        val operation = DuskWork.enqueueOperation(DuskOperationRequest("favorite-9", "favorite", "{}"))

        DuskWork.cancelAll()

        assertEquals(WorkInfo.State.CANCELLED, awaitState(download, WorkInfo.State.CANCELLED).state)
        assertEquals(WorkInfo.State.CANCELLED, awaitState(operation, WorkInfo.State.CANCELLED).state)
    }

    @Test
    fun cancelByIdOnlyAffectsTargetWork() {
        DuskMVX.initialize(application)
        val first = DuskWork.enqueueOperation(DuskOperationRequest("favorite-a", "favorite", "{}"))
        val second = DuskWork.enqueueOperation(DuskOperationRequest("favorite-b", "favorite", "{}"))

        DuskWork.cancel(first)

        assertEquals(WorkInfo.State.CANCELLED, awaitState(first, WorkInfo.State.CANCELLED).state)
        assertTrue(
            "未取消的任务必须保持入队",
            awaitState(second, WorkInfo.State.ENQUEUED).state == WorkInfo.State.ENQUEUED,
        )
    }

    @Test
    fun pendingObserverRetriesAfterFailureAndKeepsReceivingUpdates() = runBlocking {
        val state = MutableStateFlow<List<DuskPendingOperation>>(emptyList())
        val expected = listOf(DuskPendingOperation(UUID.randomUUID(), "retry-key", DuskWorkState.ENQUEUED, 0))
        var attempts = 0
        val job = launch(Dispatchers.Default) {
            observePendingOperations(state, retryDelayMillis = 10L) {
                attempts += 1
                if (attempts == 1) {
                    flow { throw IllegalStateException("数据库暂时不可用") }
                } else {
                    flowOf(expected)
                }
            }
        }
        try {
            withTimeout(5_000) { state.first { it == expected } }
            assertTrue("首次异常后必须自动重订阅而不是永久终止", attempts >= 2)
        } finally {
            job.cancelAndJoin()
        }
    }

    /** 轮询等待指定状态，避免依赖测试调度器的同步语义。 */
    private fun awaitState(id: UUID, expected: WorkInfo.State): WorkInfo {
        val deadline = System.currentTimeMillis() + 5_000
        var latest = requireNotNull(manager().getWorkInfoById(id).get(5, TimeUnit.SECONDS))
        while (latest.state != expected && System.currentTimeMillis() < deadline) {
            Thread.sleep(10)
            latest = requireNotNull(manager().getWorkInfoById(id).get(5, TimeUnit.SECONDS))
        }
        assertEquals("任务未进入预期状态：$id", expected, latest.state)
        return latest
    }

    /** 返回框架按需创建的 WorkManager。 */
    private fun manager(): WorkManager = DuskWorkRuntime.workManager()
}
