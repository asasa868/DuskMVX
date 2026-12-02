package com.example.duskmvx.catalog.activitystate

import androidx.lifecycle.Lifecycle
import com.lzq.dawn.util.components.acivity.ActivityLifecycleCallbacks
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date 2026-11-30
 * @version 1.0.0
 * @description 验证自定义活动生命周期回调的构造、事件入口与参数传递。
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = ActivityStateTestApplication::class, sdk = [34])
class ActivityLifecycleCallbacksCatalogTest {
    private lateinit var fixture: ActivityStateFixture

    @Before
    fun setUp() {
        fixture = ActivityStateFixture()
    }

    @After
    fun tearDown() {
        fixture.close()
    }

    @Test
    fun callbackMethodsReceiveTheExactActivityAndLifecycleEvent() {
        val controller = fixture.create(ActivityStatePrimaryActivity::class.java)
        val activity = controller.get()
        val baseCallbacks = ActivityLifecycleCallbacks()
        val recording = RecordingActivityLifecycleCallbacks()
        val callbacks: ActivityLifecycleCallbacks = recording

        callbacks.onActivityCreated(activity)
        callbacks.onActivityStarted(activity)
        callbacks.onActivityResumed(activity)
        callbacks.onActivityPaused(activity)
        callbacks.onActivityStopped(activity)
        callbacks.onActivityDestroyed(activity)
        callbacks.onLifecycleChanged(activity, Lifecycle.Event.ON_CREATE)

        assertSame(ActivityLifecycleCallbacks::class.java, baseCallbacks.javaClass)
        assertTrue(ActivityLifecycleCallbacks::class.java.isAssignableFrom(recording.javaClass))
        assertSame(activity, controller.get())
        assertEquals(
            listOf(
                "created" to activity,
                "started" to activity,
                "resumed" to activity,
                "paused" to activity,
                "stopped" to activity,
                "destroyed" to activity,
                "changed:ON_CREATE" to activity,
            ),
            recording.events,
        )
    }
}
