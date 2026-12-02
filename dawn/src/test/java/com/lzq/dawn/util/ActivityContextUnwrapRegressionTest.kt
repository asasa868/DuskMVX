package com.lzq.dawn.util

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import com.lzq.dawn.util.components.acivity.ActivityUtils
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import org.junit.After
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config

/**
 * Public-API regressions for context unwrapping. Every lookup runs on a daemon
 * with an independent hard deadline: a spinning implementation fails the test
 * instead of trapping Robolectric's test/main thread. A timeout is never success.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, manifest = Config.NONE)
class ActivityContextUnwrapRegressionTest {
    private val controllers = mutableListOf<ActivityController<Activity>>()

    @After
    fun destroyOwnedActivities() {
        controllers.asReversed().forEach { it.destroy() }
        controllers.clear()
    }

    @Test
    fun directLiveActivityResolvesToTheSameInstance() {
        val activity = createActivity().get()

        assertSame(activity, resolveBeforeDeadline(activity))
    }

    @Test
    fun ordinaryNestedWrappersResolveToTheirLiveActivity() {
        val activity = createActivity().get()
        val wrapped = ContextWrapper(ContextWrapper(ContextWrapper(activity)))

        assertSame(activity, resolveBeforeDeadline(wrapped))
    }

    @Test
    fun ordinaryNestedWrappersRejectAnActivityAfterItIsDestroyed() {
        val controller = createActivity()
        val activity = controller.get()
        val wrapped = ContextWrapper(ContextWrapper(ContextWrapper(activity)))
        controller.destroy()
        controllers.remove(controller)
        assertTrue("The fixture activity must actually be destroyed", activity.isDestroyed)

        assertNull(resolveBeforeDeadline(wrapped))
    }

    @Test
    fun wrappersAroundAnApplicationReturnNull() {
        val application = RuntimeEnvironment.getApplication()
        val wrapped = ContextWrapper(ContextWrapper(application))

        assertNull(resolveBeforeDeadline(wrapped))
    }

    @Test
    fun missingContextReturnsNull() {
        assertNull(resolveBeforeDeadline(null))
    }

    @Test
    fun wrapperWithANullBaseReturnsNull() {
        val wrapped = ContextWrapper(null)

        assertNull(resolveBeforeDeadline(wrapped))
    }

    @Test
    fun selfReferencingWrapperReturnsNull() {
        val wrapped = LinkedContextWrapper()
        wrapped.next = wrapped

        assertNull(resolveBeforeDeadline(wrapped))
    }

    @Test
    fun twoNodeWrapperCycleReturnsNull() {
        val first = LinkedContextWrapper()
        val second = LinkedContextWrapper()
        first.next = second
        second.next = first

        assertNull(resolveBeforeDeadline(first))
    }

    private fun createActivity(): ActivityController<Activity> =
        Robolectric.buildActivity(Activity::class.java).create().also { controllers.add(it) }

    private fun resolveBeforeDeadline(context: Context?): Activity? {
        val completed = CountDownLatch(1)
        val result = AtomicReference<Activity?>()
        val failure = AtomicReference<Throwable?>()
        val worker = Thread({
            try {
                result.set(ActivityUtils.getActivityByContext(context))
            } catch (problem: Throwable) {
                failure.set(problem)
            } finally {
                completed.countDown()
            }
        }, "activity-context-unwrap-regression").apply {
            isDaemon = true
        }
        worker.start()

        val finished = completed.await(1, TimeUnit.SECONDS)
        if (!finished) worker.interrupt()
        assertTrue(
            "ActivityUtils.getActivityByContext must complete within one second; " +
                "the daemon lookup exceeded its hard deadline",
            finished,
        )
        failure.get()?.let { throw AssertionError("Public context lookup threw unexpectedly", it) }
        return result.get()
    }

    /** Ordinary public ContextWrapper subclass; its base links need no reflection. */
    private class LinkedContextWrapper : ContextWrapper(null) {
        var next: Context? = null

        override fun getBaseContext(): Context? = next
    }
}
