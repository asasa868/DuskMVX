/**
 * @projectName com.example.duskmvx.wanandroid.ui.visual
 * @author Lzq
 * @date : Created by Lzq on 2026/12/22 12:55
 * @version 2.10.0
 * @description: 视觉测试专用暮光基线主题
 *
 * 冻结 2.9 暮光品牌色板作为示例截图输入，通用库保持中性默认，不耦合该品牌配色。
 */
package com.example.duskmvx.wanandroid.ui.visual

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.lerp
import com.lzq.dusk.ui.theme.duskContrast
import com.lzq.dusk.ui.token.DuskShapes
import com.lzq.dusk.ui.token.DuskTypography

private val WanVisualLight = lightColorScheme(
    primary = Color(0xFF17685F),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD7EDE5),
    onPrimaryContainer = Color(0xFF123C34),
    secondary = Color(0xFF46675C),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE1EBE4),
    onSecondaryContainer = Color(0xFF263E34),
    tertiary = Color(0xFF7A5735),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFF1E3D1),
    onTertiaryContainer = Color(0xFF503B22),
    background = Color(0xFFF3F6F5),
    onBackground = Color(0xFF192A27),
    surface = Color(0xFFFCFDFC),
    onSurface = Color(0xFF192A27),
    surfaceVariant = Color(0xFFE6EDE9),
    onSurfaceVariant = Color(0xFF4B605A),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF8FAF8),
    surfaceContainer = Color(0xFFEDF2EE),
    surfaceContainerHigh = Color(0xFFE6EDE8),
    surfaceContainerHighest = Color(0xFFDDE7E0),
    outline = Color(0xFF6C8078),
    outlineVariant = Color(0xFFD5E0D9),
    surfaceTint = Color(0xFF17685F),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
)

private val WanVisualDark = darkColorScheme(
    primary = Color(0xFFA0D5C8),
    onPrimary = Color(0xFF073A30),
    primaryContainer = Color(0xFF244D42),
    onPrimaryContainer = Color(0xFFD7EDE5),
    secondary = Color(0xFFB4CDBE),
    onSecondary = Color(0xFF213A2E),
    secondaryContainer = Color(0xFF30483C),
    onSecondaryContainer = Color(0xFFD8E9DD),
    tertiary = Color(0xFFE5C29C),
    onTertiary = Color(0xFF432C13),
    tertiaryContainer = Color(0xFF594126),
    onTertiaryContainer = Color(0xFFF5DFC5),
    background = Color(0xFF101716),
    onBackground = Color(0xFFE3EDE8),
    surface = Color(0xFF18201E),
    onSurface = Color(0xFFE3EDE8),
    surfaceVariant = Color(0xFF35473F),
    onSurfaceVariant = Color(0xFFB5C7BF),
    surfaceContainerLowest = Color(0xFF0C1210),
    surfaceContainerLow = Color(0xFF141D19),
    surfaceContainer = Color(0xFF1D2822),
    surfaceContainerHigh = Color(0xFF26332B),
    surfaceContainerHighest = Color(0xFF304036),
    outline = Color(0xFF8A9F93),
    outlineVariant = Color(0xFF3C4E43),
    surfaceTint = Color(0xFFA0D5C8),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
)

private fun visualInk(fill: Color): Color =
    if (duskContrast(fill, Color.Black) >= duskContrast(fill, Color.White)) Color.Black else Color.White

private class WanVisualPalette(private val seed: Color) {
    init {
        require(seed.isSpecified)
    }

    private fun build(base: ColorScheme): ColorScheme {
        val color = seed.copy(alpha = 1f)
        val target = visualInk(base.surface)
        val primary = (0..100).asSequence().map { lerp(color, target, it / 100f) }.first {
            duskContrast(it, base.surface) >= 4.5f && duskContrast(it, base.background) >= 4.5f
        }
        val container = lerp(base.surface, primary, 0.2f)
        val secondary = lerp(primary, target, 0.2f)
        return base.copy(
            primary = primary,
            onPrimary = visualInk(primary),
            surfaceTint = primary,
            primaryContainer = container,
            onPrimaryContainer = visualInk(container),
            secondary = secondary,
            onSecondary = visualInk(secondary),
            secondaryContainer = container,
            onSecondaryContainer = visualInk(container),
            outline = secondary,
        )
    }

    val light = build(WanVisualLight)
    val dark = build(WanVisualDark)
}

@Composable
internal fun WanVisualTwilightTheme(
    seed: Color,
    dark: Boolean,
    content: @Composable () -> Unit,
) {
    val palette = remember(seed) { WanVisualPalette(seed) }
    MaterialTheme(
        colorScheme = if (dark) palette.dark else palette.light,
        typography = DuskTypography.material,
        shapes = DuskShapes.material,
        content = content,
    )
}
