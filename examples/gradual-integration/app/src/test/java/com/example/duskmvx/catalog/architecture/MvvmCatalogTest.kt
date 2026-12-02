package com.example.duskmvx.catalog.architecture

import android.os.Looper
import androidx.lifecycle.Observer
import androidx.lifecycle.ViewModelStore
import com.lzq.dawn.base.state.BaseViewState
import com.lzq.dawn.mvvm.IViewModelResultCallBack
import com.lzq.dawn.mvvm.m.BaseMvvmRepository
import com.lzq.dawn.mvvm.vm.BaseMvvmViewModel
import io.reactivex.rxjava3.android.plugins.RxAndroidPlugins
import io.reactivex.rxjava3.core.Observable
import io.reactivex.rxjava3.plugins.RxJavaPlugins
import io.reactivex.rxjava3.schedulers.Schedulers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.test.resetMain
import org.junit.After
import org.junit.Before
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date 2026-11-29T11:40:00+08:00
 * @version 0.0.32
 * @description 验证双异步入口的成功失败、仓库变换与取消边界。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
@OptIn(ExperimentalCoroutinesApi::class)
class MvvmCatalogTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun installOwnedSchedulers() {
        Dispatchers.setMain(dispatcher)
        RxJavaPlugins.setIoSchedulerHandler { Schedulers.trampoline() }
        RxAndroidPlugins.setInitMainThreadSchedulerHandler { Schedulers.trampoline() }
        RxAndroidPlugins.setMainThreadSchedulerHandler { Schedulers.trampoline() }
    }

    @After
    fun releaseOwnedSchedulers() {
        Dispatchers.resetMain()
        RxJavaPlugins.reset()
        RxAndroidPlugins.reset()
    }

    @Test
    fun flowSuccessOverloadsDeliverValuesAndCompleteTheirState() = runTest(dispatcher) {
        val model = CatalogMvvmModel()
        val store = ViewModelStore().also { it.put("示例", model) }
        val states = mutableListOf<BaseViewState>()
        val values = mutableListOf<Int>()
        val observer = Observer<BaseViewState> { states += it }
        model.getViewState().observeForever(observer)
        try {
            model.launchCallBackFlow(flowOf(1, 2), IViewModelResultCallBack.OnSuccess { values += it })
            drainMain()
            assertEquals(listOf(1, 2), values)
            assertEquals(listOf(BaseViewState.Loading, BaseViewState.Success), states)
            states.clear()
            model.launchCallBackFlow(flowOf(3), IViewModelResultCallBack.OnSuccess { values += it },
                IViewModelResultCallBack.OnFailure { throw AssertionError("成功路径不应失败", it) })
            drainMain()
            assertEquals(listOf(1, 2, 3), values)
            assertEquals(listOf(BaseViewState.Loading, BaseViewState.Success), states)
        } finally { model.getViewState().removeObserver(observer); store.clear(); drainMain() }
    }

    @Test
    fun flowFailureOverloadsExposeTheMessageAndOriginalFailure() = runTest(dispatcher) {
        val model = CatalogMvvmModel()
        val store = ViewModelStore().also { it.put("示例", model) }
        val original = IllegalStateException("受控失败")
        var failure: Throwable? = null
        try {
            model.launchCallBackFlow(flow<Int> { throw original }, IViewModelResultCallBack.OnSuccess { fail("不得成功") },
                IViewModelResultCallBack.OnFailure { failure = it })
            drainMain()
            assertSame(original, failure)
            assertEquals(BaseViewState.Error(msg = "受控失败"), model.getViewState().value)
            model.launchCallBackFlow(flow<Int> { throw original }, IViewModelResultCallBack.OnSuccess { fail("不得成功") })
            drainMain()
            assertEquals(BaseViewState.Error(msg = "受控失败"), model.getViewState().value)
        } finally { store.clear(); drainMain() }
    }

    @Test
    fun rxSuccessAndFailureOverloadsDeliverTheirObservableResults() {
        val model = CatalogMvvmModel()
        val values = mutableListOf<Int>()
        var failure: Throwable? = null
        val original = IllegalStateException("响应失败")

        model.launchCallBackRxjava(Observable.just(4), IViewModelResultCallBack.OnSuccess { values += it })
        assertEquals(listOf(4), values)
        assertEquals(BaseViewState.Success, model.getViewState().value)
        model.launchCallBackRxjava(Observable.just(5), IViewModelResultCallBack.OnSuccess { values += it },
            IViewModelResultCallBack.OnFailure { fail("不得失败") })
        assertEquals(listOf(4, 5), values)
        model.launchCallBackRxjava(Observable.error<Int>(original), IViewModelResultCallBack.OnSuccess { fail("不得成功") })
        assertEquals(BaseViewState.Error(msg = "响应失败"), model.getViewState().value)
        model.launchCallBackRxjava(Observable.error<Int>(original), IViewModelResultCallBack.OnSuccess { fail("不得成功") },
            IViewModelResultCallBack.OnFailure { failure = it })
        assertSame(original, failure)
    }

    @Test
    fun repositoryFlowAndRxTransformValuesAndPropagateControlledFailures() = runBlocking {
        val repository = CatalogMvvmRepository()
        val values = mutableListOf<Int>()
        var completed = false
        var failure: Throwable? = null
        val original = IllegalArgumentException("参数错误")

        assertEquals(listOf(7, 8), repository.requestToFlow<Int> { emit(7); emit(8) }.toList())
        repository.requestToRxjava({ 9 }, { values += it }, { failure = it }, { completed = true })
        assertEquals(listOf(9), values)
        assertTrue(completed)
        assertNull(failure)
        completed = false
        repository.requestToRxjava<Int>({ throw original }, { fail("不得成功") }, { failure = it }, { completed = true })
        assertSame(original, failure)
        assertFalse(completed)
    }

    @Test
    fun cancellationDoesNotConvertAnAbortedRequestIntoABusinessError() = runTest(dispatcher) {
        val model = CatalogMvvmModel()
        val store = ViewModelStore().also { it.put("示例", model) }
        var failure: Throwable? = null
        try {
            model.launchCallBackFlow(flow<Int> { throw CancellationException("页面已销毁") },
                IViewModelResultCallBack.OnSuccess { fail("不得成功") },
                IViewModelResultCallBack.OnFailure { failure = it })
            drainMain()
            assertNull(failure)
            assertFalse(model.getViewState().value is BaseViewState.Error)
        } finally { store.clear(); drainMain() }
    }

    private fun TestScope.drainMain() {
        repeat(8) { runCurrent(); shadowOf(Looper.getMainLooper()).idle() }
    }
}

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date 2026-11-29T11:40:00+08:00
 * @version 0.0.32
 * @description 直接复用仓库的流与响应式请求入口。
 */
class CatalogMvvmRepository : BaseMvvmRepository()

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date 2026-11-29T11:40:00+08:00
 * @version 0.0.32
 * @description 在既有应用中按需创建状态模型。
 */
class CatalogMvvmModel : BaseMvvmViewModel<CatalogMvvmRepository>() {
    override fun createModel() = CatalogMvvmRepository()
}
