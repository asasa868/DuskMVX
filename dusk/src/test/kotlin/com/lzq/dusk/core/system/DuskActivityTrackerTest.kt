/**
 * @projectName com.lzq.dusk
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 01:05
 * @version 2.0.0
 * @description: 活动栈追踪器测试
 *
 * 覆盖弱引用栈维护、前后台切换、清栈动作与强类型跳转入口。
 */
package com.lzq.dusk.core.system

import android.app.Activity
import android.app.Application
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.core.di.DuskContainer
import com.lzq.dusk.core.system.DuskActivityContract
import com.lzq.dusk.core.system.DuskActivityTracker
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DuskActivityTrackerTest {
    private val controllers = mutableListOf<org.robolectric.android.controller.ActivityController<out Activity>>()

    @After
    fun tearDown() {
        controllers.forEach { val _ = runCatching { it.destroy() } }
        controllers.clear()
    }

    @Test
    fun stackTracksTopActivityAndForeground() {
        val tracker = DuskActivityTracker()
        val activity = newActivity()

        tracker.register(activity)
        assertEquals(1, tracker.activeCount)
        assertSame(activity, tracker.topActivity)

        tracker.onActivityStarted(activity)
        assertTrue(tracker.isAppForeground.value)

        tracker.onActivityStopped(activity)
        assertFalse(tracker.isAppForeground.value)

        tracker.onActivityDestroyed(activity)
        assertEquals(0, tracker.activeCount)
        assertNull(tracker.topActivity)
    }

    @Test
    fun foregroundActivityRequiresResumedAndUsableActivity() {
        val tracker = DuskActivityTracker()
        val first = newActivity()
        val second = newActivity()

        tracker.onActivityCreated(first, null)
        tracker.onActivityResumed(first)
        assertSame(first, tracker.foregroundActivity)

        tracker.onActivityCreated(second, null)
        assertSame("仅创建的新栈顶不能替代已恢复的前台页面", second, tracker.topActivity)
        assertSame(first, tracker.foregroundActivity)

        tracker.onActivityPaused(first)
        assertNull(tracker.foregroundActivity)

        tracker.onActivityResumed(first)
        first.finish()
        assertNull("正在结束的 Activity 不得作为系统 UI 宿主", tracker.foregroundActivity)
    }

    @Test
    fun finishAllAndFinishAllExceptTopCloseExpectedPages() {
        val tracker = DuskActivityTracker()
        val first = newActivity()
        val second = newActivity()
        tracker.register(first)
        tracker.register(second)

        tracker.finishAllExceptTop()
        assertTrue(first.isFinishing)
        assertFalse(second.isFinishing)

        tracker.finishAll()
        assertTrue(second.isFinishing)
    }

    @Test
    fun finishTopClosesOnlyTopPage() {
        val tracker = DuskActivityTracker()
        val first = newActivity()
        val second = newActivity()
        tracker.register(first)
        tracker.register(second)

        assertTrue(tracker.finishTop())
        assertTrue(second.isFinishing)
        assertFalse(first.isFinishing)
        assertTrue(tracker.finishTop())
    }

    @Test
    fun strongTypedStartDelegatesToContract() {
        val tracker = DuskActivityTracker()
        val activity = newActivity()
        tracker.register(activity)
        val contract = DuskActivityContract<Unit, Unit>(Activity::class.java, null, null)

        assertTrue(tracker.start(contract, Unit))

        val started = org.robolectric.Shadows.shadowOf(activity).peekNextStartedActivity()
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK and started.flags, 0)
    }

    @Test
    fun startFailsWithoutAnyPage() {
        val tracker = DuskActivityTracker()
        val contract = DuskActivityContract<Unit, Unit>(Activity::class.java, null, null)

        assertFalse(tracker.start(contract, Unit))
        assertFalse(tracker.startAndClearStack(contract, Unit))
        assertFalse(tracker.finishTop())
    }

    @Test
    fun startAndClearStackUsesNewTaskFlags() {
        val tracker = DuskActivityTracker()
        val activity = newActivity()
        tracker.register(activity)
        val contract = DuskActivityContract<Unit, Unit>(Activity::class.java, null, null)

        assertTrue(tracker.startAndClearStack(contract, Unit))

        assertTrue(activity.isFinishing)
        val application = ApplicationProvider.getApplicationContext<android.app.Application>()
        val started = org.robolectric.Shadows.shadowOf(application).peekNextStartedActivity()
        assertTrue(started.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
        assertTrue(started.flags and Intent.FLAG_ACTIVITY_CLEAR_TASK != 0)
    }

    @Test
    fun containerResetDetachesTrackerFromApplication() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val container = DuskContainer()
        container.application = application
        container.activityTracker.attach(application)
        DuskContainer.replaceForTesting(container)

        newActivity()
        assertEquals(1, container.activityTracker.activeCount)

        DuskContainer.reset()

        assertFalse(container.activityTracker.isAppForeground.value)
        assertEquals(0, container.activityTracker.activeCount)
        newActivity()
        assertEquals("重置后不得继续接收旧应用的生命周期回调", 0, container.activityTracker.activeCount)
        assertNull(container.activityTracker.topActivity)
    }

    private fun newActivity(): Activity {
        val controller = Robolectric.buildActivity(Activity::class.java).setup()
        controllers += controller
        return controller.get()
    }
}
