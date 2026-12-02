package com.example.duskmvx.catalog.mvimvvmbase

import android.content.res.Configuration
import com.example.duskmvx.gradual.ExistingApplication
import com.lzq.dawn.base.app.BaseApplication
import com.lzq.dawn.base.app.BaseApplicationLifecycle
import com.lzq.dawn.base.controller.BaseRootViewModel
import com.lzq.dawn.base.controller.IBaseRootViewModel
import com.lzq.dawn.base.model.BaseRootRepository
import com.lzq.dawn.base.model.IBaseRootRepository
import com.lzq.dawn.base.state.BaseViewState
import com.lzq.dawn.base.state.ViewStateException
import com.lzq.dawn.base.view.IBaseRootView
import com.lzq.dawn.util.network.NetworkType
import io.reactivex.rxjava3.android.plugins.RxAndroidPlugins
import io.reactivex.rxjava3.plugins.RxJavaPlugins
import io.reactivex.rxjava3.schedulers.Schedulers
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * @projectName DuskMVX 渐进接入示例
 * @author task27
 * @date : Created by task27 on 2026-12-01 00:30:00
 * @version 1.0.0
 * @description 经公开接口与外部子类验证 base 状态、控制器、仓库、视图和 Application 契约。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], application = ExistingApplication::class)
class BaseContractsConsumerTest {
    private val previousIo = RxJavaPlugins.getIoSchedulerHandler()
    private val previousInitMain = RxAndroidPlugins.getInitMainThreadSchedulerHandler()
    private val previousMain = RxAndroidPlugins.getOnMainThreadSchedulerHandler()

    @Before
    fun installOwnedSchedulers() {
        RxJavaPlugins.setIoSchedulerHandler { Schedulers.trampoline() }
        RxAndroidPlugins.setInitMainThreadSchedulerHandler { Schedulers.trampoline() }
        RxAndroidPlugins.setMainThreadSchedulerHandler { Schedulers.trampoline() }
    }

    @After
    fun restorePreviousSchedulers() {
        RxJavaPlugins.setIoSchedulerHandler(previousIo)
        RxAndroidPlugins.setInitMainThreadSchedulerHandler(previousInitMain)
        RxAndroidPlugins.setMainThreadSchedulerHandler(previousMain)
    }

    @Test
    fun baseViewStateSubtypesAndErrorCompanionKeepFixedValues() {
        val states: List<BaseViewState> = listOf(
            BaseViewState.Default,
            BaseViewState.Loading,
            BaseViewState.Success,
            BaseViewState.Empty,
            BaseViewState.Result,
            BaseViewState.Error(403, "无权限"),
        )

        assertEquals(6, states.size)
        assertSame(BaseViewState.Default, states[0])
        assertEquals("Default", BaseViewState.Default.toString())
        assertEquals("Loading", BaseViewState.Loading.toString())
        assertEquals("Success", BaseViewState.Success.toString())
        assertEquals("Empty", BaseViewState.Empty.toString())
        assertEquals("Result", BaseViewState.Result.toString())
        assertNotEquals(BaseViewState.Default, BaseViewState.Loading)
        val companion: BaseViewState.Error.Companion = BaseViewState.Error.Companion
        assertEquals(-1, companion.DEFAULT)
        assertEquals(-2, companion.VIEW_STATE)

        val error: BaseViewState.Error = BaseViewState.Error(403, "无权限")
        assertEquals(403, error.code)
        assertEquals("无权限", error.msg)
    }

    @Test
    fun viewStateExceptionTypeKeepsOwnedMessageAndCause() {
        val cause = IllegalArgumentException("原始原因")
        val exception: ViewStateException = ViewStateException("业务错误", cause)

        assertTrue(exception is Exception)
        assertEquals("业务错误", exception.message)
        assertSame(cause, exception.cause)
    }

    @Test
    fun rootControllerInterfaceCreatesItsOwnedRepository() {
        val owner = ConsumerRootViewModel()
        assertTrue(owner is BaseRootViewModel<*>)

        val contract: IBaseRootViewModel<ConsumerRootRepository> = owner
        assertSame(owner.repository, contract.createModel())
        assertSame(owner.repository, contract.createModel())
        assertEquals(2, owner.creations)
    }

    @Test
    fun rootRepositoryInterfaceDeliversFlowAndRxValues() {
        val repository: IBaseRootRepository = ConsumerRootRepository()
        assertTrue(repository is BaseRootRepository)

        val flowValues = runBlocking {
            repository.requestToFlow<Int> { emit(11); emit(12) }.toList()
        }
        assertEquals(listOf(11, 12), flowValues)

        val values = mutableListOf<Int>()
        val failures = mutableListOf<Throwable>()
        var completions = 0
        val original = IllegalArgumentException("仓库失败")

        repository.requestToRxjava({ 13 }, { values += it }, { failures += it }, { completions++ })
        assertEquals(listOf(13), values)
        assertEquals(1, completions)
        assertTrue(failures.isEmpty())

        repository.requestToRxjava<Int>({ throw original }, { fail("失败路径不得成功") },
            { failures += it }, { completions++ })
        assertEquals(1, failures.size)
        assertSame(original, failures.single())
        assertEquals(1, completions)
    }

    @Test
    fun rootViewInterfaceInvokesEachInitializationMethod() {
        val view: IBaseRootView = ConsumerRootView()

        view.initView()
        view.initData()
        view.initRequest()
        view.initObserver()

        assertEquals(
            listOf("initView", "initData", "initRequest", "initObserver"),
            (view as ConsumerRootView).calls,
        )
    }

    @Test
    fun baseApplicationNetworkHookIsCallableThroughPublicSubclass() {
        val application = ConsumerBaseApplication()
        assertTrue(application is BaseApplication)

        application.onConnected(NetworkType.NETWORK_WIFI)
        application.onDisconnected()

        assertEquals(listOf(true, false), application.connected)
    }

    @Test
    fun applicationLifecycleInterfaceReceivesEachCallback() {
        val lifecycle: BaseApplicationLifecycle = ConsumerApplicationLifecycle()
        val application = RuntimeEnvironment.getApplication()
        assertNotNull(application)

        lifecycle.attachBaseContext(application)
        lifecycle.onCreate(application)
        lifecycle.onTerminate(application)
        lifecycle.onLowMemory(application)
        lifecycle.onConfigurationChanged(Configuration())
        assertEquals("consumer-foreground", lifecycle.initForeground().single().invoke())
        lifecycle.initBackground()

        assertEquals(
            listOf(
                "attachBaseContext", "onCreate", "onTerminate", "onLowMemory",
                "onConfigurationChanged", "initForeground", "initBackground",
            ),
            (lifecycle as ConsumerApplicationLifecycle).calls,
        )
    }
}
