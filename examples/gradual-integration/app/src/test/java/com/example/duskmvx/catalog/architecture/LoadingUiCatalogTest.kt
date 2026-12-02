package com.example.duskmvx.catalog.architecture

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.widget.TextView
import com.example.duskmvx.gradual.ExistingApplication
import com.lzq.dawn.view.DawnLoadingView
import com.lzq.dawn.view.LoadingView
import com.lzq.dawn.view.ShapeLoadingDialog
import com.lzq.dawn.view.ShapeLoadingView
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/**
 * @projectName DuskMVX 渐进接入示例
 * @author DuskMVX 示例
 * @date 2026-11-29T12:21:00+08:00
 * @version 0.0.32
 * @description 核对加载组件的构造、配置、显示与释放，模拟绘制不冒充设备视觉判断。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], application = ExistingApplication::class)
class LoadingUiCatalogTest {
    @Test
    fun dialogBuilderPreservesIndependentValuesAndShowsConfiguredText() {
        val controller = Robolectric.buildActivity(CatalogFragmentActivity::class.java).setup()
        val activity = controller.get()
        val builder = ShapeLoadingDialog.Builder(activity)
        assertSame(activity, builder.mContext)
        assertEquals(80, builder.mDelay)
        assertNull(builder.mLoadText)
        assertTrue(builder.mCancelable)
        assertTrue(builder.mCanceledOnTouchOutside)
        assertSame(builder, builder.delay(123))
        assertSame(builder, builder.loadText(android.R.string.ok))
        assertEquals(activity.getString(android.R.string.ok), builder.mLoadText)
        assertSame(builder, builder.loadText("首次文本"))
        assertSame(builder, builder.setContentTxt("完整加载文本"))
        assertSame(builder, builder.cancelable(false))
        assertFalse(builder.mCancelable)
        assertFalse(builder.mCanceledOnTouchOutside)
        assertSame(builder, builder.canceledOnTouchOutside(true))
        assertTrue(builder.mCanceledOnTouchOutside)
        builder.mDelay = 321
        builder.mLoadText = "直接配置文本"
        builder.mCancelable = true
        builder.mCanceledOnTouchOutside = false
        val dialog = builder.build()
        try {
            assertSame(builder, dialog.builder)
            dialog.show()
            assertTrue(dialog.isShowing)
            val loading = dialog.findViewById<LoadingView>(com.lzq.dawn.R.id.dawn_loading_view)
            assertEquals(321, loading.delay)
            assertEquals("直接配置文本", loading.loadingText.toString())
            assertEquals(View.VISIBLE, loading.visibility)
            dialog.dismiss()
            shadowOf(Looper.getMainLooper()).idle()
            assertFalse(dialog.isShowing)
            assertEquals(View.GONE, loading.visibility)
            dialog.show()
            assertTrue(dialog.isShowing)
            assertEquals(View.VISIBLE, loading.visibility)
        } finally { dialog.dismiss(); controller.pause().stop().destroy() }
    }

    @Test
    fun bothLoadingNamesSupportAllConstructorsTextVisibilityAndDetach() {
        val controller = Robolectric.buildActivity(CatalogFragmentActivity::class.java).setup()
        val activity = controller.get()
        val views = listOf(
            DawnLoadingView(activity), DawnLoadingView(activity, null),
            DawnLoadingView(activity, null, 0), DawnLoadingView(activity, null, 0, 0),
            LoadingView(activity), LoadingView(activity, null),
            LoadingView(activity, null, 0), LoadingView(activity, null, 0, 0))
        try {
            for (view in views) {
                view.delay = 91
                assertEquals(91, view.delay)
                view.loadingText = "受控文本"
                assertEquals("受控文本", view.loadingText.toString())
                val prompt = view.findViewById<TextView>(com.lzq.dawn.R.id.dawn_tv_prompt)
                assertEquals(View.VISIBLE, prompt.visibility)
                view.loadingText = ""
                assertEquals(View.GONE, prompt.visibility)
                view.loadingText = null
                assertEquals("", view.loadingText.toString())
                val container = activity.findViewById<android.widget.FrameLayout>(CatalogFragmentActivity.CONTAINER)
                container.addView(view)
                assertTrue(view.isAttachedToWindow)
                view.visibility = View.VISIBLE
                view.freeFall()
                view.upThrow()
                view.visibility = View.GONE
                assertEquals(View.GONE, view.visibility)
                container.removeView(view)
                assertFalse(view.isAttachedToWindow)
                shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))
                assertEquals(View.GONE, view.visibility)
            }
        } finally {
            views.forEach { it.visibility = View.GONE }
            controller.pause().stop().destroy()
        }
    }

    @Test
    fun shapeConstructorsDrawEachEnumAndAdvanceToTheNextShape() {
        val controller = Robolectric.buildActivity(CatalogFragmentActivity::class.java).setup()
        val activity = controller.get()
        val views = listOf(ShapeLoadingView(activity), ShapeLoadingView(activity, null),
            ShapeLoadingView(activity, null, 0), ShapeLoadingView(activity, null, 0, 0))
        val bitmap = Bitmap.createBitmap(80, 80, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        try {
            assertArrayEquals(arrayOf("SHAPE_TRIANGLE", "SHAPE_RECT", "SHAPE_CIRCLE"),
                ShapeLoadingView.Shape.values().map { it.name }.toTypedArray())
            assertEquals(ShapeLoadingView.Shape.SHAPE_RECT, ShapeLoadingView.Shape.valueOf("SHAPE_RECT"))
            assertEquals(3, ShapeLoadingView.Shape.entries.size)
            for (view in views) {
                view.layout(0, 0, 80, 80)
                for ((initial, next) in listOf(
                    ShapeLoadingView.Shape.SHAPE_TRIANGLE to ShapeLoadingView.Shape.SHAPE_CIRCLE,
                    ShapeLoadingView.Shape.SHAPE_CIRCLE to ShapeLoadingView.Shape.SHAPE_RECT,
                    ShapeLoadingView.Shape.SHAPE_RECT to ShapeLoadingView.Shape.SHAPE_TRIANGLE)) {
                    view.shape = initial
                    assertEquals(initial, view.shape)
                    view.visibility = View.VISIBLE
                    view.changeShape()
                    repeat(24) { view.draw(canvas) }
                    assertEquals(next, view.shape)
                }
                view.visibility = View.GONE
                assertEquals(View.GONE, view.visibility)
            }
        } finally { bitmap.recycle(); controller.pause().stop().destroy() }
    }
}
