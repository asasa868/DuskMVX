package com.example.duskmvx.catalog.completion1290_components

import com.example.duskmvx.catalog.activitystate.ActivityStateFixture
import com.example.duskmvx.catalog.activitystate.ActivityStatePrimaryActivity
import com.example.duskmvx.catalog.activitystate.ActivityStateTestApplication
import com.example.duskmvx.catalog.activitystate.RecordingActivityLifecycleCallbacks
import com.lzq.dawn.util.components.acivity.ActivityLifecycleImpl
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
 * @date 2026-12-01
 * @version 1.0.0
 * @description 以真实活动生命周期派发证明 Companion.INSTANCE 就是门面实际使用的单例登记表，而不是只比较类型身份。
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = ActivityStateTestApplication::class, sdk = [34])
class ActivityLifecycleCompanionConsumerTest {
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
     * 用途：证明公开 Companion 类型及其 INSTANCE 属性指向 DawnBridge 已注册的活动生命周期单例。
     * 初始化：ActivityStateFixture 清理旧会话并重新向当前应用注册单例。
     * 调用：读取 ActivityLifecycleImpl.Companion 与 ActivityLifecycleImpl.INSTANCE，再经该实例注册回调并创建活动。
     * 参数：无额外参数；固定活动为 ActivityStatePrimaryActivity。
     * 预期：回调按 ON_CREATE/ON_START/ON_RESUME 顺序收到同一活动，且 INSTANCE 与 Companion 暴露的是同一实例。
     * 适用边界：Robolectric API34 前台活动；后台/进程重建分支由既有生命周期用例覆盖。
     */
    @Test
    fun companionInstanceIsTheOperationalLifecycleRegistryUsedByTheFacade() {
        val companion: ActivityLifecycleImpl.Companion = ActivityLifecycleImpl.Companion
        val instance: ActivityLifecycleImpl = ActivityLifecycleImpl.INSTANCE
        assertSame(ActivityLifecycleImpl.Companion, companion)
        assertSame(instance, ActivityLifecycleImpl.INSTANCE)

        val callbacks = RecordingActivityLifecycleCallbacks()
        instance.addActivityLifecycleCallbacks(callbacks)
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()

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
    }
}
