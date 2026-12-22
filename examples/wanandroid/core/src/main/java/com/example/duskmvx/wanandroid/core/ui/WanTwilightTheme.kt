/**
 * @projectName com.example.duskmvx.wanandroid.core.ui
 * @author Lzq
 * @date : Created by Lzq on 2026/12/22 12:50
 * @version 2.10.0
 * @description: 示例侧暮光品牌色板与主题
 *
 * 通用库默认主题保持中性，暮光固定色板、种子生成与高对比适配只属于示例应用。
 */
package com.example.duskmvx.wanandroid.core.ui

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.lerp
import com.lzq.dusk.ui.theme.LocalDuskThemeOptions
import com.lzq.dusk.ui.theme.duskContrast
import com.lzq.dusk.ui.token.DuskShapes
import com.lzq.dusk.ui.token.DuskTypography
import com.lzq.dusk.ui.token.LocalDuskGlassPolicy

/** 示例亮色暮光配色。 */
val WanTwilightLightColorScheme: ColorScheme = lightColorScheme(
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

/** 示例暗色暮光配色。 */
val WanTwilightDarkColorScheme: ColorScheme = darkColorScheme(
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

private fun twilightInk(fill: Color): Color =
    if (duskContrast(fill, Color.Black) >= duskContrast(fill, Color.White)) Color.Black else Color.White

/**
 * 示例专用暮光种子生成器。
 *
 * @param seed 任意不透明主色种子。
 */
class WanTwilightPalette(private val seed: Color) {
    init {
        require(seed.isSpecified) { "种子色必须有效" }
    }

    private fun build(base: ColorScheme): ColorScheme {
        val color = seed.copy(alpha = 1f)
        val target = twilightInk(base.surface)
        val primary = (0..100).asSequence().map { lerp(color, target, it / 100f) }.first {
            duskContrast(it, base.surface) >= 4.5f && duskContrast(it, base.background) >= 4.5f
        }
        val container = lerp(base.surface, primary, 0.2f)
        val secondary = lerp(primary, target, 0.2f)
        return base.copy(
            primary = primary,
            onPrimary = twilightInk(primary),
            surfaceTint = primary,
            primaryContainer = container,
            onPrimaryContainer = twilightInk(container),
            secondary = secondary,
            onSecondary = twilightInk(secondary),
            secondaryContainer = container,
            onSecondaryContainer = twilightInk(container),
            outline = secondary,
        )
    }

    /** 亮色暮光方案。 */
    val light: ColorScheme = build(WanTwilightLightColorScheme)

    /** 暗色暮光方案。 */
    val dark: ColorScheme = build(WanTwilightDarkColorScheme)
}

/**
 * 应用示例侧暮光基础色板。
 *
 * @param dark 是否使用暗色。
 * @param content 页面内容。
 */
@Composable
fun WanTwilightTheme(dark: Boolean, content: @Composable () -> Unit) {
    WanTwilightScheme(
        scheme = if (dark) WanTwilightDarkColorScheme else WanTwilightLightColorScheme,
        content = content,
    )
}

/**
 * 应用示例侧暮光种子主题。
 *
 * @param seed 主色种子。
 * @param dark 是否使用暗色。
 * @param content 页面内容。
 */
@Composable
fun WanTwilightBrandTheme(seed: Color, dark: Boolean = false, content: @Composable () -> Unit) {
    val palette = remember(seed) { WanTwilightPalette(seed) }
    WanTwilightScheme(scheme = if (dark) palette.dark else palette.light, content = content)
}

@Composable
private fun WanTwilightScheme(scheme: ColorScheme, content: @Composable () -> Unit) {
    val high = LocalDuskThemeOptions.current.highContrast || LocalDuskGlassPolicy.current.highContrast
    val resolved = if (high) {
        scheme.copy(
            onSurface = twilightInk(scheme.surface),
            onBackground = twilightInk(scheme.background),
            onSurfaceVariant = twilightInk(scheme.surfaceVariant),
            onPrimary = twilightInk(scheme.primary),
            onPrimaryContainer = twilightInk(scheme.primaryContainer),
            onSecondaryContainer = twilightInk(scheme.secondaryContainer),
        )
    } else {
        scheme
    }
    MaterialTheme(
        colorScheme = resolved,
        typography = DuskTypography.material,
        shapes = DuskShapes.material,
        content = content,
    )
}
