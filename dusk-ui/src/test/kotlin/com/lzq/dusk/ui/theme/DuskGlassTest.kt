/**
 * @projectName com.lzq.dusk.ui.theme
 * @author Lzq
 * @date : Created by Lzq on 2026/12/16 16:00
 * @version 2.9.0
 * @description: 材质对比度与渲染降级测试
 *
 * 按最终叠加高光后的颜色验证，防止仅测基础填充掩盖文字不清晰。
 */
package com.lzq.dusk.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import com.lzq.dusk.ui.token.*
import org.junit.Assert.*
import org.junit.Test

class DuskGlassTest {
    @Test fun allMaterialsRemainReadableOverExtremeBackdropsAndHighlights() {
        val seeds = listOf(Color.Black, Color.White, Color.Yellow, Color.Blue, Color.Red, Color.Transparent, Color(0xFF17685F))
        val schemes = listOf(DuskLightColorScheme, DuskDarkColorScheme) + seeds.flatMap { DuskBrandPalette(it).let { p -> listOf(p.light, p.dark) } }
        for (scheme in schemes) for (material in DuskGlassMaterial.entries) for (high in listOf(false, true)) {
            val colors = duskGlassColors(material, scheme, high)
            for (backdrop in listOf(Color.Black, Color.White, Color.Red, Color.Blue)) {
                val final = colors.fill.compositeOver(backdrop)
                val backgrounds = if (high) listOf(final) else listOf(final,
                    Color.White.copy(alpha = 0.10f).compositeOver(final),
                    Color.Black.copy(alpha = 0.025f).compositeOver(final))
                backgrounds.forEach { assertTrue("$material high=$high backdrop=$backdrop", duskContrast(colors.content, it) >= if (high) 7f else 4.5f) }
            }
            if (high) assertEquals(1f, colors.fill.alpha)
        }
    }

    @Test fun translucentThemeIsRejectedInsteadOfClaimingContrast() {
        assertThrows(IllegalArgumentException::class.java) {
            duskGlassColors(DuskGlassMaterial.CLEAR, DuskLightColorScheme.copy(surface = Color.Transparent))
        }
    }

    @Test fun backdropNeedsSupportedHardwareAndExplicitOptIn() {
        val live = DuskGlassPolicy(effectsEnabled = true)
        for (api in listOf(31, 33, 34, 37)) assertTrue(duskGlassUsesBackdrop(api, true, true, false, live))
        for (api in listOf(26, 30)) assertFalse(duskGlassUsesBackdrop(api, true, true, false, live))
        assertFalse(duskGlassUsesBackdrop(37, true, true, false, DuskGlassPolicy()))
        assertFalse(duskGlassUsesBackdrop(37, false, true, false, live))
        assertFalse(duskGlassUsesBackdrop(37, true, false, false, live))
        assertFalse(duskGlassUsesBackdrop(37, true, true, true, live))
        assertFalse(duskGlassUsesBackdrop(37, true, true, false, live.copy(scrolling = true)))
        assertFalse(duskGlassUsesBackdrop(37, true, true, false, live.copy(highContrast = true)))
    }

    @Test fun reducedMotionUsesImmediateSpecsForEveryVerb() {
        assertTrue(DuskMotion.press<Float>(true) is androidx.compose.animation.core.SnapSpec<*>)
        assertTrue(DuskMotion.travel<Float>(true) is androidx.compose.animation.core.SnapSpec<*>)
        assertTrue(DuskMotion.grow<Float>(true) is androidx.compose.animation.core.SnapSpec<*>)
        assertTrue(DuskMotion.settle<Float>(true) is androidx.compose.animation.core.SnapSpec<*>)
        assertTrue(DuskMotion.press<Float>() is androidx.compose.animation.core.SpringSpec<*>)
        assertTrue(DuskMotion.travel<Float>() is androidx.compose.animation.core.SpringSpec<*>)
    }
}
