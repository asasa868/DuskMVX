package com.example.duskmvx.catalog.architecture

import android.os.Looper
import androidx.lifecycle.Lifecycle
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.duskmvx.gradual.ExistingApplication
import com.lzq.dawn.base.state.BaseViewState
import com.lzq.dawn.tools.EventBusUtils
import com.lzq.dawn.util.network.NetworkChangedReceiver
import com.lzq.dawn.util.network.NetworkType
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date 2026-11-29T12:20:00+08:00
 * @version 0.0.32
 * @description 用真实片段事务验证绑定释放、订阅移除与同一片段的视图重建。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], application = ExistingApplication::class)
class FragmentCatalogTest {
    @Test
    @Config(sdk = [30])
    fun repeatedSystemInsetsKeepButtonsOutsideBarsWithoutAccumulatingPadding() {
        val controller = Robolectric.buildActivity(CatalogFragmentActivity::class.java).setup()
        try {
            val column = controller.get().findViewById<android.view.ViewGroup>(android.R.id.content).getChildAt(0)
            val insets = WindowInsetsCompat.Builder().setInsets(WindowInsetsCompat.Type.systemBars(),
                Insets.of(3, 24, 4, 16)).setStableInsets(Insets.of(3, 24, 4, 16)).build()
            repeat(2) { ViewCompat.dispatchApplyWindowInsets(column, insets) }
            assertEquals(3, column.paddingLeft)
            assertEquals(24, column.paddingTop)
            assertEquals(4, column.paddingRight)
            assertEquals(16, column.paddingBottom)
        } finally { controller.pause().stop().destroy(); settle() }
    }

    @Test
    fun mvvmViewRecreationKeepsModelButReleasesOldBindingAndObservation() {
        val controller = Robolectric.buildActivity(CatalogFragmentActivity::class.java).setup()
        val manager = controller.get().supportFragmentManager
        val fragment = manager.findFragmentByTag("mvvm") as ArchitectureMvvmFragment
        try {
            settle()
            val first = fragment.textForExample
            val model = fragment.modelForExample
            assertEquals("模型视图片段：42", first.text.toString())
            assertTrue(model.getViewState().hasActiveObservers())
            assertTrue(NetworkChangedReceiver.instance.isRegistered(fragment))
            assertTrue(EventBusUtils.isRegistered(fragment))
            fragment.onConnected(NetworkType.NETWORK_WIFI)
            assertEquals(true, fragment.getNetConnected())
            fragment.onDisconnected()
            assertEquals(false, fragment.getNetConnected())

            manager.beginTransaction().detach(fragment).commitNow()
            assertFalse(model.getViewState().hasObservers())
            assertFalse(NetworkChangedReceiver.instance.isRegistered(fragment))
            assertThrows(IllegalStateException::class.java) { fragment.textForExample }
            EventBusUtils.postEvent(CatalogFragmentEvent(8))
            assertEquals(0, fragment.receivedEvents)
            model.getViewState().value = BaseViewState.Success

            manager.beginTransaction().attach(fragment).commitNow()
            settle()
            assertSame(model, fragment.modelForExample)
            assertNotSame(first, fragment.textForExample)
            assertTrue(model.getViewState().hasActiveObservers())
            EventBusUtils.postEvent(CatalogFragmentEvent(7))
            assertEquals(1, fragment.receivedEvents)
            assertEquals("片段事件：7", fragment.textForExample.text.toString())
            fragment.showLoading("受控片段加载")
            fragment.hideLoading()

            manager.beginTransaction().remove(fragment).commitNow()
            assertFalse(EventBusUtils.isRegistered(fragment))
            assertFalse(NetworkChangedReceiver.instance.isRegistered(fragment))
            assertFalse(model.getViewState().hasObservers())
            EventBusUtils.postEvent(CatalogFragmentEvent(9))
            assertEquals(1, fragment.receivedEvents)
        } finally { controller.pause().stop().destroy(); settle() }
    }

    @Test
    fun mviRepeatedSubscriptionAndViewRecreationDeliverEachResultOnce() {
        val controller = Robolectric.buildActivity(CatalogFragmentActivity::class.java).setup()
        val manager = controller.get().supportFragmentManager
        val fragment = ArchitectureMviFragment()
        try {
            manager.beginTransaction().replace(CatalogFragmentActivity.CONTAINER, fragment, "mvi").commitNow()
            settle()
            assertEquals("意图片段：42", fragment.textForExample.text.toString())
            assertEquals(1, fragment.outputs)
            val first = fragment.textForExample
            fragment.onOutput(Lifecycle.State.STARTED)
            fragment.onOutput(Lifecycle.State.CREATED)
            fragment.initRequest()
            settle()
            assertEquals(2, fragment.outputs)
            manager.beginTransaction().detach(fragment).commitNow()
            assertThrows(IllegalStateException::class.java) { fragment.textForExample }
            fragment.initRequest()
            settle()
            assertEquals(2, fragment.outputs)
            manager.beginTransaction().attach(fragment).commitNow()
            settle()
            assertNotSame(first, fragment.textForExample)
            assertEquals(3, fragment.outputs)
            assertEquals("意图片段：42", fragment.textForExample.text.toString())
            fragment.onConnected(NetworkType.NETWORK_ETHERNET)
            assertEquals(true, fragment.getNetConnected())
            fragment.onDisconnected()
            assertEquals(false, fragment.getNetConnected())
        } finally { controller.pause().stop().destroy(); settle() }
    }

    @Test
    fun activityRecreationRestoresFragmentAndReleasesOldSubscription() {
        val controller = Robolectric.buildActivity(CatalogFragmentActivity::class.java).setup()
        try {
            settle()
            val first = controller.get().supportFragmentManager.findFragmentByTag("mvvm") as ArchitectureMvvmFragment
            controller.recreate()
            settle()
            val second = controller.get().supportFragmentManager.findFragmentByTag("mvvm") as ArchitectureMvvmFragment
            assertNotSame(first, second)
            assertFalse(EventBusUtils.isRegistered(first))
            assertTrue(EventBusUtils.isRegistered(second))
            EventBusUtils.postEvent(CatalogFragmentEvent(7))
            assertEquals(0, first.receivedEvents)
            assertEquals(1, second.receivedEvents)
        } finally { controller.pause().stop().destroy(); settle() }
    }

    private fun settle() { repeat(8) { shadowOf(Looper.getMainLooper()).idle() } }
}
