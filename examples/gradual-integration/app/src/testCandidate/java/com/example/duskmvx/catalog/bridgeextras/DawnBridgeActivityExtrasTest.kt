package com.example.duskmvx.catalog.bridgeextras

import android.app.Activity
import android.content.ContextWrapper
import android.content.Intent
import androidx.lifecycle.Lifecycle
import com.example.duskmvx.catalog.activitystate.ActivityStateFixture
import com.example.duskmvx.catalog.activitystate.ActivityStatePrimaryActivity
import com.example.duskmvx.catalog.activitystate.ActivityStateSecondaryActivity
import com.lzq.dawn.DawnBridge
import com.lzq.dawn.util.components.acivity.ActivityLifecycleCallbacks
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * @projectName DuskMVX 渐进接入
 * @author DuskMVX 示例
 * @date 2026-11-30
 * @version 1.0.0候选消费者示例
 * @description 验证 Bridge Activity 代理返回值、启动副作用及公开回调注册作用域。
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = com.example.duskmvx.catalog.activitystate.ActivityStateTestApplication::class, sdk = [34])
class DawnBridgeActivityExtrasTest {
    private lateinit var fixture: ActivityStateFixture

    @Before
    fun initializeOwnedActivityState() {
        fixture = ActivityStateFixture()
    }

    @After
    fun restoreActivityState() {
        fixture.close()
    }

    @Test
    fun activityContextAndLivenessProxiesReturnActualActivityState() {
        val controller = fixture.create(ActivityStatePrimaryActivity::class.java)
        val activity = controller.get()

        assertSame(activity, DawnBridge.getActivityByContext(activity))
        assertSame(activity, DawnBridge.getActivityByContext(ContextWrapper(activity)))
        assertNull(DawnBridge.getActivityByContext(activity.baseContext))
        assertTrue(DawnBridge.isActivityAlive(activity))
        assertNull(DawnBridge.getActivityByContext(fixture.application))
        assertFalse(DawnBridge.isActivityAlive(null))

        activity.finish()
        assertFalse(DawnBridge.isActivityAlive(activity))
    }

    @Test
    fun startHomeActivityRequestsHomeActionWithNewTaskFlag() {
        fixture.registerHomeActivity(ActivityStateSecondaryActivity::class.java)
        fixture.clearLaunches()

        DawnBridge.startHomeActivity()

        val launched = fixture.application.launches.single()
        assertEquals(Intent.ACTION_MAIN, launched.action)
        assertTrue(launched.categories!!.contains(Intent.CATEGORY_HOME))
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK, launched.flags)
    }

    @Test
    fun finishAllActivitiesFinishesEveryLiveRegisteredActivity() {
        val first = fixture.create(ActivityStatePrimaryActivity::class.java).get()
        val second = fixture.create(ActivityStateSecondaryActivity::class.java).get()
        assertTrue(DawnBridge.activityList.contains(first))
        assertTrue(DawnBridge.activityList.contains(second))

        DawnBridge.finishAllActivities()

        assertTrue(first.isFinishing)
        assertTrue(second.isFinishing)
    }

    @Test
    fun globalAndActivityCallbacksRunInScopeThenLifecycleEventOrder() {
        val controller = fixture.create(ActivityStatePrimaryActivity::class.java)
        val activity = controller.get()
        val events = mutableListOf<String>()
        val global = RecordingCallbacks("global", events)
        val local = RecordingCallbacks("local", events)
        DawnBridge.addActivityLifecycleCallbacks(global)
        DawnBridge.addActivityLifecycleCallbacks(activity, local)

        controller.pause()

        assertEquals(
            listOf("local:ON_PAUSE", "local:paused", "global:ON_PAUSE", "global:paused"),
            events
        )
    }

    @Test
    fun removingGlobalRegistrationKeepsSameLocalRegistrationUntilActivityRemoval() {
        val controller = fixture.create(ActivityStatePrimaryActivity::class.java)
        val activity = controller.get()
        val events = mutableListOf<String>()
        val shared = RecordingCallbacks("shared", events)
        DawnBridge.addActivityLifecycleCallbacks(shared)
        DawnBridge.addActivityLifecycleCallbacks(activity, shared)

        DawnBridge.removeActivityLifecycleCallbacks(shared)
        controller.pause()
        assertEquals(listOf("shared:ON_PAUSE", "shared:paused"), events)

        events.clear()
        DawnBridge.removeActivityLifecycleCallbacks(activity)
        controller.resume()
        assertTrue(events.isEmpty())
    }

    @Test
    fun removingOneActivityCallbackLeavesSiblingAndGlobalListenersActive() {
        val controller = fixture.create(ActivityStatePrimaryActivity::class.java)
        val activity = controller.get()
        val events = mutableListOf<String>()
        val removed = RecordingCallbacks("removed", events)
        val sibling = RecordingCallbacks("sibling", events)
        val global = RecordingCallbacks("global", events)
        DawnBridge.addActivityLifecycleCallbacks(global)
        DawnBridge.addActivityLifecycleCallbacks(activity, removed)
        DawnBridge.addActivityLifecycleCallbacks(activity, sibling)

        DawnBridge.removeActivityLifecycleCallbacks(activity, removed)
        controller.pause()

        assertEquals(listOf("sibling:ON_PAUSE", "sibling:paused", "global:ON_PAUSE", "global:paused"), events)
    }

    @Test
    fun removedGlobalListenerStopsReceivingLaterLifecycleEvents() {
        val controller = fixture.create(ActivityStatePrimaryActivity::class.java)
        val activity = controller.get()
        val events = mutableListOf<String>()
        val removed = RecordingCallbacks("removed", events)
        val retained = RecordingCallbacks("retained", events)
        DawnBridge.addActivityLifecycleCallbacks(removed)
        DawnBridge.addActivityLifecycleCallbacks(retained)

        DawnBridge.removeActivityLifecycleCallbacks(removed)
        controller.pause()

        assertEquals(listOf("retained:ON_PAUSE", "retained:paused"), events)
    }

    @Test
    fun removeActivityOverloadStopsLocalCallbacksWithoutRemovingGlobalCallbacks() {
        val controller = fixture.create(ActivityStatePrimaryActivity::class.java)
        val activity = controller.get()
        val events = mutableListOf<String>()
        val removed = RecordingCallbacks("removed", events)
        val global = RecordingCallbacks("global", events)
        DawnBridge.addActivityLifecycleCallbacks(global)
        DawnBridge.addActivityLifecycleCallbacks(activity, removed)

        DawnBridge.removeActivityLifecycleCallbacks(activity)
        controller.pause()

        assertEquals(listOf("global:ON_PAUSE", "global:paused"), events)
    }

    private class RecordingCallbacks(
        private val label: String,
        private val events: MutableList<String>
    ) : ActivityLifecycleCallbacks() {
        override fun onLifecycleChanged(activity: Activity, event: Lifecycle.Event?) {
            events += "$label:$event"
        }

        override fun onActivityPaused(activity: Activity) {
            events += "$label:paused"
        }
    }
}
