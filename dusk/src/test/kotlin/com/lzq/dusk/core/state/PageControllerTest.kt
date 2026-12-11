/**
 * @projectName com.lzq.dusk
 * @author Lzq
 * @date : Created by Lzq on 2026/12/10 23:55
 * @version 2.0.0
 * @description: 页面控制器与 ViewModel 测试
 *
 * 覆盖状态归约、一次性效果不重放、取消穿透、进程死亡恢复与超限保护。
 */
package com.lzq.dusk.core.state

import androidx.lifecycle.SavedStateHandle
import com.lzq.dusk.core.util.DuskDispatchers
import com.lzq.dusk.core.state.DuskViewModel
import com.lzq.dusk.core.state.PageController
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.Serializable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PageControllerTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val dispatchers = TestDispatchers(dispatcher)

    @Test
    fun updateStateAppliesReducerAndKeepsImmutableFlow() = runTest(dispatcher) {
        val controller = PageController<CounterState, String>(CounterState(0), dispatchers)

        controller.updateState { it.copy(count = it.count + 2) }
        controller.setState(CounterState(7))

        assertEquals(7, controller.uiState.value.count)
        controller.close()
    }

    @Test
    fun effectsAreDeliveredOnceAndNeverReplayed() = runTest(dispatcher) {
        val controller = PageController<CounterState, String>(CounterState(), dispatchers)
        val received = mutableListOf<String>()
        val job = launch { controller.effects.collect { received += it } }

        controller.emitEffect("一次性提示")
        assertEquals(listOf("一次性提示"), received)
        job.cancel()

        val lateReceived = mutableListOf<String>()
        val lateJob = launch { controller.effects.collect { lateReceived += it } }
        assertTrue(lateReceived.isEmpty())
        lateJob.cancel()

        controller.close()
    }

    @Test
    fun cancellationPropagatesWithoutReachingErrorHandler() = runTest(dispatcher) {
        val controller = PageController<CounterState, String>(CounterState(), dispatchers)
        var handled: Throwable? = null

        val job = controller.launchTask(onError = { handled = it }) {
            throw CancellationException("主动取消")
        }
        job.join()

        assertNull(handled)
        assertTrue(job.isCancelled)
        controller.close()
    }

    @Test
    fun failureReachesErrorHandler() = runTest(dispatcher) {
        val controller = PageController<CounterState, String>(CounterState(), dispatchers)
        var handled: Throwable? = null

        controller.launchTask(onError = { handled = it }) {
            throw IllegalStateException("业务失败")
        }.join()

        assertEquals("业务失败", handled?.message)
        controller.close()
    }

    @Test
    fun stateIsRestoredFromSavedStateHandle() = runTest(dispatcher) {
        val handle = SavedStateHandle()
        val before = PageController<CounterState, String>(CounterState(), dispatchers, handle, CounterState.serializer())
        before.setState(CounterState(9))
        assertTrue(before.saveState())
        before.close()

        val restored = PageController<CounterState, String>(CounterState(), dispatchers, handle, CounterState.serializer())

        assertEquals(9, restored.uiState.value.count)
        restored.close()
    }

    @Test
    fun oversizedStateIsRejectedToProtectTransaction() = runTest(dispatcher) {
        val handle = SavedStateHandle()
        val controller = PageController<BigState, String>(BigState(), dispatchers, handle, BigState.serializer())
        controller.setState(BigState("大".repeat(PageController.MAX_STATE_BYTES)))

        assertFalse(controller.saveState())
        assertNull(handle.get<String>(PageController.STATE_KEY))
        controller.close()
    }

    @Test
    fun viewModelDelegatesStateAndEffects() = runTest(dispatcher) {
        val viewModel = DuskViewModel<CounterState, String>(CounterState(1), dispatchers = dispatchers)
        val received = mutableListOf<String>()
        val job = launch { viewModel.effects.collect { received += it } }

        viewModel.updateState { it.copy(count = it.count + 1) }
        viewModel.emitEffect("效果")

        assertEquals(2, viewModel.uiState.value.count)
        assertEquals(listOf("效果"), received)
        job.cancel()
        viewModel.controller.close()
    }

    /** 可序列化的计数字状态。 */
    @Serializable
    data class CounterState(val count: Int = 0)

    /** 可序列化的大体积状态，用于验证超限保护。 */
    @Serializable
    data class BigState(val payload: String = "")

    /** 测试用调度器集合，所有调度器指向同一个确定性调度器。 */
    private class TestDispatchers(
        private val dispatcher: kotlinx.coroutines.CoroutineDispatcher,
    ) : DuskDispatchers {
        override val main: kotlinx.coroutines.CoroutineDispatcher get() = dispatcher
        override val mainImmediate: kotlinx.coroutines.CoroutineDispatcher get() = dispatcher
        override val io: kotlinx.coroutines.CoroutineDispatcher get() = dispatcher
        override val default: kotlinx.coroutines.CoroutineDispatcher get() = dispatcher
    }
}
