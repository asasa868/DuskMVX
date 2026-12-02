package com.example.duskmvx.catalog.androidplatform

import android.app.Activity
import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.res.Resources
import android.os.Looper
import android.util.DisplayMetrics
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import com.lzq.dawn.DawnBridge
import com.lzq.dawn.util.clipboard.ClipboardUtils
import com.lzq.dawn.util.size.SizeUtils
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

/** 固定系统度量后验证单位与异步回调，所有全局状态均恢复。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
@LooperMode(LooperMode.Mode.PAUSED)
class SizeCatalogTest {
    @Test
    fun densityConversionsUseFixedMetricsAndRestoreThem() {
        val metrics = Resources.getSystem().displayMetrics
        val saved = DisplayMetrics().apply { setTo(metrics) }
        try {
            metrics.density = 2f
            metrics.scaledDensity = 3f
            metrics.xdpi = 144f

            assertEquals(5, SizeUtils.dp2px(2.5f))
            assertEquals(3, SizeUtils.px2dp(5f))
            assertEquals(8, SizeUtils.sp2px(2.5f))
            assertEquals(3, SizeUtils.px2sp(9f))
            assertEquals(0, SizeUtils.dp2px(0f))
            assertEquals(-1, SizeUtils.dp2px(-1f))
            assertEquals(2.5f, SizeUtils.applyDimension(2.5f, TypedValue.COMPLEX_UNIT_PX), 0f)
            assertEquals(5f, SizeUtils.applyDimension(2.5f, TypedValue.COMPLEX_UNIT_DIP), 0f)
            assertEquals(7.5f, SizeUtils.applyDimension(2.5f, TypedValue.COMPLEX_UNIT_SP), 0f)
            assertEquals(4f, SizeUtils.applyDimension(2f, TypedValue.COMPLEX_UNIT_PT), 0.0001f)
            assertEquals(288f, SizeUtils.applyDimension(2f, TypedValue.COMPLEX_UNIT_IN), 0f)
            assertEquals(144f, SizeUtils.applyDimension(25.4f, TypedValue.COMPLEX_UNIT_MM), 0.001f)
            assertEquals(0f, SizeUtils.applyDimension(12f, -1), 0f)
        } finally {
            metrics.setTo(saved)
        }
    }

    @Test
    fun exactLayoutParametersDetermineBothMeasurements() {
        val view = View(RuntimeEnvironment.getApplication())
        view.layoutParams = ViewGroup.LayoutParams(37, 19)

        assertArrayEquals(intArrayOf(37, 19), SizeUtils.measureView(view))
        assertEquals(37, SizeUtils.getMeasuredWidth(view))
        assertEquals(19, SizeUtils.getMeasuredHeight(view))

        val empty = View(RuntimeEnvironment.getApplication())
        assertArrayEquals(intArrayOf(0, 0), SizeUtils.measureView(empty))
    }

    @Test
    fun postedSizeCallbackRunsOnceWithTheSameAttachedView() {
        val controller = Robolectric.buildActivity(Activity::class.java).setup()
        try {
            val view = View(controller.get())
            controller.get().setContentView(view)
            shadowOf(Looper.getMainLooper()).idle()
            var calls = 0
            var observed: View? = null
            val listener = object : SizeUtils.OnGetSizeListener {
                override fun onGetSize(view: View?) {
                    calls++
                    observed = view
                }
            }

            SizeUtils.forceGetViewSize(view, listener)
            assertEquals(0, calls)
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(1, calls)
            assertSame(view, observed)
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(1, calls)
            SizeUtils.forceGetViewSize(view, null)
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(1, calls)

            listener.onGetSize(view)
            assertEquals(2, calls)
            assertSame(view, observed)
        } finally {
            controller.pause().stop().destroy()
        }
    }
}

/** 剪贴板只在隔离模拟应用中变化，移除监听后再恢复原始剪贴数据。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
@LooperMode(LooperMode.Mode.PAUSED)
class ClipboardCatalogTest {
    private val app get() = RuntimeEnvironment.getApplication()

    @Before
    fun initializePublicBridge() {
        DawnBridge.init(app)
    }

    @Test
    fun bothCopyOverloadsExposeExactLabelsTextAndClearContents() {
        withClipboard { manager ->
            ClipboardUtils.copyText("平台目录", "第一段文字")
            assertEquals("平台目录", ClipboardUtils.label.toString())
            assertEquals("第一段文字", ClipboardUtils.text.toString())
            assertEquals(1, manager.primaryClip!!.itemCount)

            ClipboardUtils.copyText("第二段文字")
            assertEquals(app.packageName, ClipboardUtils.label.toString())
            assertEquals("第二段文字", ClipboardUtils.text.toString())

            ClipboardUtils.copyText(null, null)
            assertEquals("", ClipboardUtils.label.toString())
            assertEquals("", ClipboardUtils.text.toString())
            ClipboardUtils.clear()
            assertEquals("", ClipboardUtils.label.toString())
            assertEquals("", ClipboardUtils.text.toString())
            assertEquals("", manager.primaryClip!!.getItemAt(0).text.toString())
        }
    }

    @Test
    fun removedListenerStopsReceivingFurtherChanges() {
        withClipboard { _ ->
            var calls = 0
            val listener = ClipboardManager.OnPrimaryClipChangedListener { calls++ }
            try {
                ClipboardUtils.copyText("注册之前")
                shadowOf(Looper.getMainLooper()).idle()
                assertEquals(0, calls)
                ClipboardUtils.addChangedListener(listener)
                ClipboardUtils.copyText("监听标签", "第一次")
                shadowOf(Looper.getMainLooper()).idle()
                assertEquals(1, calls)
                ClipboardUtils.clear()
                shadowOf(Looper.getMainLooper()).idle()
                assertEquals(2, calls)
                ClipboardUtils.removeChangedListener(listener)
                ClipboardUtils.copyText("移除之后")
                shadowOf(Looper.getMainLooper()).idle()
                assertEquals(2, calls)
            } finally {
                ClipboardUtils.removeChangedListener(listener)
            }
        }
    }

    private inline fun withClipboard(block: (ClipboardManager) -> Unit) {
        val manager = app.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val saved: ClipData? = manager.primaryClip
        try {
            block(manager)
        } finally {
            if (saved == null) manager.clearPrimaryClip() else manager.setPrimaryClip(saved)
            shadowOf(Looper.getMainLooper()).idle()
        }
    }
}
