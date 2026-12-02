package com.example.duskmvx.catalog.architecture

import android.os.Looper
import android.widget.TextView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import com.example.duskmvx.gradual.ExistingApplication
import com.lzq.dawn.base.view.IBaseRootView
import com.lzq.dawn.tools.extensions.repeatOnLifecycle as dawnRepeatOnLifecycle
import com.lzq.dawn.tools.extensions.viewModel
import com.lzq.dawn.util.network.NetworkType
import kotlinx.coroutines.awaitCancellation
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
 * @date 2026-11-29T11:28:03+08:00
 * @version 0.0.32
 * @description 验证真实页面绑定、模型持有与启停取消，不替代设备视觉验收。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], application = ExistingApplication::class)
class ArchitecturePageTest {
    @Test
    fun mvvmPageConsumesItsFlowAndNetworkCallbacksThroughPublicRootInterface() {
        val controller = Robolectric.buildActivity(ArchitectureMvvmActivity::class.java).setup()
        val activity = controller.get()
        try {
            repeat(8) { shadowOf(Looper.getMainLooper()).idle() }
            assertEquals("模型视图：42", activity.findViewById<android.view.ViewGroup>(android.R.id.content)
                .getChildAt(0).let { it as TextView }.text.toString())
            val root: IBaseRootView = activity
            activity.onConnected(NetworkType.NETWORK_WIFI)
            assertEquals(true, root.getNetConnected())
            activity.onDisconnected()
            assertEquals(false, root.getNetConnected())
            root.showLoading("受控加载")
            root.hideLoading()
            assertEquals(0, root.getLayoutId())
        } finally { controller.pause().stop().destroy() }
    }

    @Test
    fun mviPageReceivesInitializationIntentAndSurvivesRecreation() {
        val controller = Robolectric.buildActivity(ArchitectureMviActivity::class.java).setup()
        try {
            repeat(8) { shadowOf(Looper.getMainLooper()).idle() }
            val first = controller.get()
            assertEquals("意图结果：42", first.findViewById<android.view.ViewGroup>(android.R.id.content)
                .getChildAt(0).let { it as TextView }.text.toString())
            first.onOutput(Lifecycle.State.STARTED)
            first.onOutput(Lifecycle.State.CREATED)
            controller.recreate()
            repeat(8) { shadowOf(Looper.getMainLooper()).idle() }
            assertNotSame(first, controller.get())
            assertEquals("意图结果：42", controller.get().findViewById<android.view.ViewGroup>(android.R.id.content)
                .getChildAt(0).let { it as TextView }.text.toString())
        } finally { controller.pause().stop().destroy() }
    }

    @Test
    fun activityExtensionKeepsModelAndCancelsRepeatedWorkOnStopAndDestroy() {
        val controller = Robolectric.buildActivity(ArchitectureMvvmActivity::class.java).setup()
        val activity = controller.get()
        var started = 0
        var cancelled = 0
        try {
            val model = activity.viewModel(PageCounterModel::class.java)
            assertSame(model, activity.viewModel(PageCounterModel::class.java))
            activity.dawnRepeatOnLifecycle(Lifecycle.State.STARTED) {
                started++
                try { awaitCancellation() } finally { cancelled++ }
            }
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(1, started)
            controller.pause().stop()
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(1, cancelled)
            controller.start().resume()
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(2, started)
        } finally { controller.pause().stop().destroy(); shadowOf(Looper.getMainLooper()).idle() }
        assertEquals(started, cancelled)
    }
}

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date 2026-11-29T11:28:03+08:00
 * @version 0.0.32
 * @description 为扩展工厂提供具有公开无参构造的生命周期模型。
 */
class PageCounterModel : ViewModel()
