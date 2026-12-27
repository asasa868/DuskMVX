/**
 * @projectName com.lzq.dusk.ui.theme
 * @author Lzq
 * @date "Created by Lzq on 2026/12/23 09:20"
 * @version 2.11.0
 * @description 主题优先级矩阵与玻璃渲染约束测试
 *
 * 使用不可变结构保存主题输入，供运行时解析与后续设计快照共用。
 */
package com.lzq.dusk.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.lzq.dusk.ui.token.*
import org.junit.Assert.*
import org.junit.Test

class DuskSkinResolverTest {
    @Test fun contrastIsSymmetricAndRejectsEitherTranslucentInput() {
        val gray = Color(0xFF808080)
        assertEquals(1f, duskContrast(gray, gray), 0f)
        assertEquals(5.3172f, duskContrast(gray, Color.Black), 0.001f)
        assertEquals(duskContrast(gray, Color.Black), duskContrast(Color.Black, gray), 0f)
        val translucent = gray.copy(alpha = 0.99f)
        assertThrows(IllegalArgumentException::class.java) { duskContrast(translucent, gray) }
        assertThrows(IllegalArgumentException::class.java) { duskContrast(gray, translucent) }
    }

    @Test fun everyContrastAndReducedMotionSourceIsMonotone() {
        for (options in listOf(false, true)) for (system in listOf(false, true)) for (policy in listOf(false, true)) {
            for (explicitReduced in listOf(false, true)) for (systemReduced in listOf(false, true)) {
                val result = resolveDuskTheme(DuskSkins.Neutral, false, DuskThemeOptions(highContrast = options),
                    DuskGlassPolicy(highContrast = policy), system, explicitReduced, systemReduced)
                assertEquals(options || system || policy, result.highContrast)
                assertEquals(explicitReduced || systemReduced, result.reducedMotion)
                if (result.highContrast) assertTrue(result.colors.onSurface == Color.Black || result.colors.onSurface == Color.White)
                assertSame(DuskTokenSet.Default, result.tokens)
            }
        }
    }

    @Test fun dynamicSelectionRecordsApplicationAndBrandOverrideRetainsTokens() {
        val skin = DuskSkins.brand("custom", Color.Red)
        val injected = DuskBrandPalette(Color.Green).light
        for (dark in listOf(false, true)) for (requested in listOf(false, true)) for (available in listOf(false, true)) {
            val result = resolveDuskTheme(skin, dark, DuskThemeOptions(dynamicColor = requested), dynamicScheme = if (available) injected else null)
            assertEquals(requested, result.dynamicColorRequested)
            assertEquals(requested && available, result.dynamicColorApplied)
            assertEquals((if (requested && available) injected else if (dark) skin.dark else skin.light).primary, result.colors.primary)
            assertSame(skin.tokens, result.tokens)
        }
        val brand = resolveDuskTheme(skin, false, DuskThemeOptions(dynamicColor = true), dynamicScheme = injected,
            consumeDynamic = false, schemeOverride = DuskBrandPalette(Color.Blue).light)
        assertFalse(brand.dynamicColorRequested)
        assertFalse(brand.dynamicColorApplied)
        assertEquals(DuskBrandPalette(Color.Blue).light.primary, brand.colors.primary)
    }

    @Test fun customGlassUsesRegisteredBaseElevationAndRejectsImpossibleHighlights() {
        val material = DuskGlassMaterialTokens(DuskGlassBase.SURFACE, 1f, 1f, 19.dp)
        val glass = DuskGlassTokens(tinted = material, highlightWhiteAlpha = 0f, highlightBlackAlpha = 0f)
        val colors = resolveDuskGlassColors(DuskGlassMaterial.TINTED, DuskLightColorScheme, false, glass)
        assertEquals(DuskLightColorScheme.surface, colors.fill)
        assertEquals(DuskLightColorScheme.onSurface, colors.content)
        assertEquals(19.dp, colors.elevation)
        assertEquals(1f, resolveDuskGlassColors(DuskGlassMaterial.TINTED, DuskLightColorScheme, true, glass).fill.alpha, 0f)
        val error = assertThrows(IllegalArgumentException::class.java) {
            DuskSkin("impossible", DuskLightColorScheme, DuskDarkColorScheme,
                DuskTokenSet(glass = DuskGlassTokens(highlightWhiteAlpha = 1f, highlightBlackAlpha = 1f)))
        }
        assertTrue(error.message.orEmpty().contains("dusk.glass.material."))
    }
}

