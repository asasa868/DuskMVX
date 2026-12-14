/**
 * @projectName com.lzq.dusk.ui.theme
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 21:45
 * @version 2.6.0
 * @description: 品牌主题生成
 *
 * 对亮暗底色分别求满足对比度的最近色阶，内容色从黑白中选择对比更高的一侧。
 */
package com.lzq.dusk.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.lzq.dusk.ui.token.DuskShapes

/** 不透明前景与背景的相对亮度对比。 */
fun duskContrast(a: Color, b: Color): Float {
    require(a.alpha == 1f && b.alpha == 1f)
    val x = a.luminance()
    val y = b.luminance()
    return (maxOf(x, y) + 0.05f) / (minOf(x, y) + 0.05f)
}

private fun ink(fill: Color): Color = if (duskContrast(fill, Color.Black) >= duskContrast(fill, Color.White)) Color.Black else Color.White

/** 品牌色统一按不透明色处理，主按钮、图标、选中态与提示容器共享生成结果。 */
class DuskBrandPalette(private val seed: Color) {
    init { require(seed.isSpecified) }

    private fun build(base: ColorScheme): ColorScheme {
        val color = seed.copy(alpha = 1f)
        val target = ink(base.surface)
        val primary = (0..100).asSequence().map { lerp(color, target, it / 100f) }.first {
            duskContrast(it, base.surface) >= 4.5f && duskContrast(it, base.background) >= 4.5f
        }
        val container = lerp(base.surface, primary, 0.2f)
        val secondary = lerp(primary, target, 0.2f)
        return base.copy(
            primary = primary, onPrimary = ink(primary), surfaceTint = primary,
            primaryContainer = container, onPrimaryContainer = ink(container),
            secondary = secondary, onSecondary = ink(secondary),
            secondaryContainer = container, onSecondaryContainer = ink(container),
            outline = secondary,
        )
    }

    val light = build(DuskLightColorScheme)
    val dark = build(DuskDarkColorScheme)
}

/** 从一个品牌色生成两套配色，切换模式不重复计算。 */
@Composable
fun DuskBrandTheme(seed: Color, dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val palette = remember(seed) { DuskBrandPalette(seed) }
    MaterialTheme(colorScheme = if (dark) palette.dark else palette.light, shapes = DuskShapes.material, content = content)
}
