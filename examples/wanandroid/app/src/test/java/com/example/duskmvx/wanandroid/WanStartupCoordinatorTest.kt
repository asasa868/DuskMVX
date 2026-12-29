/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date "Created by Lzq on 2026/12/29 15:18"
 * @version 2.11.5
 * @description: 示例异步启动状态、Worker 等待与取消重试回归
 */
package com.example.duskmvx.wanandroid

import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class WanStartupCoordinatorTest {
    @Test
    fun slowRestoreKeepsRestoringAndWorkerWaitsForReady() = runBlocking {
        val coordinator = WanStartupCoordinator()
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Long>()
        val restore = launch {
            coordinator.restore {
                started.complete(Unit)
                release.await()
            }
        }
        started.await()
        assertEquals(WanStartupState.Restoring, coordinator.state.value)
        val worker = async { coordinator.awaitReady() }
        assertFalse("恢复未完成时 Worker 必须等待", worker.isCompleted)

        release.complete(42L)
        restore.join()

        assertEquals(WanStartupState.Ready(42L), coordinator.state.value)
        assertEquals(WanStartupState.Ready(42L), worker.await())
    }

    @Test
    fun failedRestoreReportsReasonAndRetryCanRecover() = runBlocking {
        val coordinator = WanStartupCoordinator()
        val failure = IOException("部分本地存储读取失败")

        coordinator.restore { throw failure }

        val failed = coordinator.state.value as WanStartupState.Failed
        assertSame(failure, failed.error)
        assertSame(failed, coordinator.awaitReady())
        coordinator.restore { 7L }
        assertEquals(WanStartupState.Ready(7L), coordinator.state.value)
    }

    @Test
    fun cancelledRestoreCanBeRetried() = runBlocking {
        val coordinator = WanStartupCoordinator()
        val started = CompletableDeferred<Unit>()
        val never = CompletableDeferred<Long>()
        val restore = launch {
            coordinator.restore {
                started.complete(Unit)
                never.await()
            }
        }
        started.await()

        restore.cancelAndJoin()

        val failed = coordinator.state.value as WanStartupState.Failed
        assertTrue(failed.error is CancellationException)
        coordinator.restore { 3L }
        assertEquals(WanStartupState.Ready(3L), coordinator.state.value)
    }
}
