package com.example.duskmvx.catalog.completion567activity

import android.app.Activity
import android.os.Looper
import com.example.duskmvx.catalog.activitystate.ActivityStateFixture
import com.example.duskmvx.catalog.activitystate.ActivityStatePrimaryActivity
import com.example.duskmvx.catalog.activitystate.ActivityStateSecondaryActivity
import com.example.duskmvx.catalog.activitystate.ActivityStateTestApplication
import com.example.duskmvx.catalog.activitystate.RecordingActivityLifecycleCallbacks
import com.lzq.dawn.util.components.acivity.ActivityLifecycleImpl
import com.lzq.dawn.util.components.acivity.ActivityUtils
import com.lzq.dawn.util.components.acivity.OnAppStatusChangedListener
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date 2026-12-01T23:55:23+08:00
 * @version 1.2.0
 * @description 以外部消费者视角验证活动生命周期门面的 Singleton 表、注册入口与图标读取，均为静态草稿，未编译未执行。
 *
 * 前置条件：Robolectric API 34；ActivityStateFixture 负责清理旧会话、重新注册单例并在关闭时销毁自有活动。
 * 清理约定：每个用例在 finally 或 After 中移除本用例注册的回调，夹具关闭时注销单例并恢复原应用状态。
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = ActivityStateTestApplication::class, sdk = [34])
class Completion567LifecycleAndResourcesTest {
    private lateinit var fixture: ActivityStateFixture

    @Before
    fun setUp() {
        fixture = ActivityStateFixture()
    }

    @After
    fun tearDown() {
        fixture.close()
    }

    /**
     * 用途：证明公开的 OnAppStatusChangedListener 类型可被外部实现，且 onForeground 收到刚创建的活动。
     * 初始化：夹具清空单例监听表并向当前应用注册生命周期单例。
     * 调用：addOnAppStatusChangedListener(recorder)，随后创建 ActivityStatePrimaryActivity。
     * 参数：监听器为固定实现，活动为固定类，无额外参数。
     * 预期：仅收到一次 foreground 事件，且事件携带的活动就是新建活动。
     * 边界：本用例只覆盖前台首建；后台事件由另一用例单独验证。
     * 清理：finally 中移除监听器，夹具关闭时销毁活动并恢复单例状态。
     */
    @Test
    fun statusListenerTypeReceivesForegroundWithTheCreatedActivity() {
        val recorder = RecordingStatusListener()
        val listener: OnAppStatusChangedListener = recorder
        assertSame(RecordingStatusListener::class.java, listener.javaClass)
        val lifecycle = ActivityLifecycleImpl.INSTANCE
        lifecycle.addOnAppStatusChangedListener(listener)
        try {
            val activity = fixture.create(ActivityStatePrimaryActivity::class.java).get()

            assertEquals(listOf("foreground" to activity), recorder.events)
        } finally {
            lifecycle.removeOnAppStatusChangedListener(listener)
        }
    }

    /**
     * 用途：证明 onBackground 在最后一个前台活动停止时收到停止中的活动。
     * 初始化：夹具清空单例监听表并向当前应用注册生命周期单例。
     * 调用：注册监听器后创建活动，再 pauseAndStop 该活动。
     * 参数：监听器为固定实现，活动为固定类，无额外参数。
     * 预期：事件序列固定为 foreground(activity) 后 background(activity)。
     * 边界：活动必须真正经历 START/RESUME 与 PAUSE/STOP，未创建活动不触发。
     * 清理：finally 中移除监听器，夹具关闭时销毁活动并恢复单例状态。
     */
    @Test
    fun statusListenerReceivesBackgroundWithTheStoppingActivity() {
        val recorder = RecordingStatusListener()
        val lifecycle = ActivityLifecycleImpl.INSTANCE
        lifecycle.addOnAppStatusChangedListener(recorder)
        try {
            val activity = fixture.create(ActivityStatePrimaryActivity::class.java).get()
            assertEquals(listOf("foreground" to activity), recorder.events)

            fixture.pauseAndStop(activity)

            assertEquals(
                listOf("foreground" to activity, "background" to activity),
                recorder.events,
            )
        } finally {
            lifecycle.removeOnAppStatusChangedListener(recorder)
        }
    }

    /**
     * 用途：以声明为接口类型的监听器直接调用 onForeground/onBackground，验证回调收到精确活动与固定顺序。
     * 初始化：夹具清空单例监听表并注册当前应用；活动为固定 Primary。
     * 调用：listener.onForeground(activity)，随后 listener.onBackground(activity)。
     * 参数：listener 声明类型为 OnAppStatusChangedListener，实现为固定记录器。
     * 预期：第一次调用后事件固定为 [foreground→activity]；第二次后固定为 [foreground→activity, background→activity]。
     * 边界：本用例验证接口方法的直接调用契约；真实生命周期派发由另一用例保留。
     * 清理：夹具关闭时销毁活动并恢复单例状态。
     */
    @Test
    fun statusListenerCallbacksDeliverDirectInvocationsWithTheExactActivity() {
        val activity = fixture.create(ActivityStatePrimaryActivity::class.java).get()
        val recorder = RecordingStatusListener()
        val listener: OnAppStatusChangedListener = recorder

        listener.onForeground(activity)

        assertEquals(listOf("foreground" to activity), recorder.events)

        listener.onBackground(activity)

        assertEquals(
            listOf("foreground" to activity, "background" to activity),
            recorder.events,
        )
    }

    /**
     * 用途：证明公开 Companion 类型存在，且其 INSTANCE 就是门面实际派发事件使用的登记表。
     * 初始化：夹具清理旧会话并向当前应用重新注册单例。
     * 调用：读取 ActivityLifecycleImpl.Companion，经 companion.INSTANCE 注册回调并创建活动。
     * 参数：无额外参数；活动固定为 ActivityStatePrimaryActivity。
     * 预期：Companion 运行时类名固定；INSTANCE 与公开单例同一；回调按 ON_CREATE/ON_START/ON_RESUME 顺序收到同一活动。
     * 边界：仅覆盖前台首建序列，配置变更与后台分支不在本用例。
     * 清理：finally 中从该实例移除回调并清空主线程队列，夹具关闭时销毁活动。
     */
    @Test
    fun companionTypeAndInstanceExposeTheOperationalRegistry() {
        val companion: ActivityLifecycleImpl.Companion = ActivityLifecycleImpl.Companion
        assertEquals(
            "com.lzq.dawn.util.components.acivity.ActivityLifecycleImpl\$Companion",
            companion.javaClass.name,
        )
        val instance: ActivityLifecycleImpl = companion.INSTANCE
        assertSame(ActivityLifecycleImpl.INSTANCE, instance)

        val callbacks = RecordingActivityLifecycleCallbacks()
        instance.addActivityLifecycleCallbacks(callbacks)
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        try {
            val activity = fixture.create(ActivityStatePrimaryActivity::class.java).get()

            assertEquals(
                listOf(
                    "changed:ON_CREATE" to activity,
                    "created" to activity,
                    "changed:ON_START" to activity,
                    "started" to activity,
                    "changed:ON_RESUME" to activity,
                    "resumed" to activity,
                ),
                callbacks.events,
            )
        } finally {
            instance.removeActivityLifecycleCallbacks(callbacks)
            Shadows.shadowOf(Looper.getMainLooper()).idle()
        }
    }

    /**
     * 用途：证明 init(Application) 把该实例注册到指定应用，并接收该应用创建的活动。
     * 初始化：新建独立 ActivityLifecycleImpl，不依赖既有单例注册。
     * 调用：先注册记录回调，再 lifecycle.init(fixture.application)，随后创建 ActivityStatePrimaryActivity。
     * 参数：应用为夹具当前应用，活动为固定类。
     * 预期：回调固定收到 ON_CREATE/ON_START/ON_RESUME 序列与同一活动，topActivity 指向该活动。
     * 边界：unInit 后新建的活动不再进入该实例的回调序列（证明注销生效）。
     * 清理：finally 中 unInit 并移除回调，确保不残留应用级注册；夹具关闭时销毁活动。
     */
    @Test
    fun initRegistersTheLifecycleWithTheSuppliedApplication() {
        val lifecycle = ActivityLifecycleImpl()
        val callbacks = RecordingActivityLifecycleCallbacks()
        try {
            lifecycle.addActivityLifecycleCallbacks(callbacks)
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            lifecycle.init(fixture.application)

            val activity = fixture.create(ActivityStatePrimaryActivity::class.java).get()
            val createdEvents = listOf(
                "changed:ON_CREATE" to activity,
                "created" to activity,
                "changed:ON_START" to activity,
                "started" to activity,
                "changed:ON_RESUME" to activity,
                "resumed" to activity,
            )
            assertEquals(createdEvents, callbacks.events)
            assertSame(activity, lifecycle.topActivity)

            lifecycle.unInit(fixture.application)
            fixture.create(ActivityStateSecondaryActivity::class.java)

            assertEquals(createdEvents, callbacks.events)
        } finally {
            lifecycle.unInit(fixture.application)
            lifecycle.removeActivityLifecycleCallbacks(callbacks)
            Shadows.shadowOf(Looper.getMainLooper()).idle()
        }
    }

    /**
     * 用途：证明 getActivityIcon(Class) 与 getActivityLogo(Activity) 返回注册时声明的固定资源。
     * 初始化：夹具为 ActivityStatePrimaryActivity 注册 icon=ic_menu_view、logo=ic_menu_manage 的组件信息。
     * 调用：分别以类与活动实例调用图标、标志读取。
     * 参数：类与活动均为固定类型，无额外参数。
     * 预期：返回 Drawable 的 createdFromResId 分别等于 android.R.drawable.ic_menu_view 与 ic_menu_manage。
     * 边界：未注册组件返回 null 的失败分支由既有用例覆盖，本用例只锁定正向资源 ID。
     * 清理：夹具关闭时销毁活动并恢复组件注册状态。
     */
    @Test
    fun activityIconClassAndActivityLogoInstanceReturnDeclaredResources() {
        fixture.registerActivity(ActivityStatePrimaryActivity::class.java)
        val activity = fixture.create(ActivityStatePrimaryActivity::class.java).get()

        val icon = requireNotNull(ActivityUtils.getActivityIcon(ActivityStatePrimaryActivity::class.java))
        assertEquals(android.R.drawable.ic_menu_view, Shadows.shadowOf(icon).createdFromResId)

        val logo = requireNotNull(ActivityUtils.getActivityLogo(activity))
        assertEquals(android.R.drawable.ic_menu_manage, Shadows.shadowOf(logo).createdFromResId)
    }

    /** 记录前后台回调的固定活动与顺序，作为外部消费者实现。 */
    private class RecordingStatusListener : OnAppStatusChangedListener {
        val events = mutableListOf<Pair<String, Activity?>>()

        override fun onForeground(activity: Activity?) {
            events += "foreground" to activity
        }

        override fun onBackground(activity: Activity?) {
            events += "background" to activity
        }
    }
}
