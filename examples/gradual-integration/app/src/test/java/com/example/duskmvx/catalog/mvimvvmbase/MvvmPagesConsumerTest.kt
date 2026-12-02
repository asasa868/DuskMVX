package com.example.duskmvx.catalog.mvimvvmbase

import android.os.Looper
import android.view.ViewGroup
import com.example.duskmvx.gradual.ExistingApplication
import com.lzq.dawn.mvvm.v.BaseMvvmActivity
import com.lzq.dawn.mvvm.v.BaseMvvmFragment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * @projectName DuskMVX 渐进接入示例
 * @author task27
 * @date : Created by task27 on 2026-12-01 00:30:00
 * @version 1.0.0
 * @description 经真实控制器与片段事务验证 MVVM 页面创建、绑定身份与视图释放。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], application = ExistingApplication::class)
class MvvmPagesConsumerTest {

    @Test
    fun mvvmActivityOnCreateBindsContentAndOwnsLazyBindingAndModel() {
        val unbound = ConsumerMvvmActivity()
        assertTrue(unbound is BaseMvvmActivity<*, *>)
        assertEquals(0, unbound.bindingCreations)
        assertEquals(0, unbound.modelCreations)

        val controller = Robolectric.buildActivity(ConsumerMvvmActivity::class.java).setup()
        val activity = controller.get()
        try {
            val binding = activity.bindingFromBase()
            assertSame(binding, activity.bindingFromBase())
            assertSame(activity.model, activity.modelFromBase())
            assertEquals(1, activity.bindingCreations)
            assertEquals(1, activity.modelCreations)
            assertEquals("mvvm-base-root", binding.text.text.toString())
            assertSame(binding.root, activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0))
            assertTrue(activity.model.getViewState().hasActiveObservers())
        } finally {
            controller.pause().stop().destroy()
            shadowOf(Looper.getMainLooper()).idle()
        }
        assertFalse(activity.model.getViewState().hasObservers())
    }

    @Test
    fun mvvmFragmentBindsItsViewAndReleasesBindingOnDestroyView() {
        val fragment = ConsumerMvvmFragment()
        assertTrue(fragment is BaseMvvmFragment<*, *>)
        val controller = Robolectric.buildActivity(ConsumerFragmentHost::class.java).setup()
        val activity = controller.get()
        try {
            activity.supportFragmentManager.beginTransaction()
                .add(ConsumerFragmentHost.CONTAINER, fragment, "mvvm-base")
                .commitNow()
            val binding = fragment.bindingFromBase()
            assertSame(binding, fragment.bindingFromBase())
            assertSame(fragment.model, fragment.modelFromBase())
            assertEquals("mvvm-base-root", binding.text.text.toString())
            assertSame(binding.root, fragment.view)
            assertTrue(fragment.model.getViewState().hasActiveObservers())

            activity.supportFragmentManager.beginTransaction()
                .remove(fragment)
                .commitNow()
            assertNull(fragment.view)
            assertThrows(IllegalStateException::class.java) { fragment.bindingFromBase() }
            assertFalse(fragment.model.getViewState().hasObservers())
        } finally {
            controller.pause().stop().destroy()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }
}
