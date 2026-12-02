package com.example.duskmvx.catalog.completion566architecture

import android.content.Context
import android.os.Bundle
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.viewbinding.ViewBinding
import com.example.duskmvx.gradual.ExistingApplication
import com.lzq.dawn.base.state.BaseViewState
import com.lzq.dawn.mvi.view.i.BaseMviIntent
import com.lzq.dawn.mvi.view.m.BaseMviRepository
import com.lzq.dawn.mvi.view.v.BaseMviActivity
import com.lzq.dawn.mvi.view.v.BaseMviFragment
import com.lzq.dawn.util.network.NetworkType
import com.lzq.dawn.mvi.view.v.BaseMviViewModel
import com.lzq.dawn.mvi.view.v.IBaseMviView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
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
 * @description 经公开 MVI 页面与视图接口直接调用核对绑定、输出与生命周期；未编译未执行。
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], application = ExistingApplication::class)
class Completion566MviPagesTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun installMainDispatcher() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun restoreMainDispatcher() {
        Dispatchers.resetMain()
        BaseViewState.Result.data = null
    }

    /**
     * BaseMviActivity 的公开子类可作为声明类型使用。
     */
    @Test
    fun baseMviActivityTypeIsUsableAsDeclaredSupertype() {
        val activity: BaseMviActivity<Completion566MviRepository, Completion566MviModel, Completion566TextBinding, BaseMviIntent> =
            Completion566MviActivity()

        assertTrue(activity is BaseMviActivity<*, *, *, *>)
    }

    /**
     * 匿名外部子类直接调用 BaseMviActivity 构造器，绑定与模型保持懒创建。
     */
    @Test
    fun baseMviActivityConstructorKeepsBindingAndModelLazy() {
        val activity = object : BaseMviActivity<Completion566MviRepository, Completion566MviModel, Completion566TextBinding, BaseMviIntent>() {
            var bindingCreations = 0
            var modelCreations = 0
            private val model = Completion566MviModel()

            override fun createBinding(): Completion566TextBinding {
                bindingCreations++
                return Completion566TextBinding(RuntimeEnvironment.getApplication())
            }

            override fun createViewModel(): Completion566MviModel {
                modelCreations++
                return model
            }

            override fun outputIntentModel(intent: BaseMviIntent) = Unit
            override fun initView() = Unit
            override fun initData() = Unit
            override fun initRequest() = Unit
            override fun initObserver() = Unit
        }

        assertEquals(0, activity.bindingCreations)
        assertEquals(0, activity.modelCreations)
    }

    /**
     * onDestroy 取消输出收集，销毁后新结果不再到达视图回调。
     */
    @Test
    fun baseMviActivityOnDestroyStopsOutputCollection() = runTest(dispatcher) {
        val controller = Robolectric.buildActivity(Completion566MviActivity::class.java).setup()
        shadowOf(Looper.getMainLooper()).idle()
        val activity = controller.get()
        try {
            controller.pause().stop()
            shadowOf(Looper.getMainLooper()).idle()
            activity.outputs.clear()
            activity.onDestroy()
            activity.model.flowResult(BaseMviIntent(), flowOf(31)) { BaseMviIntent() }
            runCurrent()

            assertTrue(activity.outputs.isEmpty())
        } finally {
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    /**
     * onOutput 以指定状态重建收集，创建态即可接住同步输出。
     */
    @Test
    fun baseMviActivityOnOutputStartsCollectionForTheGivenState() = runTest(dispatcher) {
        val controller = Robolectric.buildActivity(Completion566MviActivity::class.java).setup()
        shadowOf(Looper.getMainLooper()).idle()
        val activity = controller.get()
        try {
            activity.outputs.clear()
            activity.onOutput(Lifecycle.State.CREATED)
            activity.model.flowResult(BaseMviIntent(), flowOf(41)) { BaseMviIntent() }
            runCurrent()

            assertEquals(listOf("Loading", "Result", "Success"), activity.outputs)
        } finally {
            controller.pause().stop().destroy()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    /**
     * onRootContentReady 绑定内容根并建立输出收集。
     */
    @Test
    fun baseMviActivityOnRootContentReadyBindsContentAndStartsOutput() = runTest(dispatcher) {
        val controller = Robolectric.buildActivity(Completion566MviActivity::class.java)
        val activity = controller.get()
        try {
            activity.onCreate(null)
            activity.onRootContentReady()

            assertSame(
                activity.bindingFromBase().root,
                activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0),
            )
            activity.model.flowResult(BaseMviIntent(), flowOf(51)) { BaseMviIntent() }
            runCurrent()
            assertEquals(listOf("Loading", "Result", "Success"), activity.outputs)
        } finally {
            activity.onDestroy()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    /**
     * outputIntentModel 由基类收集协程调用时收到真实意图。
     */
    @Test
    fun baseMviActivityOutputIntentModelReceivesDispatchedIntent() {
        val activity = Completion566MviActivity()
        val intent = BaseMviIntent(BaseViewState.Empty)

        activity.outputIntentModel(intent)

        assertEquals(listOf("Empty"), activity.outputs)
    }

    /**
     * BaseMviFragment 的公开子类可作为声明类型使用。
     */
    @Test
    fun baseMviFragmentTypeIsUsableAsDeclaredSupertype() {
        val fragment: BaseMviFragment<Completion566MviRepository, Completion566MviModel, Completion566TextBinding, BaseMviIntent> =
            Completion566MviFragment()

        assertTrue(fragment is BaseMviFragment<*, *, *, *>)
    }

    /**
     * 匿名外部子类直接调用 BaseMviFragment 构造器，绑定在视图创建前为空。
     */
    @Test
    fun baseMviFragmentConstructorDefersBindingUntilViewCreation() {
        val fragment = object : BaseMviFragment<Completion566MviRepository, Completion566MviModel, Completion566TextBinding, BaseMviIntent>() {
            private val model = Completion566MviModel()

            override fun createBinding(): Completion566TextBinding =
                Completion566TextBinding(RuntimeEnvironment.getApplication())

            override fun createViewModel(): Completion566MviModel = model
            override fun outputViewIntent(intent: BaseMviIntent) = Unit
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
     * onCreateView 直接返回绑定根，未附加宿主也不额外创建活动生命周期。
     */
    @Test
    fun baseMviFragmentOnCreateViewReturnsTheBindingRoot() {
        val fragment = Completion566MviFragment()
        fragment.contextOverride = RuntimeEnvironment.getApplication()
        val inflater = LayoutInflater.from(RuntimeEnvironment.getApplication())

        val view = fragment.onCreateView(inflater, null, null)

        assertSame(fragment.bindingFromBase().root, view)
        assertEquals("completion-566-root", (view as TextView).text.toString())
    }

    /**
     * onDestroyView 释放当前视图绑定，之后访问受保护绑定抛出明确异常。
     */
    @Test
    fun baseMviFragmentOnDestroyViewReleasesBinding() {
        val fragment = Completion566MviFragment()
        fragment.contextOverride = RuntimeEnvironment.getApplication()
        fragment.onCreateView(LayoutInflater.from(RuntimeEnvironment.getApplication()), null, null)

        fragment.onDestroyView()

        assertThrows(IllegalStateException::class.java) { fragment.bindingFromBase() }
    }

    /**
     * onOutput 在片段视图生命周期内建立收集并交付完整状态序列。
     */
    @Test
    fun baseMviFragmentOnOutputStartsCollectionForTheGivenState() = runTest(dispatcher) {
        val controller = Robolectric.buildActivity(Completion566FragmentHost::class.java).setup()
        shadowOf(Looper.getMainLooper()).idle()
        val fragment = Completion566MviFragment()
        try {
            controller.get().supportFragmentManager.beginTransaction()
                .add(Completion566FragmentHost.CONTAINER, fragment, "completion-566-mvi")
                .commitNow()
            runCurrent()
            fragment.outputs.clear()
            fragment.onOutput(Lifecycle.State.CREATED)
            fragment.model.flowResult(BaseMviIntent(), flowOf(61)) { BaseMviIntent() }
            runCurrent()

            assertEquals(listOf("Loading", "Result", "Success"), fragment.outputs)
        } finally {
            controller.pause().stop().destroy()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    /**
     * onViewLifecycleCreated 在真实宿主挂载且视图生命周期存在后直接调用：钩子计数加一，输出收集仍工作。
     */
    @Test
    fun baseMviFragmentOnViewLifecycleCreatedIsDirectlyCallable() = runTest(dispatcher) {
        val controller = Robolectric.buildActivity(Completion566FragmentHost::class.java).setup()
        shadowOf(Looper.getMainLooper()).idle()
        val fragment = Completion566MviFragment()
        try {
            controller.get().supportFragmentManager.beginTransaction()
                .add(Completion566FragmentHost.CONTAINER, fragment, "completion-566-mvi-hook")
                .commitNow()
            runCurrent()
            fragment.outputs.clear()
            fragment.onViewLifecycleCreated(fragment.requireView(), null)
            fragment.model.flowResult(BaseMviIntent(), flowOf(81)) { BaseMviIntent() }
            runCurrent()

            assertEquals(2, fragment.hookCalls)
            assertEquals(listOf("Loading", "Result", "Success"), fragment.outputs)
        } finally {
            controller.pause().stop().destroy()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    /**
     * 受保护 mViewModel getter 经子类 public 入口真实取值：视图重建前后始终返回同一模型实例。
     */
    @Test
    fun baseMviFragmentModelExposerKeepsTheOwnedModelAcrossViewRecreation() = runTest(dispatcher) {
        val controller = Robolectric.buildActivity(Completion566FragmentHost::class.java).setup()
        shadowOf(Looper.getMainLooper()).idle()
        val manager = controller.get().supportFragmentManager
        val fragment = Completion566MviFragment()
        try {
            manager.beginTransaction()
                .add(Completion566FragmentHost.CONTAINER, fragment, "completion-566-model")
                .commitNow()
            runCurrent()
            val owned = fragment.modelFromBase()
            val firstBinding = fragment.bindingFromBase()
            assertSame(fragment.model, owned)
            assertSame(owned, fragment.modelFromBase())
            manager.beginTransaction().detach(fragment).commitNow()
            runCurrent()
            assertSame(owned, fragment.modelFromBase())
            manager.beginTransaction().attach(fragment).commitNow()
            runCurrent()
            assertSame(owned, fragment.modelFromBase())
            assertNotSame(firstBinding, fragment.bindingFromBase())
        } finally {
            if (fragment.isAdded) manager.beginTransaction().remove(fragment).commitNow()
            controller.pause().stop().destroy()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    /**
     * outputViewIntent 是视图侧抽象回调，直接调用记录精确状态。
     */
    @Test
    fun baseMviFragmentOutputViewIntentReceivesDispatchedIntent() {
        val fragment = Completion566MviFragment()
        val intent = BaseMviIntent(BaseViewState.Empty)

        fragment.outputViewIntent(intent)

        assertEquals(listOf("Empty"), fragment.outputs)
    }

    /**
     * IBaseMviView 可作为静态接收者，工厂回调返回页面持有的精确实例。
     */
    @Test
    fun interfaceCreateBindingAndCreateViewModelReturnOwnedInstances() {
        // createBinding 需要真实 Activity 上下文创建 TextView，先经 Robolectric 附着再调用。
        val fixture = Robolectric.buildActivity(Completion566MviActivity::class.java).get()
        val view: IBaseMviView<Completion566MviRepository, Completion566TextBinding, Completion566MviModel, BaseMviIntent> = fixture

        val binding = view.createBinding()
        assertEquals("completion-566-root", binding.text.text.toString())
        val created = view.createViewModel()
        assertSame(fixture.model, created)
        assertTrue(view is IBaseMviView<*, *, *, *>)
    }

    /**
     * IBaseMviView 的默认 getLayoutId 固定返回 0。
     */
    @Test
    fun interfaceGetLayoutIdReturnsZero() {
        val view: IBaseMviView<Completion566MviRepository, Completion566TextBinding, Completion566MviModel, BaseMviIntent> =
            Completion566MviActivity()

        assertEquals(0, view.getLayoutId())
    }

    /**
     * IBaseMviView 的 onOutput 经接口接收者调用后开始交付页面输出。
     */
    @Test
    fun interfaceOnOutputStartsDeliveryThroughTheViewContract() = runTest(dispatcher) {
        val controller = Robolectric.buildActivity(Completion566MviActivity::class.java).setup()
        shadowOf(Looper.getMainLooper()).idle()
        val activity = controller.get()
        val view: IBaseMviView<Completion566MviRepository, Completion566TextBinding, Completion566MviModel, BaseMviIntent> = activity
        try {
            activity.outputs.clear()
            view.onOutput(Lifecycle.State.CREATED)
            activity.model.flowResult(BaseMviIntent(), flowOf(71)) { BaseMviIntent() }
            runCurrent()

            assertInterfaceOutputs(view, activity.outputs)
        } finally {
            controller.pause().stop().destroy()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    /**
     * 断言接口接收者本身与页面输出，避免只核对字符串集合。
     */
    private fun assertInterfaceOutputs(
        view: IBaseMviView<Completion566MviRepository, Completion566TextBinding, Completion566MviModel, BaseMviIntent>,
        outputs: List<String>,
    ) {
        assertTrue(view is IBaseMviView<*, *, *, *>)
        assertEquals(listOf("Loading", "Result", "Success"), outputs)
    }
}

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date : Created by DuskMVX 示例 on 2026-12-01 22:11:31
 * @version 1.0.0
 * @description 提供固定文本根视图，供 MVI 页面核对绑定身份。
 */
class Completion566TextBinding(context: Context) : ViewBinding {
    val text: TextView = TextView(context).apply { setText("completion-566-root") }

    override fun getRoot(): View = text
}

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date : Created by DuskMVX 示例 on 2026-12-01 22:11:31
 * @version 1.0.0
 * @description 复用公开 MVI 仓库基类的最小实现。
 */
class Completion566MviRepository : BaseMviRepository()

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date : Created by DuskMVX 示例 on 2026-12-01 22:11:31
 * @version 1.0.0
 * @description 记录输入意图并为页面提供固定模型的公开实现。
 */
class Completion566MviModel : BaseMviViewModel<BaseMviIntent, Completion566MviRepository>() {
    val inputs = mutableListOf<BaseMviIntent>()
    private val repository = Completion566MviRepository()

    override fun createModel(): Completion566MviRepository = repository

    public override fun handleIntent(intent: BaseMviIntent) {
        inputs += intent
    }
}

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date : Created by DuskMVX 示例 on 2026-12-01 22:11:31
 * @version 1.0.0
 * @description 公开 MVI 页面夹具，记录状态输出并暴露受保护绑定入口供断言。
 */
class Completion566MviActivity :
    BaseMviActivity<Completion566MviRepository, Completion566MviModel, Completion566TextBinding, BaseMviIntent>() {
    val model = Completion566MviModel()
    var bindingCreations = 0
    var modelCreations = 0
    val outputs = mutableListOf<String>()

    public override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(androidx.appcompat.R.style.Theme_AppCompat_Light_NoActionBar)
        super.onCreate(savedInstanceState)
    }

    public override fun onDestroy() {
        super.onDestroy()
    }

    override fun createBinding(): Completion566TextBinding {
        bindingCreations++
        return Completion566TextBinding(this)
    }

    override fun createViewModel(): Completion566MviModel {
        modelCreations++
        return model
    }

    public override fun onRootContentReady() {
        super.onRootContentReady()
    }

    override fun outputIntentModel(intent: BaseMviIntent) {
        outputs += intent.mViewState.toString()
    }

    override fun initView() = Unit
    override fun initData() = Unit
    override fun initRequest() = Unit
    override fun initObserver() = Unit

    fun bindingFromBase(): Completion566TextBinding = mViewBinding

    fun modelFromBase(): Completion566MviModel = mViewModel
}

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date : Created by DuskMVX 示例 on 2026-12-01 22:11:31
 * @version 1.0.0
 * @description 公开 MVI 片段夹具，暴露受保护绑定与视图生命周期钩子。
 */
class Completion566MviFragment :
    BaseMviFragment<Completion566MviRepository, Completion566MviModel, Completion566TextBinding, BaseMviIntent>() {
    override fun getNetConnected(): Boolean? = null
    override fun onConnected(networkType: NetworkType?) = Unit
    override fun onDisconnected() = Unit

    val model = Completion566MviModel()
    var bindingCreations = 0
    var hookCalls = 0
    var contextOverride: Context? = null
    val outputs = mutableListOf<String>()

    override fun createBinding(): Completion566TextBinding {
        bindingCreations++
        return Completion566TextBinding(contextOverride ?: requireContext())
    }

    override fun createViewModel(): Completion566MviModel = model

    public override fun onViewLifecycleCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewLifecycleCreated(view, savedInstanceState)
        hookCalls++
    }

    override fun outputViewIntent(intent: BaseMviIntent) {
        outputs += intent.mViewState.toString()
    }

    override fun initView() = Unit
    override fun initData() = Unit
    override fun initRequest() = Unit
    override fun initObserver() = Unit

    fun bindingFromBase(): Completion566TextBinding = mViewBinding

    fun modelFromBase(): Completion566MviModel = mViewModel
}

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date : Created by DuskMVX 示例 on 2026-12-01 22:11:31
 * @version 1.0.0
 * @description 为片段事务提供稳定容器宿主。
 */
class Completion566FragmentHost : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(FrameLayout(this).apply { id = CONTAINER })
    }

    companion object {
        const val CONTAINER = 0x271766
    }
}
