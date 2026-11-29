package com.lzq.dawn.util.components.acivity

import android.app.Activity
import android.os.Looper
import androidx.lifecycle.Lifecycle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** 验证生命周期登记、次序与销毁清理保持既有公开行为。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 34, 37])
class ActivityLifecycleImplCompatibilityTest {
    @Test fun activityCreationAndDestructionKeepSnapshotsIndependent() {
        val lifecycle = ActivityLifecycleImpl()
        Robolectric.buildActivity(Activity::class.java).create().use { controller ->
            val activity = controller.get()
            lifecycle.onActivityCreated(activity, null)
            val snapshot = lifecycle.activityList

            // 先移除系统活动记录，避免空缓存从尚未销毁的控制器重新回填。
            controller.destroy()
            lifecycle.onActivityDestroyed(activity)

            assertTrue(activity.isDestroyed)
            assertEquals(listOf(activity), snapshot)
            assertTrue(lifecycle.activityList.isEmpty())
        }
    }

    @Test fun resumingAnOlderActivityMakesItTheFirstRecordedActivity() {
        val lifecycle = ActivityLifecycleImpl()
        val first = Robolectric.buildActivity(Activity::class.java).get()
        val second = Robolectric.buildActivity(Activity::class.java).get()

        lifecycle.onActivityCreated(first, null)
        lifecycle.onActivityCreated(second, null)
        lifecycle.onActivityResumed(first)

        assertEquals(listOf(first, second), lifecycle.activityList)
    }

    @Test fun globalCallbacksAreDeduplicatedAndSurviveActivityDestruction() {
        val lifecycle = ActivityLifecycleImpl()
        val callbacks = RecordingCallbacks()
        val first = Robolectric.buildActivity(Activity::class.java).get()
        val second = Robolectric.buildActivity(Activity::class.java).get()
        lifecycle.addActivityLifecycleCallbacks(callbacks)
        lifecycle.addActivityLifecycleCallbacks(callbacks)
        shadowOf(Looper.getMainLooper()).idle()

        lifecycle.onActivityCreated(first, null)
        lifecycle.onActivityDestroyed(first)
        lifecycle.onActivityCreated(second, null)

        assertEquals(
            listOf(
                first to Lifecycle.Event.ON_CREATE,
                first to Lifecycle.Event.ON_DESTROY,
                second to Lifecycle.Event.ON_CREATE,
            ),
            events(callbacks),
        )
        lifecycle.removeActivityLifecycleCallbacks(callbacks)
    }

    @Test fun removingGlobalCallbacksStopsFurtherDelivery() {
        val lifecycle = ActivityLifecycleImpl()
        val callbacks = RecordingCallbacks()
        val activity = Robolectric.buildActivity(Activity::class.java).get()
        lifecycle.addActivityLifecycleCallbacks(callbacks)
        shadowOf(Looper.getMainLooper()).idle()
        lifecycle.onActivityCreated(activity, null)

        lifecycle.removeActivityLifecycleCallbacks(callbacks)
        shadowOf(Looper.getMainLooper()).idle()
        lifecycle.onActivityDestroyed(activity)

        assertEquals(listOf(activity to Lifecycle.Event.ON_CREATE), events(callbacks))
    }

    @Test fun activityCallbacksRemainIsolatedFromOtherActivitiesAndGlobalCallbacks() {
        val lifecycle = ActivityLifecycleImpl()
        val global = RecordingCallbacks()
        val firstOnly = RecordingCallbacks()
        val secondOnly = RecordingCallbacks()
        val first = Robolectric.buildActivity(Activity::class.java).get()
        val second = Robolectric.buildActivity(Activity::class.java).get()
        lifecycle.addActivityLifecycleCallbacks(global)
        lifecycle.addActivityLifecycleCallbacks(first, firstOnly)
        lifecycle.addActivityLifecycleCallbacks(second, secondOnly)
        shadowOf(Looper.getMainLooper()).idle()

        lifecycle.onActivityCreated(first, null)
        lifecycle.onActivityCreated(second, null)
        lifecycle.removeActivityLifecycleCallbacks(first)
        shadowOf(Looper.getMainLooper()).idle()
        lifecycle.onActivityDestroyed(first)
        lifecycle.onActivityStarted(second)

        assertEquals(listOf(first to Lifecycle.Event.ON_CREATE), events(firstOnly))
        assertEquals(
            listOf(second to Lifecycle.Event.ON_CREATE, second to Lifecycle.Event.ON_START),
            events(secondOnly),
        )
        assertEquals(
            listOf(
                first to Lifecycle.Event.ON_CREATE,
                second to Lifecycle.Event.ON_CREATE,
                first to Lifecycle.Event.ON_DESTROY,
                second to Lifecycle.Event.ON_START,
            ),
            events(global),
        )
        lifecycle.removeActivityLifecycleCallbacks(global)
        lifecycle.onActivityDestroyed(second)
    }

    @Test fun callbackSubclassReceivesEachConcreteCallbackAfterItsLifecycleEvent() {
        val lifecycle = ActivityLifecycleImpl()
        val callbacks = RecordingCallbacks()
        val activity = Robolectric.buildActivity(Activity::class.java).get()
        lifecycle.addActivityLifecycleCallbacks(callbacks)
        shadowOf(Looper.getMainLooper()).idle()

        lifecycle.onActivityCreated(activity, null)
        lifecycle.onActivityStarted(activity)
        lifecycle.onActivityResumed(activity)
        lifecycle.onActivityPaused(activity)
        lifecycle.onActivityStopped(activity)
        lifecycle.onActivityDestroyed(activity)

        assertEquals(
            listOf(
                "changed:ON_CREATE" to activity, "created" to activity,
                "changed:ON_START" to activity, "started" to activity,
                "changed:ON_RESUME" to activity, "resumed" to activity,
                "changed:ON_PAUSE" to activity, "paused" to activity,
                "changed:ON_STOP" to activity, "stopped" to activity,
                "changed:ON_DESTROY" to activity, "destroyed" to activity,
            ),
            callbacks.calls,
        )
        val publicCallbacks: ActivityLifecycleCallbacks = callbacks
        publicCallbacks.onLifecycleChanged(activity, null)
        assertEquals(activity to null, events(callbacks).last())
        assertEquals("changed:null" to activity, callbacks.calls.last())
        lifecycle.removeActivityLifecycleCallbacks(callbacks)
    }

    @Test fun removingOneActivityCallbackPreservesOtherCallbacksAndScopes() {
        val lifecycle = ActivityLifecycleImpl()
        val shared = RecordingCallbacks()
        val firstRemaining = RecordingCallbacks()
        val first = Robolectric.buildActivity(Activity::class.java).get()
        val second = Robolectric.buildActivity(Activity::class.java).get()
        lifecycle.addActivityLifecycleCallbacks(shared)
        lifecycle.addActivityLifecycleCallbacks(first, shared)
        lifecycle.addActivityLifecycleCallbacks(first, firstRemaining)
        lifecycle.addActivityLifecycleCallbacks(second, shared)
        shadowOf(Looper.getMainLooper()).idle()
        lifecycle.onActivityCreated(first, null)
        lifecycle.onActivityCreated(second, null)

        lifecycle.removeActivityLifecycleCallbacks(first, shared)
        shadowOf(Looper.getMainLooper()).idle()
        lifecycle.onActivityStarted(first)
        lifecycle.onActivityStarted(second)

        assertEquals(
            listOf(
                first to Lifecycle.Event.ON_CREATE, first to Lifecycle.Event.ON_CREATE,
                second to Lifecycle.Event.ON_CREATE, second to Lifecycle.Event.ON_CREATE,
                first to Lifecycle.Event.ON_START,
                second to Lifecycle.Event.ON_START, second to Lifecycle.Event.ON_START,
            ),
            events(shared),
        )
        assertEquals(
            listOf(first to Lifecycle.Event.ON_CREATE, first to Lifecycle.Event.ON_START),
            events(firstRemaining),
        )
        lifecycle.removeActivityLifecycleCallbacks(shared)
        shadowOf(Looper.getMainLooper()).idle()
        lifecycle.onActivityResumed(first)
        lifecycle.onActivityResumed(second)
        assertEquals(
            listOf(
                first to Lifecycle.Event.ON_CREATE, first to Lifecycle.Event.ON_CREATE,
                second to Lifecycle.Event.ON_CREATE, second to Lifecycle.Event.ON_CREATE,
                first to Lifecycle.Event.ON_START,
                second to Lifecycle.Event.ON_START, second to Lifecycle.Event.ON_START,
                second to Lifecycle.Event.ON_RESUME,
            ),
            events(shared),
        )
        assertEquals(
            listOf(
                first to Lifecycle.Event.ON_CREATE,
                first to Lifecycle.Event.ON_START,
                first to Lifecycle.Event.ON_RESUME,
            ),
            events(firstRemaining),
        )
        lifecycle.onActivityDestroyed(first)
        lifecycle.onActivityDestroyed(second)
    }

    @Test fun activityCallbacksAreRemovedAfterDestructionWhileGlobalCallbacksRemain() {
        val lifecycle = ActivityLifecycleImpl()
        val global = RecordingCallbacks()
        val local = RecordingCallbacks()
        val activity = Robolectric.buildActivity(Activity::class.java).get()
        lifecycle.addActivityLifecycleCallbacks(global)
        lifecycle.addActivityLifecycleCallbacks(activity, local)
        lifecycle.addActivityLifecycleCallbacks(activity, local)
        shadowOf(Looper.getMainLooper()).idle()

        lifecycle.onActivityCreated(activity, null)
        lifecycle.onActivityDestroyed(activity)
        lifecycle.onActivityStarted(activity)

        assertEquals(
            listOf(activity to Lifecycle.Event.ON_CREATE, activity to Lifecycle.Event.ON_DESTROY),
            events(local),
        )
        assertEquals(
            listOf(
                activity to Lifecycle.Event.ON_CREATE,
                activity to Lifecycle.Event.ON_DESTROY,
                activity to Lifecycle.Event.ON_START,
            ),
            events(global),
        )
        lifecycle.removeActivityLifecycleCallbacks(global)
        lifecycle.onActivityDestroyed(activity)
    }

    private fun events(callbacks: RecordingCallbacks): List<Pair<Activity, Lifecycle.Event?>> {
        return callbacks.events.toList()
    }

    /** 普通消费者子类记录实际虚方法分派，不替换库实现或读取私有登记容器。 */
    private class RecordingCallbacks : ActivityLifecycleCallbacks() {
        val events = mutableListOf<Pair<Activity, Lifecycle.Event?>>()
        val calls = mutableListOf<Pair<String, Activity>>()

        override fun onActivityCreated(activity: Activity) {
            calls += "created" to activity
        }

        override fun onActivityStarted(activity: Activity) {
            calls += "started" to activity
        }

        override fun onActivityResumed(activity: Activity) {
            calls += "resumed" to activity
        }

        override fun onActivityPaused(activity: Activity) {
            calls += "paused" to activity
        }

        override fun onActivityStopped(activity: Activity) {
            calls += "stopped" to activity
        }

        override fun onActivityDestroyed(activity: Activity) {
            calls += "destroyed" to activity
        }

        override fun onLifecycleChanged(activity: Activity, event: Lifecycle.Event?) {
            events.add(activity to event)
            calls += "changed:$event" to activity
        }
    }
}
