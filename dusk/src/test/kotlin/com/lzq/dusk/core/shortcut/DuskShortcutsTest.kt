/**
 * @projectName com.lzq.dusk.core.shortcut
 * @author Lzq
 * @date : Created by Lzq on 2026/12/15 17:12
 * @version 2.8.0
 * @description: 动态快捷方式测试
 *
 * 验证增改删除不会破坏其他入口。
 */
package com.lzq.dusk.core.shortcut

import android.app.Activity
import android.app.Application
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DuskShortcutsTest {
    @Test fun lifecycle() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val shortcuts = DuskShortcuts(app)
        val target = Intent(app, Activity::class.java).setAction(Intent.ACTION_VIEW)
        fun item(id: String, name: String) = shortcuts.create(id, name, android.R.drawable.ic_menu_view, target)
        assertTrue(shortcuts.add(item("read", "阅读")))
        assertTrue(shortcuts.add(item("scan", "扫码")))
        assertTrue(shortcuts.update(item("read", "继续阅读")))
        assertEquals("继续阅读", shortcuts.dynamic.single { it.id == "read" }.shortLabel)
        shortcuts.remove("scan")
        assertEquals("read", shortcuts.dynamic.single().id)
        target.component = null
        assertThrows(IllegalArgumentException::class.java) { item("scan", "扫码") }
    }
}
