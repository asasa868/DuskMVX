package com.example.duskmvx.catalog.activitystate

import android.app.Activity
import android.os.Bundle
import androidx.lifecycle.Lifecycle
import com.lzq.dawn.util.components.acivity.ActivityLifecycleCallbacks
import com.lzq.dawn.util.components.acivity.ActivityLifecycleImpl
import com.lzq.dawn.util.components.acivity.OnAppStatusChangedListener
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date 2026-11-30
 * @version 1.0.0
 * @description 验证活动栈快照、前后台变化、回调作用域及生命周期清理。
 */
@RunWith(RobolectricTestRunner::class)
@Config(
    application = ActivityStateTestApplication::class,
    sdk = [34],
)
class ActivityLifecycleImplCatalogTest {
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
    fun registeredLifecycleTracksStackForegroundAndUnregistersFromApplication() {
        val lifecycle = fixture.newLifecycle()
        val statuses = mutableListOf<String>()
        val statusListener = object : OnAppStatusChangedListener {
            override fun onForeground(activity: Activity?) {
                statuses += "前台"
            }

            override fun onBackground(activity: Activity?) {
                statuses += "后台"
            }
        }
        lifecycle.addOnAppStatusChangedListener(statusListener)
        val callbacks = RecordingActivityLifecycleCallbacks()
        lifecycle.addActivityLifecycleCallbacks(callbacks)
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()

        val controller = fixture.create(ActivityStatePrimaryActivity::class.java)
        val activity = controller.get()
        val callbackEvents = callbacks.events.toList()

        assertEquals(listOf(activity), lifecycle.activityList)
        assertSame(activity, lifecycle.topActivity)
        assertTrue(lifecycle.isAppForeground)
        assertSame(fixture.application, lifecycle.applicationByReflect)
        assertEquals(listOf("前台"), statuses)
        assertEquals(
            listOf(
                "changed:ON_CREATE" to activity,
                "created" to activity,
                "changed:ON_START" to activity,
                "started" to activity,
                "changed:ON_RESUME" to activity,
                "resumed" to activity,
            ),
            callbackEvents,
        )

        fixture.pauseAndStop(activity)

        assertFalse(lifecycle.isAppForeground)
        assertEquals(listOf("前台", "后台"), statuses)
        assertEquals(
            callbackEvents + listOf(
                "changed:ON_PAUSE" to activity,
                "paused" to activity,
                "changed:ON_STOP" to activity,
                "stopped" to activity,
            ),
            callbacks.events,
        )

        val eventsBeforeUnregister = callbacks.events.toList()
        lifecycle.removeOnAppStatusChangedListener(statusListener)
        lifecycle.removeActivityLifecycleCallbacks(callbacks)
        fixture.destroy(activity)
        assertTrue(lifecycle.activityList.isEmpty())

        lifecycle.unInit(fixture.application)
        val next = fixture.create(ActivityStateSecondaryActivity::class.java).get()
        fixture.destroy(next)
        assertEquals(listOf("前台", "后台"), statuses)
        assertEquals(eventsBeforeUnregister, callbacks.events)
        assertEquals(
            listOf(
                "changed:ON_CREATE" to activity,
                "created" to activity,
                "changed:ON_START" to activity,
                "started" to activity,
                "changed:ON_RESUME" to activity,
                "resumed" to activity,
                "changed:ON_PAUSE" to activity,
                "paused" to activity,
                "changed:ON_STOP" to activity,
                "stopped" to activity,
            ),
            callbacks.events,
        )
    }

    @Test
    fun nestedFixtureRestoresCallbackRemovalDuringDispatchWithoutSkippingTheNextListener() {
        val lifecycle = ActivityLifecycleImpl.INSTANCE
        val activity = fixture.create(ActivityStatePrimaryActivity::class.java).get()
        val events = mutableListOf<String>()
        val removing = object : ActivityLifecycleCallbacks() {
            override fun onActivityPaused(activity: Activity) {
                events += "自移除"
                lifecycle.removeActivityLifecycleCallbacks(activity, this)
            }
        }
        val retained = object : ActivityLifecycleCallbacks() {
            override fun onActivityPaused(activity: Activity) {
                events += "保留"
            }
        }
        lifecycle.addActivityLifecycleCallbacks(activity, removing)
        lifecycle.addActivityLifecycleCallbacks(activity, retained)
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()

        ActivityStateFixture().use { nested ->
            assertSame(fixture.application, nested.application)
        }
        lifecycle.onActivityPaused(activity)

        assertEquals(listOf("自移除", "保留"), events)

        lifecycle.onActivityPaused(activity)

        assertEquals(listOf("自移除", "保留", "保留"), events)
        lifecycle.removeActivityLifecycleCallbacks(activity)
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
    }

    @Test
    fun callbackOverloadsPreserveScopeOrderAndDestroyCleanup() {
        val lifecycle = ActivityLifecycleImpl()
        val first = fixture.create(ActivityStatePrimaryActivity::class.java).get()
        val second = fixture.create(ActivityStateSecondaryActivity::class.java).get()
        val global = RecordingActivityLifecycleCallbacks()
        val firstOnly = RecordingActivityLifecycleCallbacks()
        val firstDestroyOnly = RecordingActivityLifecycleCallbacks()
        val secondOnly = RecordingActivityLifecycleCallbacks()

        lifecycle.addActivityLifecycleCallbacks(global)
        lifecycle.addActivityLifecycleCallbacks(global)
        lifecycle.addActivityLifecycleCallbacks(first, firstOnly)
        lifecycle.addActivityLifecycleCallbacks(first, firstOnly)
        lifecycle.addActivityLifecycleCallbacks(first, firstDestroyOnly)
        lifecycle.addActivityLifecycleCallbacks(second, secondOnly)
        lifecycle.addActivityLifecycleCallbacks(null)
        lifecycle.addActivityLifecycleCallbacks(first, null)
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()

        lifecycle.onActivityPreCreated(first, null)
        lifecycle.onActivityCreated(first, null)
        lifecycle.onActivityPostCreated(first, null)
        lifecycle.onActivityPreCreated(second, null)
        lifecycle.onActivityCreated(second, null)
        lifecycle.onActivityPostCreated(second, null)
        lifecycle.removeActivityLifecycleCallbacks(first, firstOnly)
        lifecycle.onActivityPreStarted(first)
        lifecycle.onActivityStarted(first)
        lifecycle.onActivityPostStarted(first)
        lifecycle.removeActivityLifecycleCallbacks(second)
        lifecycle.onActivityPreStarted(second)
        lifecycle.onActivityStarted(second)
        lifecycle.onActivityPostStarted(second)
        lifecycle.onActivityPreResumed(first)
        lifecycle.onActivityResumed(first)
        lifecycle.onActivityPostResumed(first)
        lifecycle.onActivityPrePaused(first)
        lifecycle.onActivityPaused(first)
        lifecycle.onActivityPostPaused(first)
        lifecycle.onActivityPreStopped(first)
        lifecycle.onActivityStopped(first)
        lifecycle.onActivityPostStopped(first)
        val state = Bundle()
        lifecycle.onActivityPreSaveInstanceState(first, state)
        lifecycle.onActivitySaveInstanceState(first, state)
        lifecycle.onActivityPostSaveInstanceState(first, state)
        lifecycle.onActivityPreDestroyed(first)
        lifecycle.onActivityDestroyed(first)
        lifecycle.onActivityPostDestroyed(first)
        lifecycle.onActivityStarted(first)
        lifecycle.onActivityDestroyed(first)

        lifecycle.removeActivityLifecycleCallbacks(second)
        lifecycle.onActivityPreResumed(second)
        lifecycle.onActivityResumed(second)
        lifecycle.onActivityPostResumed(second)
        lifecycle.removeActivityLifecycleCallbacks(global)
        lifecycle.onActivityPrePaused(second)
        lifecycle.onActivityPaused(second)
        lifecycle.onActivityPostPaused(second)

        val firstGlobal = global.events
        val firstLocal = firstOnly.events
        val firstDestroyEvents = firstDestroyOnly.events
        val secondLocal = secondOnly.events
        assertEquals(
            listOf(
                "changed:ON_CREATE" to first, "created" to first,
                "changed:ON_CREATE" to second, "created" to second,
                "changed:ON_START" to first, "started" to first,
                "changed:ON_START" to second, "started" to second,
                "changed:ON_RESUME" to first, "resumed" to first,
                "changed:ON_PAUSE" to first, "paused" to first,
                "changed:ON_STOP" to first, "stopped" to first,
                "changed:ON_DESTROY" to first, "destroyed" to first,
                "changed:ON_START" to first, "started" to first,
                "changed:ON_DESTROY" to first, "destroyed" to first,
                "changed:ON_RESUME" to second, "resumed" to second,
            ),
            firstGlobal,
        )
        assertEquals(listOf("changed:ON_CREATE" to first, "created" to first), firstLocal)
        assertEquals(
            listOf(
                "changed:ON_CREATE" to first, "created" to first,
                "changed:ON_START" to first, "started" to first,
                "changed:ON_RESUME" to first, "resumed" to first,
                "changed:ON_PAUSE" to first, "paused" to first,
                "changed:ON_STOP" to first, "stopped" to first,
                "changed:ON_DESTROY" to first, "destroyed" to first,
            ),
            firstDestroyEvents,
        )
        assertEquals(listOf("changed:ON_CREATE" to second, "created" to second), secondLocal)
        fixture.destroy(first)
        lifecycle.onActivityPreDestroyed(second)
        fixture.destroy(second)
        lifecycle.onActivityDestroyed(second)
        lifecycle.onActivityPostDestroyed(second)
        assertFalse(lifecycle.activityList.contains(first))
        assertFalse(lifecycle.activityList.contains(second))
    }
}
