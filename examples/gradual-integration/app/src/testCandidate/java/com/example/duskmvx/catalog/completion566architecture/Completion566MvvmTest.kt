package com.example.duskmvx.catalog.completion566architecture

import android.content.Context
import android.os.Bundle
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.Observer
import androidx.lifecycle.ViewModelStore
import androidx.viewbinding.ViewBinding
import com.example.duskmvx.gradual.ExistingApplication
import com.lzq.dawn.base.state.BaseViewState
import com.lzq.dawn.mvvm.IViewModelResultCallBack
import com.lzq.dawn.mvvm.m.BaseMvvmRepository
import com.lzq.dawn.mvvm.v.BaseMvvmActivity
import com.lzq.dawn.mvvm.v.BaseMvvmFragment
import com.lzq.dawn.mvvm.vm.BaseMvvmViewModel
import com.lzq.dawn.util.network.NetworkType
import io.reactivex.rxjava3.android.plugins.RxAndroidPlugins
import io.reactivex.rxjava3.core.Observable
import io.reactivex.rxjava3.plugins.RxJavaPlugins
import io.reactivex.rxjava3.schedulers.Schedulers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date : Created by DuskMVX 示例 on 2026-12-01 22:11:31
 * @version 1.0.0
 * @description 经公开 MVVM 视图模型与页面直接调用核对状态、回调与视图观察；未编译未执行。
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], application = ExistingApplication::class)
class Completion566MvvmTest {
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
    fun restoreOwnedSchedulers() {
        try {
            RxJavaPlugins.setIoSchedulerHandler(previousIo)
            RxAndroidPlugins.setInitMainThreadSchedulerHandler(previousInitMain)
            RxAndroidPlugins.setMainThreadSchedulerHandler(previousMain)
        } finally {
            Dispatchers.resetMain()
        }
    }

    /**
     * 匿名外部子类直接调用 BaseMvvmViewModel 构造器，构造期不创建仓库。
     */
    @Test
    fun baseMvvmViewModelConstructorKeepsRepositoryLazy() {
        val model = object : BaseMvvmViewModel<Completion566MvvmRepository>() {
            var creations = 0

            override fun createModel(): Completion566MvvmRepository {
                creations++
                return Completion566MvvmRepository()
            }
        }

        assertEquals(0, model.creations)
    }

    /**
     * getViewState 每次返回同一个 MutableLiveData 实例。
     */
    @Test
    fun getViewStateReturnsTheSameLiveData() {
        val model = Completion566MvvmModel()

        val first = model.getViewState()
        assertSame(first, model.getViewState())
    }

    /**
     * 两参数 launchCallBackFlow 交付固定序列并以 Success 结束。
     */
    @Test
    fun twoArgumentFlowOverloadDeliversValuesAndSuccess() = runTest(dispatcher) {
        val model = Completion566MvvmModel()
        val store = ViewModelStore().also { it.put("completion-566-flow-two", model) }
        val states = mutableListOf<BaseViewState>()
        val values = mutableListOf<Int>()
        val observer = Observer<BaseViewState> { states += it }
        model.getViewState().observeForever(observer)
        try {
            model.launchCallBackFlow(flowOf(61), IViewModelResultCallBack.OnSuccess { values += it })
            drainOwnedMain()

            assertEquals(listOf(61), values)
            assertEquals(listOf(BaseViewState.Loading, BaseViewState.Success), states)
        } finally {
            model.getViewState().removeObserver(observer)
            store.clear()
            drainOwnedMain()
        }
    }

    /**
     * 三参数 launchCallBackFlow 在失败时保留原始异常与独立错误状态。
     */
    @Test
    fun threeArgumentFlowOverloadKeepsOriginalFailure() = runTest(dispatcher) {
        val model = Completion566MvvmModel()
        val store = ViewModelStore().also { it.put("completion-566-flow-three", model) }
        val original = IllegalStateException("completion-566-flow-failure")
        var failure: Throwable? = null
        try {
            model.launchCallBackFlow(flow<Int> { throw original }, IViewModelResultCallBack.OnSuccess { throw AssertionError("失败路径不得成功") }, IViewModelResultCallBack.OnFailure { failure = it })
            drainOwnedMain()

            assertSame(original, failure)
            assertEquals(BaseViewState.Error(msg = "completion-566-flow-failure"), model.getViewState().value)
        } finally {
            store.clear()
            drainOwnedMain()
        }
    }

    /**
     * 两参数 launchCallBackRxjava 交付固定值并以 Success 结束。
     */
    @Test
    fun twoArgumentRxOverloadDeliversValueAndSuccess() {
        val model = Completion566MvvmModel()
        val values = mutableListOf<Int>()

        model.launchCallBackRxjava(Observable.just(71), IViewModelResultCallBack.OnSuccess { values += it })

        assertEquals(listOf(71), values)
        assertEquals(BaseViewState.Success, model.getViewState().value)
    }

    /**
     * 三参数 launchCallBackRxjava 在错误时保留原始异常并交付失败回调。
     */
    @Test
    fun threeArgumentRxOverloadKeepsOriginalFailure() {
        val model = Completion566MvvmModel()
        val original = IllegalArgumentException("completion-566-rx-failure")
        var failure: Throwable? = null

        model.launchCallBackRxjava(Observable.error<Int>(original), IViewModelResultCallBack.OnSuccess { throw AssertionError("失败路径不得成功") }, IViewModelResultCallBack.OnFailure { failure = it })

        assertSame(original, failure)
        assertEquals(BaseViewState.Error(msg = "completion-566-rx-failure"), model.getViewState().value)
    }

    /**
     * 匿名外部子类直接调用 BaseMvvmActivity 构造器，绑定与模型保持懒创建。
     */
    @Test
    fun baseMvvmActivityConstructorKeepsBindingAndModelLazy() {
        val activity = object : BaseMvvmActivity<Completion566MvvmBinding, Completion566MvvmModel>() {
            private val model = Completion566MvvmModel()
            var bindingCreations = 0
            var modelCreations = 0

            override fun createBinding(): Completion566MvvmBinding {
                bindingCreations++
                return Completion566MvvmBinding(RuntimeEnvironment.getApplication())
            }

            override fun createViewModel(): Completion566MvvmModel {
                modelCreations++
                return model
            }

            override fun initView() = Unit
            override fun initData() = Unit
            override fun initRequest() = Unit
            override fun initObserver() = Unit
        }

        assertEquals(0, activity.bindingCreations)
        assertEquals(0, activity.modelCreations)
    }

    /**
     * onCreate 把绑定根设为内容视图并开始观察视图状态。
     */
    @Test
    fun baseMvvmActivityOnCreateBindsContentAndObservesState() {
        val activity = Robolectric.buildActivity(Completion566MvvmActivity::class.java).get()
        try {
            activity.onCreate(null)

            assertSame(activity.bindingFromBase().root, activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0))
            assertTrue(activity.model.getViewState().hasObservers())
        } finally {
            activity.onDestroy()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    /**
     * 匿名外部子类直接调用 BaseMvvmFragment 构造器，视图创建前不持有绑定。
     */
    @Test
    fun baseMvvmFragmentConstructorDefersBindingUntilViewCreation() {
        val fragment = object : BaseMvvmFragment<Completion566MvvmBinding, Completion566MvvmModel>() {
            private val model = Completion566MvvmModel()

            override fun createBinding(): Completion566MvvmBinding =
                Completion566MvvmBinding(RuntimeEnvironment.getApplication())

            override fun createViewModel(): Completion566MvvmModel = model
            override fun initView() = Unit
            override fun initData() = Unit
            override fun initRequest() = Unit
            override fun initObserver() = Unit
            override fun getNetConnected(): Boolean? = null
            override fun onConnected(networkType: NetworkType?) = Unit
            override fun onDisconnected() = Unit
        }

        assertEquals(null, fragment.view)
    }

    /**
     * onCreateView 直接返回绑定根。
     */
    @Test
    fun baseMvvmFragmentOnCreateViewReturnsTheBindingRoot() {
        val fragment = Completion566MvvmFragment()
        fragment.contextOverride = RuntimeEnvironment.getApplication()
        val inflater = LayoutInflater.from(RuntimeEnvironment.getApplication())

        val view = fragment.onCreateView(inflater, null, null)

        assertSame(fragment.bindingFromBase().root, view)
        assertEquals("completion-566-mvvm-root", (view as android.widget.TextView).text.toString())
    }

    /**
     * onDestroyView 释放绑定，其后访问受保护绑定抛出明确异常。
     */
    @Test
    fun baseMvvmFragmentOnDestroyViewReleasesBinding() {
        val fragment = Completion566MvvmFragment()
        fragment.contextOverride = RuntimeEnvironment.getApplication()
        fragment.onCreateView(LayoutInflater.from(RuntimeEnvironment.getApplication()), null, null)

        fragment.onDestroyView()

        assertThrows(IllegalStateException::class.java) { fragment.bindingFromBase() }
    }

    /**
     * onViewLifecycleCreated 经公开化覆写调用后把状态观察挂到当前视图所有者。
     */
    @Test
    fun baseMvvmFragmentOnViewLifecycleCreatedObserversCurrentViewOwner() {
        val controller = Robolectric.buildActivity(Completion566FragmentHost::class.java).setup()
        shadowOf(Looper.getMainLooper()).idle()
        val fragment = Completion566MvvmFragment()
        try {
            controller.get().supportFragmentManager.beginTransaction()
                .add(Completion566FragmentHost.CONTAINER, fragment, "completion-566-mvvm")
                .commitNow()
            shadowOf(Looper.getMainLooper()).idle()

            fragment.onViewLifecycleCreated(fragment.requireView(), null)

            assertTrue(fragment.model.getViewState().hasActiveObservers())
        } finally {
            controller.pause().stop().destroy()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    private fun TestScope.drainOwnedMain() {
        repeat(8) {
            runCurrent()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }
}

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date : Created by DuskMVX 示例 on 2026-12-01 22:11:31
 * @version 1.0.0
 * @description 提供固定文本根视图，供 MVVM 页面核对绑定身份。
 */
class Completion566MvvmBinding(context: Context) : ViewBinding {
    val text: android.widget.TextView = android.widget.TextView(context).apply { setText("completion-566-mvvm-root") }

    override fun getRoot(): View = text
}

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date : Created by DuskMVX 示例 on 2026-12-01 22:11:31
 * @version 1.0.0
 * @description 复用公开 MVVM 仓库基类的最小实现。
 */
class Completion566MvvmRepository : BaseMvvmRepository()

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date : Created by DuskMVX 示例 on 2026-12-01 22:11:31
 * @version 1.0.0
 * @description 为 MVVM 页面与回调测试提供稳定模型。
 */
class Completion566MvvmModel : BaseMvvmViewModel<Completion566MvvmRepository>() {
    private val repository = Completion566MvvmRepository()

    override fun createModel(): Completion566MvvmRepository = repository
}

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date : Created by DuskMVX 示例 on 2026-12-01 22:11:31
 * @version 1.0.0
 * @description 公开 MVVM 页面夹具，暴露受保护绑定入口供断言。
 */
class Completion566MvvmActivity : BaseMvvmActivity<Completion566MvvmBinding, Completion566MvvmModel>() {
    val model = Completion566MvvmModel()
    var bindingCreations = 0
    var modelCreations = 0

    public override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(androidx.appcompat.R.style.Theme_AppCompat_Light_NoActionBar)
        super.onCreate(savedInstanceState)
    }

    public override fun onDestroy() {
        super.onDestroy()
    }

    override fun createBinding(): Completion566MvvmBinding {
        bindingCreations++
        return Completion566MvvmBinding(this)
    }

    override fun createViewModel(): Completion566MvvmModel {
        modelCreations++
        return model
    }

    override fun initView() = Unit
    override fun initData() = Unit
    override fun initRequest() = Unit
    override fun initObserver() = Unit

    fun bindingFromBase(): Completion566MvvmBinding = mViewBinding

    fun modelFromBase(): Completion566MvvmModel = mViewModel
}

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date : Created by DuskMVX 示例 on 2026-12-01 22:11:31
 * @version 1.0.0
 * @description 公开 MVVM 片段夹具，暴露受保护绑定与视图生命周期钩子。
 */
class Completion566MvvmFragment : BaseMvvmFragment<Completion566MvvmBinding, Completion566MvvmModel>() {
    override fun getNetConnected(): Boolean? = null
    override fun onConnected(networkType: NetworkType?) = Unit
    override fun onDisconnected() = Unit

    val model = Completion566MvvmModel()
    var contextOverride: Context? = null

    override fun createBinding(): Completion566MvvmBinding =
        Completion566MvvmBinding(contextOverride ?: requireContext())

    override fun createViewModel(): Completion566MvvmModel = model

    public override fun onViewLifecycleCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewLifecycleCreated(view, savedInstanceState)
    }

    override fun initView() = Unit
    override fun initData() = Unit
    override fun initRequest() = Unit
    override fun initObserver() = Unit

    fun bindingFromBase(): Completion566MvvmBinding = mViewBinding

    fun modelFromBase(): Completion566MvvmModel = mViewModel
}
