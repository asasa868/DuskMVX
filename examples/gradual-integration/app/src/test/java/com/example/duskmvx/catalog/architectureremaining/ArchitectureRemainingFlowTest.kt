package com.example.duskmvx.catalog.architectureremaining

import android.os.Looper
import androidx.lifecycle.Observer
import androidx.lifecycle.ViewModelStore
import com.example.duskmvx.catalog.architectureremaining.ArchitectureRemainingBridge.MvvmModel
import com.example.duskmvx.catalog.architectureremaining.ArchitectureRemainingBridge.MvvmRepository
import com.example.duskmvx.catalog.architectureremaining.ArchitectureRemainingBridge.RootRepository
import com.example.duskmvx.gradual.ExistingApplication
import com.lzq.dawn.base.model.IBaseRootRepository
import com.lzq.dawn.base.state.BaseViewState
import com.lzq.dawn.mvvm.IViewModelResultCallBack
import com.lzq.dawn.mvvm.m.BaseMvvmRepository
import com.lzq.dawn.mvvm.vm.BaseMvvmViewModel
import com.lzq.dawn.mvvm.vm.IBaseMvvmViewModel
import io.reactivex.rxjava3.android.plugins.RxAndroidPlugins
import io.reactivex.rxjava3.core.Observable
import io.reactivex.rxjava3.plugins.RxJavaPlugins
import io.reactivex.rxjava3.schedulers.Schedulers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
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
import kotlin.time.Duration.Companion.seconds

/** 用静态接口接收者选定精确重载；全部仍待 Windows 混编与原始 JUnit XML。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], application = ExistingApplication::class)
@OptIn(ExperimentalCoroutinesApi::class)
class ArchitectureRemainingFlowTest {
    private val dispatcher = StandardTestDispatcher()
    private val previousIo = RxJavaPlugins.getIoSchedulerHandler()
    private val previousInitMain = RxAndroidPlugins.getInitMainThreadSchedulerHandler()
    private val previousMain = RxAndroidPlugins.getOnMainThreadSchedulerHandler()

    @Before fun installOwnedSchedulers() {
        Dispatchers.setMain(dispatcher)
        RxJavaPlugins.setIoSchedulerHandler { Schedulers.trampoline() }
        RxAndroidPlugins.setInitMainThreadSchedulerHandler { Schedulers.trampoline() }
        RxAndroidPlugins.setMainThreadSchedulerHandler { Schedulers.trampoline() }
    }

    @After fun restorePreviousSchedulers() {
        try {
            RxJavaPlugins.setIoSchedulerHandler(previousIo)
            RxAndroidPlugins.setInitMainThreadSchedulerHandler(previousInitMain)
            RxAndroidPlugins.setMainThreadSchedulerHandler(previousMain)
        } finally { Dispatchers.resetMain() }
    }

    @Test fun rootRepositoryInterfaceFlowAndRxKeepFixedValuesCompletionAndOriginalFailure() = runBlocking {
        val concrete = RootRepository()
        val repository: IBaseRootRepository = concrete
        val values = mutableListOf<Int>()
        val failures = mutableListOf<Throwable>()
        var completions = 0
        val original = IllegalArgumentException("owned-repository-failure")

        val result = withTimeout(2_500) {
            repository.requestToFlow<Int> { emit(71); emit(72) }.toList()
        }
        assertEquals(listOf(71, 72), result)
        repository.requestToRxjava({ 73 }, { values += it }, { failures += it }, { completions++ })
        assertEquals(listOf(73), values)
        assertEquals(1, completions)
        assertTrue(failures.isEmpty())
        repository.requestToRxjava<Int>({ throw original }, { fail("failure must not deliver a value") },
            { failures += it }, { completions++ })
        assertEquals(listOf(73), values)
        assertEquals(1, completions)
        assertEquals(1, failures.size)
        assertSame(original, failures.single())
    }

    @Test fun directMvvmConstructionKeepsRepositoryLazyAndViewStateIdentityStable() = runTest(dispatcher, timeout = 5.seconds) {
        val repository = MvvmRepository()
        val model = MvvmModel()
        val contract: IBaseMvvmViewModel = model
        val store = ViewModelStore().also { it.put("owned-mvvm-lazy", model) }
        try {
            assertTrue(repository is BaseMvvmRepository)
            assertTrue(model is BaseMvvmViewModel<*>)
            assertTrue(contract is IBaseMvvmViewModel)
            assertEquals(0, model.createCalls)
            assertSame(model.getViewState(), contract.getViewState())
            assertNull(contract.getViewState().value)
            assertSame(model.repository, model.modelForConsumer())
            assertSame(model.repository, model.modelForConsumer())
            assertEquals(1, model.createCalls)
        } finally { store.clear(); drainOwnedMain() }
    }

    @Test fun interfaceFlowOverloadsDeliverFixedSequencesAndKeepOriginalFailure() = runTest(dispatcher, timeout = 5.seconds) {
        val model = MvvmModel()
        val contract: IBaseMvvmViewModel = model
        val store = ViewModelStore().also { it.put("owned-mvvm-flow", model) }
        val states = mutableListOf<BaseViewState>()
        val values = mutableListOf<Int>()
        val failures = mutableListOf<Throwable>()
        val observer = Observer<BaseViewState> { states += it }
        val original = IllegalStateException("owned-flow-failure")
        contract.getViewState().observeForever(observer)
        try {
            contract.launchCallBackFlow(flowOf(81, 82), IViewModelResultCallBack.OnSuccess { values += it })
            drainOwnedMain()
            assertEquals(listOf(81, 82), values)
            assertEquals(listOf(BaseViewState.Loading, BaseViewState.Success), states)
            states.clear()
            contract.launchCallBackFlow(flowOf(83), IViewModelResultCallBack.OnSuccess { values += it },
                IViewModelResultCallBack.OnFailure { failures += it })
            drainOwnedMain()
            assertEquals(listOf(81, 82, 83), values)
            assertEquals(listOf(BaseViewState.Loading, BaseViewState.Success), states)
            assertTrue(failures.isEmpty())
            states.clear()
            contract.launchCallBackFlow(flow<Int> { throw original },
                IViewModelResultCallBack.OnSuccess { fail("failure must not succeed") },
                IViewModelResultCallBack.OnFailure { failures += it })
            drainOwnedMain()
            assertEquals(listOf(BaseViewState.Loading, BaseViewState.Error(msg = "owned-flow-failure")), states)
            assertEquals(1, failures.size)
            assertSame(original, failures.single())
            states.clear()
            contract.launchCallBackFlow(flow<Int> { throw original },
                IViewModelResultCallBack.OnSuccess { fail("failure must not succeed") })
            drainOwnedMain()
            assertEquals(listOf(BaseViewState.Loading, BaseViewState.Error(msg = "owned-flow-failure")), states)
            assertEquals(listOf(81, 82, 83), values)
            assertEquals(1, failures.size)
        } finally { contract.getViewState().removeObserver(observer); store.clear(); drainOwnedMain() }
    }

    @Test fun interfaceFlowCancellationReleasesCollectorRestoresDefaultAndSkipsBusinessFailure() = runTest(dispatcher, timeout = 5.seconds) {
        val model = MvvmModel()
        val contract: IBaseMvvmViewModel = model
        val store = ViewModelStore().also { it.put("owned-mvvm-cancel", model) }
        var starts = 0
        var releases = 0
        var delivered = 0
        val failures = mutableListOf<Throwable>()
        try {
            contract.launchCallBackFlow(flow<Int> {
                starts++
                try { awaitCancellation() } finally { releases++ }
            }, IViewModelResultCallBack.OnSuccess { delivered++ },
                IViewModelResultCallBack.OnFailure { failures += it })
            drainOwnedMain()
            assertEquals(1, starts)
            assertEquals(0, releases)
            assertSame(BaseViewState.Loading, contract.getViewState().value)
            store.clear()
            drainOwnedMain()
            assertEquals(1, releases)
            assertEquals(0, delivered)
            assertTrue(failures.isEmpty())
            assertSame(BaseViewState.Default, contract.getViewState().value)
        } finally { store.clear(); drainOwnedMain() }
    }

    @Test fun interfaceRxOverloadsDeliverFixedPayloadsAndOriginalFailureWithoutFalseCompletion() {
        val model = MvvmModel()
        val contract: IBaseMvvmViewModel = model
        val store = ViewModelStore().also { it.put("owned-mvvm-rx", model) }
        val states = mutableListOf<BaseViewState>()
        val values = mutableListOf<Int>()
        val failures = mutableListOf<Throwable>()
        val observer = Observer<BaseViewState> { states += it }
        val original = IllegalStateException("owned-rx-failure")
        contract.getViewState().observeForever(observer)
        try {
            contract.launchCallBackRxjava(Observable.just(91), IViewModelResultCallBack.OnSuccess { values += it })
            assertEquals(listOf(91), values)
            assertEquals(listOf(BaseViewState.Loading, BaseViewState.Success), states)
            states.clear()
            contract.launchCallBackRxjava(Observable.just(92), IViewModelResultCallBack.OnSuccess { values += it },
                IViewModelResultCallBack.OnFailure { failures += it })
            assertEquals(listOf(91, 92), values)
            assertEquals(listOf(BaseViewState.Loading, BaseViewState.Success), states)
            assertTrue(failures.isEmpty())
            states.clear()
            contract.launchCallBackRxjava(Observable.error<Int>(original),
                IViewModelResultCallBack.OnSuccess { fail("failure must not succeed") },
                IViewModelResultCallBack.OnFailure { failures += it })
            assertEquals(listOf(BaseViewState.Loading, BaseViewState.Error(msg = "owned-rx-failure")), states)
            assertEquals(1, failures.size)
            assertSame(original, failures.single())
            states.clear()
            contract.launchCallBackRxjava(Observable.error<Int>(original),
                IViewModelResultCallBack.OnSuccess { fail("failure must not succeed") })
            assertEquals(listOf(BaseViewState.Loading, BaseViewState.Error(msg = "owned-rx-failure")), states)
            assertEquals(listOf(91, 92), values)
            assertEquals(1, failures.size)
        } finally { contract.getViewState().removeObserver(observer); store.clear() }
    }

    private fun TestScope.drainOwnedMain() {
        repeat(8) { runCurrent(); shadowOf(Looper.getMainLooper()).idle() }
    }
}
