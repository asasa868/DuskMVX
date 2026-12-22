/**
 * @projectName com.lzq.dusk.ui.theme
 * @author Lzq
 * @date : Created by Lzq on 2026/12/22 13:00
 * @version 2.10.0
 * @description: 中性默认主题契约测试
 *
 * 验证默认亮暗方案不再沿用暮光品牌色，同时覆盖文字、容器、轮廓与错误态对比度。
 */
package com.lzq.dusk.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DuskThemeContractTest {
    @Test
    fun defaultSchemesAreNeutralAndMeetContrast() {
        val twilight = setOf(
            Color(0xFF17685F),
            Color(0xFFA0D5C8),
            Color(0xFFF3F6F5),
            Color(0xFF101716),
        )
        for (scheme in listOf(DuskLightColorScheme, DuskDarkColorScheme)) {
            assertFalse("默认主色不得沿用暮光青绿", scheme.primary in twilight)
            assertFalse("默认背景不得沿用暮光色板", scheme.background in twilight)
            assertFalse("默认表面不得沿用暮光色板", scheme.surface in twilight)
            val pairs = listOf(
                scheme.primary to scheme.onPrimary,
                scheme.primaryContainer to scheme.onPrimaryContainer,
                scheme.secondary to scheme.onSecondary,
                scheme.secondaryContainer to scheme.onSecondaryContainer,
                scheme.tertiary to scheme.onTertiary,
                scheme.tertiaryContainer to scheme.onTertiaryContainer,
                scheme.background to scheme.onBackground,
                scheme.surface to scheme.onSurface,
                scheme.surfaceVariant to scheme.onSurfaceVariant,
                scheme.error to scheme.onError,
                scheme.errorContainer to scheme.onErrorContainer,
                scheme.inverseSurface to scheme.inverseOnSurface,
            )
            for ((foreground, background) in pairs) {
                assertTrue(
                    "默认主题对比度不足：$foreground on $background = ${duskContrast(foreground, background)}",
                    duskContrast(foreground, background) >= 4.5f,
                )
            }
            assertTrue("轮廓边界对比度不足", duskContrast(scheme.outline, scheme.surface) >= 3f)
        }
    }

    @Test
    fun seedGeneratorStartsWithNeutralBaseSchemes() {
        val palette = DuskBrandPalette(Color(0xFF146C63))
        assertTrue(palette.light.background == DuskLightColorScheme.background)
        assertTrue(palette.light.surface == DuskLightColorScheme.surface)
        assertTrue(palette.dark.background == DuskDarkColorScheme.background)
        assertTrue(palette.dark.surface == DuskDarkColorScheme.surface)
        for (scheme in listOf(palette.light, palette.dark)) {
            assertTrue(duskContrast(scheme.primary, scheme.surface) >= 4.5f)
            assertTrue(duskContrast(scheme.onSurface, scheme.surface) >= 4.5f)
            assertTrue(duskContrast(scheme.outline, scheme.surface) >= 3f)
        }
    }
}
