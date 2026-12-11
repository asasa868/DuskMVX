/**
 * @projectName com.lzq.dusk.compose
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 00:32
 * @version 2.0.0
 * @description: 主题与宽度断点纯逻辑测试
 *
 * 这些解析函数是 Compose 宿主实际使用的同一份实现，
 * 因此可以在不渲染界面的情况下验证主题跟随与自适应断点行为。
 */
package com.lzq.dusk.compose.activity

import com.lzq.dusk.core.ui.DuskThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import com.lzq.dusk.compose.screen.DuskExposureTracker
import com.lzq.dusk.compose.theme.resolveDuskDark

class DuskComposeResolutionTest {
    @Test
    fun systemThemeFollowsSystemDarkState() {
        assertTrue(resolveDuskDark(DuskThemeMode.SYSTEM, systemDark = true))
        assertFalse(resolveDuskDark(DuskThemeMode.SYSTEM, systemDark = false))
    }

    @Test
    fun explicitThemeOverridesSystemState() {
        assertFalse(resolveDuskDark(DuskThemeMode.LIGHT, systemDark = true))
        assertTrue(resolveDuskDark(DuskThemeMode.DARK, systemDark = false))
    }

    @Test
    fun windowWidthUsesMaterialBreakpoints() {
        assertEquals(DuskWindowWidthClass.COMPACT, resolveDuskWindowWidthClass(320))
        assertEquals(DuskWindowWidthClass.COMPACT, resolveDuskWindowWidthClass(599))
        assertEquals(DuskWindowWidthClass.MEDIUM, resolveDuskWindowWidthClass(600))
        assertEquals(DuskWindowWidthClass.MEDIUM, resolveDuskWindowWidthClass(839))
        assertEquals(DuskWindowWidthClass.EXPANDED, resolveDuskWindowWidthClass(840))
        assertEquals(DuskWindowWidthClass.EXPANDED, resolveDuskWindowWidthClass(1280))
    }

    @Test
    fun exposureTrackerMarksEachKeyOnlyOnce() {
        val tracker = DuskExposureTracker()

        assertTrue(tracker.markExposed("page:home"))
        assertFalse(tracker.markExposed("page:home"))
        assertTrue(tracker.markExposed("page:detail"))

        tracker.reset()

        assertTrue(tracker.markExposed("page:home"))
    }
}
