package com.example.duskmvx.catalog.mvimvvmbase

import android.os.Looper
import android.view.LayoutInflater
import com.example.duskmvx.gradual.ExistingApplication
import com.lzq.dawn.base.view.BaseRootActivity
import com.lzq.dawn.base.view.BaseRootFragment
import com.lzq.dawn.tools.EventBusUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

/**
 * @projectName DuskMVX 渐进接入示例
 * @author task27
 * @date : Created by task27 on 2026-12-01 00:30:00
 * @version 1.0.0
 * @description 经真实控制器与片段事务验证 base 页面生命周期、加载弹窗与注解注册效果。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], application = ExistingApplication::class)
class BasePagesConsumerTest {

    @Test
    fun rootActivityLifecycleKeepsInitOrderAndDismissesRealDialog() {
        val unbound = ConsumerRootActivity()
        assertTrue(unbound is BaseRootActivity)
        assertTrue(unbound.calls.isEmpty())

        val controller = Robolectric.buildActivity(ConsumerRootActivity::class.java).setup()
        val activity = controller.get()
        try {
            assertEquals(
                listOf("onRootContentReady", "initView", "initData", "initRequest", "initObserver"),
                activity.calls,
            )
            activity.showLoading("受控加载")
            val dialog = requireNotNull(ShadowDialog.getLatestDialog())
            assertTrue(dialog.isShowing)
            activity.hideLoading()
            assertFalse(dialog.isShowing)
        } finally {
            controller.pause().stop().destroy()
            shadowOf(Looper.getMainLooper()).idle()
        }
        assertTrue(activity.isDestroyed)
        assertTrue(activity.calls.contains("onDestroy"))
    }

    @Test
    fun rootFragmentBaseCallbacksInflateInitializeAndReleaseItsView() {
        val fragment = ConsumerRootFragment()
        assertTrue(fragment is BaseRootFragment)
        val inflater = LayoutInflater.from(RuntimeEnvironment.getApplication())
        val direct = fragment.createViewFromBase(inflater, null, null)
        assertNotNull(direct)
        assertEquals(android.R.id.text1, direct!!.id)

        val controller = Robolectric.buildActivity(ConsumerFragmentHost::class.java).setup()
        val activity = controller.get()
        try {
            fragment.calls.clear()
            activity.supportFragmentManager.beginTransaction()
                .add(ConsumerFragmentHost.CONTAINER, fragment, "base-root")
                .commitNow()
            assertEquals(
                listOf("onViewLifecycleCreated", "initView", "initData", "initRequest"),
                fragment.calls,
            )
            assertNotNull(fragment.view)
            activity.supportFragmentManager.beginTransaction()
                .remove(fragment)
                .commitNow()
            assertNull(fragment.view)
            assertTrue(fragment.calls.contains("onDestroyView"))
            assertTrue(fragment.calls.contains("onDestroy"))
        } finally {
            controller.pause().stop().destroy()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun registerEventBusAnnotationRegistersAndReleasesTheSubscriber() {
        val controller = Robolectric.buildActivity(ConsumerAnnotatedActivity::class.java).setup()
        val activity = controller.get()
        try {
            assertTrue(EventBusUtils.isRegistered(activity))
            EventBusUtils.postEvent(ConsumerEvent(9))
            assertEquals(1, activity.received)
        } finally {
            controller.pause().stop().destroy()
            shadowOf(Looper.getMainLooper()).idle()
        }
        assertFalse(EventBusUtils.isRegistered(activity))
    }
}
