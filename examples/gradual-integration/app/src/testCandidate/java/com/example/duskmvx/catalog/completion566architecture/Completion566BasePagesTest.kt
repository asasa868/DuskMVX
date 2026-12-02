package com.example.duskmvx.catalog.completion566architecture

import android.app.Dialog
import android.os.Bundle
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import com.example.duskmvx.gradual.ExistingApplication
import com.lzq.dawn.base.RegisterEventBus
import org.greenrobot.eventbus.Subscribe
import com.lzq.dawn.base.view.BaseRootActivity
import com.lzq.dawn.base.view.BaseRootFragment
import com.lzq.dawn.base.view.IBaseRootView
import com.lzq.dawn.tools.EventBusUtils
import com.lzq.dawn.util.network.NetworkUtils
import com.lzq.dawn.util.network.NetworkType
import com.lzq.dawn.view.ShapeLoadingDialog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date : Created by DuskMVX 示例 on 2026-12-01 22:11:31
 * @version 1.0.0
 * @description 经公开根页面与视图接口直接调用核对初始化、弹窗与释放；未编译未执行。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], application = ExistingApplication::class)
class Completion566BasePagesTest {

    /**
     * BaseRootActivity 的公开子类可作为声明类型使用。
     */
    @Test
    fun baseRootActivityTypeIsUsableAsDeclaredSupertype() {
        val activity: BaseRootActivity = Completion566RootActivity()

        assertTrue(activity is BaseRootActivity)
    }

    /**
     * 匿名外部子类直接调用 BaseRootActivity 构造器后可返回自有布局。
     */
    @Test
    fun baseRootActivityConstructorIsDirectlyCallable() {
        val activity = object : BaseRootActivity() {
            override fun getLayoutId(): Int = 0
            override fun initView() = Unit
            override fun initData() = Unit
            override fun initRequest() = Unit
            override fun initObserver() = Unit
        }

        assertEquals(0, activity.getLayoutId())
    }

    /**
     * onCreate 按内容就绪、四项初始化的固定顺序回调。
     */
    @Test
    fun baseRootActivityOnCreateKeepsInitializationOrder() {
        val controller = Robolectric.buildActivity(Completion566RootActivity::class.java)
        val activity = controller.get()
        try {
            activity.onCreate(null)

            assertEquals(listOf("ready", "initView", "initData", "initRequest", "initObserver"), activity.events)
        } finally {
            activity.onDestroy()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    /**
     * onDestroy 解除网络与事件总线注册。
     */
    @Test
    fun baseRootActivityOnDestroyReleasesRegistrations() {
        val controller = Robolectric.buildActivity(Completion566AnnotatedRootActivity::class.java)
        val activity = controller.get()
        try {
            activity.onCreate(null)
            assertTrue(EventBusUtils.isRegistered(activity))
            activity.onDestroy()

            assertFalse(EventBusUtils.isRegistered(activity))
            assertFalse(NetworkUtils.isRegisteredNetworkStatusChangedListener(activity))
        } finally {
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    /**
     * 受保护 onRootContentReady 经公开化覆写直接调用一次。
     */
    @Test
    fun baseRootActivityOnRootContentReadyIsDirectlyCallable() {
        val activity = Completion566RootActivity()

        activity.onRootContentReady()

        assertEquals(listOf("ready"), activity.events)
    }

    /**
     * showLoading 创建并显示带固定文本的真实弹窗。
     */
    @Test
    fun baseRootActivityShowLoadingShowsConfiguredDialog() {
        val controller = Robolectric.buildActivity(Completion566RootActivity::class.java).setup()
        val activity = controller.get()
        try {
            activity.showLoading("completion-566-loading")

            assertRootLoadingShown(activity, "completion-566-loading")
        } finally {
            activity.hideLoading()
            controller.pause().stop().destroy()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    /**
     * hideLoading 关闭由 showLoading 创建的同一弹窗。
     */
    @Test
    fun baseRootActivityHideLoadingDismissesTheOwnedDialog() {
        val controller = Robolectric.buildActivity(Completion566RootActivity::class.java).setup()
        val activity = controller.get()
        try {
            activity.showLoading("completion-566-hide")
            val dialog = requireNotNull(ShadowDialog.getLatestDialog())
            activity.hideLoading()

            assertRootLoadingDismissed(activity, dialog)
        } finally {
            controller.pause().stop().destroy()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    /**
     * BaseRootFragment 的公开子类可作为声明类型使用。
     */
    @Test
    fun baseRootFragmentTypeIsUsableAsDeclaredSupertype() {
        val fragment: BaseRootFragment = Completion566RootFragment()

        assertTrue(fragment is BaseRootFragment)
    }

    /**
     * 匿名外部子类直接调用 BaseRootFragment 构造器，视图创建前为空。
     */
    @Test
    fun baseRootFragmentConstructorIsDirectlyCallable() {
        val fragment = object : BaseRootFragment() {
            override fun getLayoutId(): Int = 0
            override fun initView() = Unit
            override fun initData() = Unit
            override fun initRequest() = Unit
            override fun initObserver() = Unit
            // BaseRootFragment 同时实现 OnNetworkStatusChangedListener，外部子类需补齐网络回调。
            override fun getNetConnected(): Boolean? = null
            override fun onConnected(networkType: NetworkType?) = Unit
            override fun onDisconnected() = Unit
        }

        assertNull(fragment.view)
    }

    /**
     * onCreateView 直接按布局标识膨胀根视图。
     */
    @Test
    fun baseRootFragmentOnCreateViewInflatesConfiguredLayout() {
        val fragment = Completion566RootFragment()
        val inflater = LayoutInflater.from(RuntimeEnvironmentHolder.application)

        val view = fragment.onCreateView(inflater, null, null)

        assertEquals(android.R.id.text1, view!!.id)
    }

    /**
     * onViewCreated 注册网络监听并按钩子、四项初始化顺序回调。
     */
    @Test
    fun baseRootFragmentOnViewCreatedKeepsHookAndInitializationOrder() {
        val fragment = Completion566RootFragment()
        val view = fragment.onCreateView(
            LayoutInflater.from(RuntimeEnvironmentHolder.application),
            null,
            null,
        )!!

        fragment.onViewCreated(view, null)

        assertEquals(listOf("onViewLifecycleCreated", "initView", "initData", "initRequest"), fragment.events)
        assertTrue(NetworkUtils.isRegisteredNetworkStatusChangedListener(fragment))
        fragment.onDestroyView()
        fragment.onDestroy()
    }

    /**
     * 受保护 onViewLifecycleCreated 经公开化覆写直接调用一次。
     */
    @Test
    fun baseRootFragmentOnViewLifecycleCreatedIsDirectlyCallable() {
        val fragment = Completion566RootFragment()
        val view = View(RuntimeEnvironmentHolder.application)

        fragment.onViewLifecycleCreated(view, null)

        assertEquals(1, fragment.hookCalls)
    }

    /**
     * onDestroyView 注销网络监听并释放视图。
     */
    @Test
    fun baseRootFragmentOnDestroyViewUnregistersNetworkListener() {
        val fragment = Completion566RootFragment()
        val view = fragment.onCreateView(
            LayoutInflater.from(RuntimeEnvironmentHolder.application),
            null,
            null,
        )!!
        fragment.onViewCreated(view, null)

        fragment.onDestroyView()

        assertFalse(NetworkUtils.isRegisteredNetworkStatusChangedListener(fragment))
    }

    /**
     * onDestroy 解除注解驱动的 EventBus 注册。
     */
    @Test
    fun baseRootFragmentOnDestroyUnregistersEventBus() {
        val fragment = Completion566AnnotatedRootFragment()
        val view = fragment.onCreateView(
            LayoutInflater.from(RuntimeEnvironmentHolder.application),
            null,
            null,
        )!!
        fragment.onViewCreated(view, null)
        assertTrue(EventBusUtils.isRegistered(fragment))

        fragment.onDestroy()

        assertFalse(EventBusUtils.isRegistered(fragment))
    }

    /**
     * hideLoading 关闭片段持有的真实弹窗。
     */
    @Test
    fun baseRootFragmentHideLoadingDismissesTheOwnedDialog() {
        val controller = Robolectric.buildActivity(Completion566FragmentHost::class.java).setup()
        val activity = controller.get()
        val fragment = Completion566RootFragment()
        try {
            activity.supportFragmentManager.beginTransaction()
                .add(Completion566FragmentHost.CONTAINER, fragment, "completion-566-base")
                .commitNow()
            fragment.showLoading("completion-566-fragment")
            val dialog = requireNotNull(ShadowDialog.getLatestDialog())
            fragment.hideLoading()

            assertFragmentLoadingDismissed(fragment, dialog)
        } finally {
            controller.pause().stop().destroy()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    /**
     * IBaseRootView 的 showLoading 经接口接收者调用显示同一弹窗。
     */
    @Test
    fun interfaceShowLoadingShowsConfiguredDialog() {
        val controller = Robolectric.buildActivity(Completion566RootActivity::class.java).setup()
        val activity = controller.get()
        val root: IBaseRootView = activity
        try {
            root.showLoading("completion-566-interface-loading")

            assertInterfaceLoadingShown(root, "completion-566-interface-loading")
        } finally {
            root.hideLoading()
            controller.pause().stop().destroy()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    /**
     * IBaseRootView 的 hideLoading 经接口接收者关闭同一弹窗。
     */
    @Test
    fun interfaceHideLoadingDismissesTheOwnedDialog() {
        val controller = Robolectric.buildActivity(Completion566RootActivity::class.java).setup()
        val activity = controller.get()
        val root: IBaseRootView = activity
        try {
            root.showLoading("completion-566-interface-hide")
            val dialog = requireNotNull(ShadowDialog.getLatestDialog())
            root.hideLoading()

            assertInterfaceLoadingDismissed(root, dialog)
        } finally {
            controller.pause().stop().destroy()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    /**
     * 断言页面自身未结束且弹窗展示了固定文本。
     */
    private fun assertRootLoadingShown(activity: BaseRootActivity, expected: String) {
        assertFalse(activity.isFinishing)
        val dialog = requireNotNull(ShadowDialog.getLatestDialog())
        assertTrue(dialog.isShowing)
        assertEquals(expected, (dialog as ShapeLoadingDialog).builder.mLoadText)
    }

    /**
     * 断言页面自身未结束且弹窗已关闭。
     */
    private fun assertRootLoadingDismissed(activity: BaseRootActivity, dialog: Dialog) {
        assertFalse(activity.isFinishing)
        assertFalse(dialog.isShowing)
    }

    /**
     * 断言片段仍附加且弹窗已关闭。
     */
    private fun assertFragmentLoadingDismissed(fragment: BaseRootFragment, dialog: Dialog) {
        assertTrue(fragment.isAdded)
        assertFalse(dialog.isShowing)
    }

    /**
     * 断言接口接收者指向真实页面且弹窗展示了固定文本。
     */
    private fun assertInterfaceLoadingShown(root: IBaseRootView, expected: String) {
        assertTrue((root as BaseRootActivity).isFinishing.not())
        val dialog = requireNotNull(ShadowDialog.getLatestDialog())
        assertTrue(dialog.isShowing)
        assertEquals(expected, (dialog as ShapeLoadingDialog).builder.mLoadText)
    }

    /**
     * 断言接口接收者指向真实页面且弹窗已关闭。
     */
    private fun assertInterfaceLoadingDismissed(root: IBaseRootView, dialog: Dialog) {
        assertTrue((root as BaseRootActivity).isFinishing.not())
        assertFalse(dialog.isShowing)
    }

    /**
     * 提供不依赖 Robolectric 类型导入歧义的 Application 访问点。
     */
    private object RuntimeEnvironmentHolder {
        val application: android.app.Application
            get() = org.robolectric.RuntimeEnvironment.getApplication()
    }
}

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date : Created by DuskMVX 示例 on 2026-12-01 22:11:31
 * @version 1.0.0
 * @description 公开根页面夹具，记录基类回调顺序并公开受保护钩子。
 */
open class Completion566RootActivity : BaseRootActivity() {
    val events = mutableListOf<String>()

    public override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(androidx.appcompat.R.style.Theme_AppCompat_Light_NoActionBar)
        super.onCreate(savedInstanceState)
    }

    public override fun onDestroy() {
        super.onDestroy()
    }

    override fun getLayoutId(): Int = 0

    public override fun onRootContentReady() {
        super.onRootContentReady()
        events += "ready"
    }

    override fun initView() {
        events += "initView"
    }

    override fun initData() {
        events += "initData"
    }

    override fun initRequest() {
        events += "initRequest"
    }

    override fun initObserver() {
        events += "initObserver"
    }
}

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date : Created by DuskMVX 示例 on 2026-12-01 22:11:31
 * @version 1.0.0
 * @description 带注解页面，验证创建与销毁期间的事件总线注册状态。
 */
@RegisterEventBus
class Completion566AnnotatedRootActivity : Completion566RootActivity() {
    /** EventBus 注册要求宿主至少有一个 @Subscribe 方法，这里提供最小订阅入口。 */
    @Subscribe
    fun onAnyEvent(event: Any) = Unit
}

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date : Created by DuskMVX 示例 on 2026-12-01 22:11:31
 * @version 1.0.0
 * @description 公开根片段夹具，记录基类回调顺序并公开受保护钩子。
 */
open class Completion566RootFragment : BaseRootFragment() {
    override fun getNetConnected(): Boolean? = null
    override fun onConnected(networkType: NetworkType?) = Unit
    override fun onDisconnected() = Unit

    val events = mutableListOf<String>()
    var hookCalls = 0

    override fun getLayoutId(): Int = android.R.layout.simple_list_item_1

    public override fun onViewLifecycleCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewLifecycleCreated(view, savedInstanceState)
        hookCalls++
        events += "onViewLifecycleCreated"
    }

    override fun initView() {
        events += "initView"
    }

    override fun initData() {
        events += "initData"
    }

    override fun initRequest() {
        events += "initRequest"
    }

    override fun initObserver() {
        events += "initObserver"
    }
}

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date : Created by DuskMVX 示例 on 2026-12-01 22:11:31
 * @version 1.0.0
 * @description 带注解片段，验证销毁时的事件总线注册状态。
 */
@RegisterEventBus
class Completion566AnnotatedRootFragment : Completion566RootFragment() {
    /** EventBus 注册要求宿主至少有一个 @Subscribe 方法，这里提供最小订阅入口。 */
    @Subscribe
    fun onAnyEvent(event: Any) = Unit
}
