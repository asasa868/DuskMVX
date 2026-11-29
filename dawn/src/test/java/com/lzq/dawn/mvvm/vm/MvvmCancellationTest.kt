package com.lzq.dawn.mvvm.vm

import android.os.Looper
import androidx.lifecycle.ViewModelStore
import com.lzq.dawn.base.state.BaseViewState
import com.lzq.dawn.mvvm.IViewModelResultCallBack
import com.lzq.dawn.mvvm.m.BaseMvvmRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** 两个流入口均应传播取消，同时保留普通成功和错误行为。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
@OptIn(ExperimentalCoroutinesApi::class)
class MvvmCancellationTest {
    private val dispatcher = StandardTestDispatcher()
    @Before fun installDispatcher() { Dispatchers.setMain(dispatcher) }
    @After fun restoreDispatcher() { Dispatchers.resetMain() }

    @Test fun explicitUpstreamCancellationNeverBecomesABusinessError() = runTest(dispatcher) {
        for (withFailure in listOf(false, true)) {
            val model = Model()
            val store = ViewModelStore().also { it.put("示例", model) }
            val failures = mutableListOf<Throwable>()
            try {
                start(model, flow { throw CancellationException("受控取消") }, withFailure, failures)
                drainMain()

                assertEquals(BaseViewState.Default, model.getViewState().value)
                assertTrue(failures.isEmpty())
            } finally { store.clear(); drainMain() }
        }
    }

    @Test fun destroyingTheModelCancelsSuspendedCollectionWithoutFailureDelivery() = runTest(dispatcher) {
        for (withFailure in listOf(false, true)) {
            val model = Model()
            val store = ViewModelStore().also { it.put("示例", model) }
            val failures = mutableListOf<Throwable>()
            start(model, flow { awaitCancellation() }, withFailure, failures)
            drainMain()

            store.clear()
            drainMain()

            assertEquals(BaseViewState.Default, model.getViewState().value)
            assertTrue(failures.isEmpty())
        }
    }

    @Test fun successAndOrdinaryFailureKeepTheirOriginalResults() = runTest(dispatcher) {
        val model = Model()
        val store = ViewModelStore().also { it.put("示例", model) }
        val values = mutableListOf<Int>()
        val failures = mutableListOf<Throwable>()
        val expected = IllegalArgumentException("受控失败")
        try {
            model.launchCallBackFlow(flowOf(7), IViewModelResultCallBack.OnSuccess { values.add(it) })
            drainMain()
            assertEquals(listOf(7), values)
            assertEquals(BaseViewState.Success, model.getViewState().value)

            start(model, flow { throw expected }, true, failures)
            drainMain()
            assertEquals(listOf(expected), failures)
            assertEquals(BaseViewState.Error(msg = "受控失败"), model.getViewState().value)
        } finally { store.clear(); drainMain() }
    }

    @Test fun localTimeoutReturnsToNeutralStateWithoutBusinessFailure() = runTest(dispatcher) {
        for (withFailure in listOf(false, true)) {
            val model = Model()
            val store = ViewModelStore().also { it.put("示例", model) }
            val failures = mutableListOf<Throwable>()
            try {
                start(model, flow { withTimeout(100) { awaitCancellation() } }, withFailure, failures)
                drainMain()
                assertEquals(BaseViewState.Loading, model.getViewState().value)

                advanceTimeBy(101)
                drainMain()

                assertEquals(BaseViewState.Default, model.getViewState().value)
                assertTrue(failures.isEmpty())
            } finally { store.clear(); drainMain() }
        }
    }

    private fun start(model: Model, flow: Flow<Int>, withFailure: Boolean, failures: MutableList<Throwable>) {
        val success = IViewModelResultCallBack.OnSuccess<Int> { fail("取消或失败的流不能成功") }
        if (withFailure) model.launchCallBackFlow(flow, success, IViewModelResultCallBack.OnFailure { failures.add(it) })
        else model.launchCallBackFlow(flow, success)
    }

    private fun kotlinx.coroutines.test.TestScope.drainMain() {
        repeat(4) { runCurrent(); shadowOf(Looper.getMainLooper()).idle() }
    }

    private class Model : BaseMvvmViewModel<BaseMvvmRepository>() {
        override fun createModel() = object : BaseMvvmRepository() {}
    }
}
