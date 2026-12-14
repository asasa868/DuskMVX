/**
 * @projectName com.lzq.dusk.ui.theme
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 21:45
 * @version 2.6.0
 * @description: 品牌主题对比度门禁
 *
 * 同时检查按钮、文字、图标边界、错误态和选中态，覆盖极端种子色。
 */
package com.lzq.dusk.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.*
import org.junit.Test

class DuskBrandThemeTest {
    @Test fun contrastGuard() {
        assertEquals(21f, duskContrast(Color.White, Color.Black), 0.001f)
        assertThrows(IllegalArgumentException::class.java) { DuskBrandPalette(Color.Unspecified) }
        assertThrows(IllegalArgumentException::class.java) { duskContrast(Color.Transparent, Color.Black) }
        for (seed in listOf(Color.Black, Color.White, Color.Yellow, Color.Transparent, Color.Cyan, Color.Blue, Color.Gray, Color.Red)) {
            val palette = DuskBrandPalette(seed)
            for (scheme in listOf(palette.light, palette.dark)) with(scheme) {
                listOf(primary to onPrimary, secondary to onSecondary, onSurface to surface,
                    primaryContainer to onPrimaryContainer, error to onError, error to surface,
                    primary to background, primary to surface, onSurfaceVariant to surfaceVariant,
                    secondaryContainer to onSecondaryContainer).forEach { (a, b) ->
                    assertTrue("$seed $a $b", duskContrast(a, b) >= 4.5f)
                }
                assertTrue(duskContrast(outline, surface) >= 3f)
            }
        }
    }
}
