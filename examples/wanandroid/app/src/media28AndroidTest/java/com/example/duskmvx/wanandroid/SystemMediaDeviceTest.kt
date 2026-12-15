/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date : Created by Lzq on 2026/12/15 17:12
 * @version 2.8.0
 * @description: 桌面与通知设备用例
 *
 * 验证渠道、操作按钮、快捷方式声明和桌面视图的真实渲染。
 */
package com.example.duskmvx.wanandroid

import android.app.Notification
import android.appwidget.AppWidgetManager
import android.content.Context
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.view.descendants
import androidx.glance.appwidget.compose
import androidx.glance.appwidget.updateAll
import androidx.test.platform.app.InstrumentationRegistry
import com.lzq.dusk.core.notification.DuskNotificationChannels
import com.lzq.dusk.core.shortcut.DuskShortcuts
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class SystemMediaDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app: Context = instrumentation.targetContext

    @Test fun notice() {
        val notice = readingNotice(app)
        assertNotNull(DuskNotificationChannels.find(notice.channelId))
        assertEquals("查看画廊", notice.actions.single().title)
        assertEquals("从日出到月夜，浏览三幅山景。", notice.extras.getCharSequence(Notification.EXTRA_BIG_TEXT).toString())
    }

    @Test fun shortcuts() {
        val shortcuts = DuskShortcuts(app)
        assertTrue(shortcuts.declared.any { it.id == "reading_scan" })
        fun item(label: String) = shortcuts.create("test_gallery", label, android.R.drawable.ic_menu_gallery, mediaIntent(app, "gallery"))
        try {
            assertTrue(shortcuts.add(item("画廊")))
            assertTrue(shortcuts.update(item("山景")))
            assertEquals("山景", shortcuts.dynamic.single { it.id == "test_gallery" }.shortLabel.toString())
        } finally {
            shortcuts.remove("test_gallery")
        }
        assertFalse(shortcuts.dynamic.any { it.id == "test_gallery" })
    }

    @Test fun widget() = runBlocking {
        assertTrue(AppWidgetManager.getInstance(app).installedProviders.any { it.provider.className == ReadingReceiver::class.java.name })
        val widget = ReadingWidget()
        widget.updateAll(app)
        val views = widget.compose(app)
        instrumentation.runOnMainSync {
            val frame = FrameLayout(app)
            frame.addView(views.apply(app, frame))
            assertTrue(frame.descendants.filterIsInstance<TextView>().any { it.text.toString() == "轻触打开画廊" })
            assertTrue(frame.descendants.any { it.hasOnClickListeners() })
        }
    }
}
