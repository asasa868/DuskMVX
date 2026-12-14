/**
 * @projectName com.lzq.dusk.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 22:15
 * @version 2.5.0
 * @description: 方向性图标的 RTL 镜像选择
 *
 * Robolectric 的截图看不到矢量绘制里的分组变换，这里改为校验镜像副本本身：
 * 只有声明 autoMirror 的图标在 RTL 下换成水平翻转的副本，其余图标原样复用。
 */
package com.lzq.dusk.ui.icon

import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.unit.LayoutDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class DuskVectorIconTest {
    @Test
    fun rtlSwapsInMirroredCopyForDirectionalIcon() {
        val rendered = resolveIcon(DuskIcons.ArrowBack, LayoutDirection.Rtl)

        assertTrue("RTL 下必须换成镜像副本", rendered.name.endsWith("Rtl"))
        val flip = rendered.root.filterIsInstance<VectorGroup>().single()
        assertEquals("镜像副本必须水平翻转", -1f, flip.scaleX, 0f)
        assertEquals("翻转中心必须在视口中心", rendered.viewportWidth / 2f, flip.pivotX, 0f)
        assertEquals(
            "镜像副本必须保留原有路径数量",
            DuskIcons.ArrowBack.root.filterIsInstance<VectorPath>().size,
            flip.filterIsInstance<VectorPath>().size,
        )
    }

    @Test
    fun rtlMirrorsForwardArrowToo() {
        val rendered = resolveIcon(DuskIcons.ArrowForward, LayoutDirection.Rtl)
        assertTrue(rendered.name.endsWith("Rtl"))
    }

    @Test
    fun ltrKeepsOriginalIcon() {
        assertSame(DuskIcons.ArrowBack, resolveIcon(DuskIcons.ArrowBack, LayoutDirection.Ltr))
    }

    @Test
    fun symmetricIconsAreNeverMirrored() {
        assertSame(DuskIcons.Search, resolveIcon(DuskIcons.Search, LayoutDirection.Rtl))
        assertSame(DuskIcons.MoreVert, resolveIcon(DuskIcons.MoreVert, LayoutDirection.Rtl))
        assertSame(DuskIcons.Check, resolveIcon(DuskIcons.Check, LayoutDirection.Rtl))
    }
}
