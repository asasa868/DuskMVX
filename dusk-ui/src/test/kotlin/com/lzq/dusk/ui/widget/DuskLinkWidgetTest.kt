/**
 * @projectName com.lzq.dusk.ui.widget
 * @author Lzq
 * @date : Created by Lzq on 2026/12/22 13:05
 * @version 2.10.0
 * @description: 桌面小组件数据契约测试
 *
 * 验证空白文案与隐式目标被拒绝，宿主颜色可覆盖，空颜色继续交由 Glance 主题决定。
 */
package com.lzq.dusk.ui.widget

import android.content.Intent
import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DuskLinkWidgetTest {
    private val explicitTarget = Intent().setClassName("com.example", "com.example.Main")

    @Test
    fun rejectsBlankCopyAndImplicitTarget() {
        assertThrows(IllegalArgumentException::class.java) {
            DuskWidgetLink(" ", "说明", explicitTarget)
        }
        assertThrows(IllegalArgumentException::class.java) {
            DuskWidgetLink("标题", " ", explicitTarget)
        }
        assertThrows(IllegalArgumentException::class.java) {
            DuskWidgetLink("标题", "说明", Intent())
        }
    }

    @Test
    fun nullColorsDeferToGlanceThemeWhileHostColorsArePreserved() {
        val themed = DuskWidgetLink("标题", "说明", explicitTarget)
        assertNull(themed.backgroundColor)
        assertNull(themed.contentColor)

        val host = DuskWidgetLink(
            title = "标题",
            description = "说明",
            target = explicitTarget,
            backgroundColor = Color(0xFF14564D),
            contentColor = Color.White,
        )
        assertEquals(Color(0xFF14564D), host.backgroundColor)
        assertEquals(Color.White, host.contentColor)
    }
}
