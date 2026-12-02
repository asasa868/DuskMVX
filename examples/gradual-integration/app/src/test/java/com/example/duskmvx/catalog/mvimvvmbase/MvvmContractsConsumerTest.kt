package com.example.duskmvx.catalog.mvimvvmbase

import android.os.Looper
import android.widget.TextView
import com.example.duskmvx.gradual.ExistingApplication
import com.lzq.dawn.base.model.IBaseRootRepository
import com.lzq.dawn.base.state.BaseViewState
import com.lzq.dawn.base.view.IBaseRootView
import com.lzq.dawn.mvvm.IViewModelResultCallBack
import com.lzq.dawn.mvvm.m.BaseMvvmRepository
import com.lzq.dawn.mvvm.v.BaseMvvmView
import com.lzq.dawn.mvvm.vm.BaseMvvmViewModel
import com.lzq.dawn.mvvm.vm.IBaseMvvmViewModel
import io.reactivex.rxjava3.android.plugins.RxAndroidPlugins
import io.reactivex.rxjava3.core.Observable
import io.reactivex.rxjava3.plugins.RxJavaPlugins
import io.reactivex.rxjava3.schedulers.Schedulers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * @projectName DuskMVX 渐进接入示例
 * @author task27
 * @date : Created by task27 on 2026-12-01 00:30:00
 * @version 1.0.0
 * @description 经公开 MVVM 接口与外部子类验证仓库、模型、回调与视图工厂契约。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], application = ExistingApplication::class)
@OptIn(ExperimentalCoroutinesApi::class)
class MvvmContractsConsumerTest {
    private val dispatcher = StandardTestDispatcher()
    private val previousIo = RxJavaPlugins.getIoSchedulerHandler()
    private val previousInitMain = RxAndroidPlugins.getInitMainThreadSchedulerHandler()
    private val previousMain = RxAndroidPlugins.getOnMainThreadSchedulerHandler()

    @Before
    fun installOwnedSchedulers() {
        Dispatchers.setMain(dispatcher)
        RxJavaPlugins.setIoSchedulerHandler { Schedulers.trampoline() }
        RxAndroidPlugins.setInitMainThreadSchedulerHandler { Schedulers.trampoline() }
        RxAndroidPlugins.setMainThreadSchedulerHandler { Schedulers.trampoline() }
    }

    @After
    fun restorePreviousSchedulers() {
        try {
            RxJavaPlugins.setIoSchedulerHandler(previousIo)
            RxAndroidPlugins.setInitMainThreadSchedulerHandler(previousInitMain)
            RxAndroidPlugins.setMainThreadSchedulerHandler(previousMain)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun nestedResultCallbackInterfaceCarriesAFixedPayload() {
        val delivered = mutableListOf<Int>()
        val callback: IViewModelResultCallBack.OnSuccess<Int> =
            IViewModelResultCallBack.OnSuccess { delivered += it }

        callback.onSuccess(31)

        assertEquals(listOf(31), delivered)
    }

    @Test
    fun mvvmRepositoryTypeAndConstructorArePubliclyCallable() {
        val repository = ConsumerMvvmRepository()

        assertEquals(ConsumerMvvmRepository::class.java, repository.javaClass)
        assertTrue(repository is BaseMvvmRepository)
        assertTrue(repository is IBaseRootRepository)

        val values = runBlocking {
            repository.requestToFlow<Int> { emit(41) }.toList()
        }
        assertEquals(listOf(41), values)
    }

    @Test
    fun mvvmViewModelTypeLazilyOwnsItsRepository() {
        val model = ConsumerMvvmModel()
        assertTrue(model is BaseMvvmViewModel<*>)
        assertEquals(0, model.creations)

        val first = model.repositoryFromBase()
        assertSame(first, model.repositoryFromBase())
        assertEquals(1, model.creations)

        val contract: IBaseMvvmViewModel = model
        assertSame(model.getViewState(), contract.getViewState())
    }

    @Test
    fun interfaceFlowOverloadsDeliverValuesAndStates() = runTest(dispatcher) {
        val model = ConsumerMvvmModel()
        val contract: IBaseMvvmViewModel = model
        val values = mutableListOf<Int>()

        contract.launchCallBackFlow(flowOf(21, 22), IViewModelResultCallBack.OnSuccess { values += it })
        drainMain()
        assertEquals(listOf(21, 22), values)
        assertEquals(BaseViewState.Success, contract.getViewState().value)

        val original = IllegalStateException("流程失败")
        var failure: Throwable? = null
        contract.launchCallBackFlow(
            flow<Int> { throw original },
            IViewModelResultCallBack.OnSuccess { fail("失败路径不得成功") },
            IViewModelResultCallBack.OnFailure { failure = it },
        )
        drainMain()
        assertSame(original, failure)
        assertEquals(BaseViewState.Error(msg = "流程失败"), contract.getViewState().value)
    }

    @Test
    fun interfaceRxOverloadsDeliverValuesAndStates() {
        val model = ConsumerMvvmModel()
        val contract: IBaseMvvmViewModel = model
        val values = mutableListOf<Int>()

        contract.launchCallBackRxjava(Observable.just(23), IViewModelResultCallBack.OnSuccess { values += it })
        assertEquals(listOf(23), values)
        assertEquals(BaseViewState.Success, contract.getViewState().value)

        val original = IllegalStateException("响应失败")
        var failure: Throwable? = null
        contract.launchCallBackRxjava(
            Observable.error<Int>(original),
            IViewModelResultCallBack.OnSuccess { fail("失败路径不得成功") },
            IViewModelResultCallBack.OnFailure { failure = it },
        )
        assertSame(original, failure)
        assertEquals(BaseViewState.Error(msg = "响应失败"), contract.getViewState().value)
    }

    @Test
    fun baseMvvmViewInterfaceCallsExactFactoriesAndRootInitializers() {
        val implementation = ConsumerMvvmView(RuntimeEnvironment.getApplication())
        val view: BaseMvvmView<ConsumerTextBinding, IBaseMvvmViewModel> = implementation

        val binding = view.createBinding()
        assertEquals("mvvm-base-root", (binding.root as TextView).text.toString())
        assertSame(implementation.model, view.createViewModel())
        assertEquals(0, view.getLayoutId())

        val root: IBaseRootView = view
        root.initView()
        root.initData()
        root.initRequest()
        root.initObserver()
        assertEquals(
            listOf("initView", "initData", "initRequest", "initObserver"),
            implementation.calls,
        )
    }

    private fun TestScope.drainMain() {
        repeat(8) {
            runCurrent()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }
}
