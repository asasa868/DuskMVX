/**
 * @projectName com.example.duskmvx.wanandroid.core
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10
 * @version 2.0.0
 * @description: 单飞刷新与进程恢复配方自检
 *
 * 证明并发只触发一次、失败后可重试，以及同一 SavedStateHandle 能恢复草稿。
 */
package com.example.duskmvx.wanandroid.core.recipes

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 配方行为自检。 */
@OptIn(ExperimentalCoroutinesApi::class)
class SingleFlightRecipeTest {
    private fun check(work: suspend TestScope.() -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            work()
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun concurrentRefreshSharesOneRequestAndRetriesAfterFailure() = check {
        val firstGate = CompletableDeferred<Unit>()
        val secondGate = CompletableDeferred<Unit>()
        var attempts = 0
        val refresher = SingleFlightRefresher {
            attempts++
            if (attempts == 1) {
                firstGate.await()
                throw IllegalStateException("首次失败")
            }
            secondGate.await()
            "token"
        }
        val supervisor = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
        val first = async { runCatching { refresher.run(supervisor) } }
        val second = async { runCatching { refresher.run(supervisor) } }
        runCurrent()
        firstGate.complete(Unit)
        assertTrue(first.await().isFailure)
        assertTrue(second.await().isFailure)
        assertEquals("并发失败也只请求一次", 1, attempts)

        val third = async { refresher.run(supervisor) }
        val fourth = async { refresher.run(supervisor) }
        runCurrent()
        secondGate.complete(Unit)
        assertEquals("token", third.await())
        assertEquals("token", fourth.await())
        assertEquals("失败后可重试且并发仍只请求一次", 2, attempts)
    }

    @Test
    fun savedStateHandleRestoresDraftIntoNewModel() = check {
        val handle = SavedStateHandle()
        assertTrue(EditorModel(handle).edit("跨进程草稿"))
        assertEquals("跨进程草稿", EditorModel(handle).uiState.value.draft)
    }

    @Test
    fun oversizedDraftIsRejectedInsteadOfSilentlyTruncated() = check {
        val model = EditorModel(SavedStateHandle())
        assertFalse(model.edit("长".repeat(70 * 1024)))
    }
}
