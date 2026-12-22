/**
 * @projectName com.lzq.dusk.ui.theme
 * @author Lzq
 * @date : Created by Lzq on 2026/12/16 15:00
 * @version 2.9.0
 * @description: 动态色与高对比主题选项
 *
 * 原有主题入口保持兼容，宿主通过组合环境选择系统动态色及高对比显示。
 */
package com.lzq.dusk.ui.theme

import android.database.ContentObserver
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.lzq.dusk.ui.token.*

/** 动态色默认关闭以保持默认外观，显式高对比与系统设置取更严格的一侧。 */
@Immutable
data class DuskThemeOptions(val dynamicColor: Boolean = false, val highContrast: Boolean = false)

/** 在主题外提供选项，现有主题函数签名保持不变。 */
val LocalDuskThemeOptions = compositionLocalOf { DuskThemeOptions() }

@Composable
internal fun duskColorScheme(dark: Boolean): ColorScheme {
    val context = LocalContext.current
    return if (LocalDuskThemeOptions.current.dynamicColor && Build.VERSION.SDK_INT >= 31) {
        if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else if (dark) DuskDarkColorScheme else DuskLightColorScheme
}

@Composable
internal fun DuskThemeContent(scheme: ColorScheme, content: @Composable () -> Unit) {
    val reduced = duskReducedMotion()
    val resolver = LocalContext.current.contentResolver
    val systemHighContrast by produceState(false, resolver) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                value = Settings.Secure.getInt(resolver, "high_text_contrast_enabled", 0) != 0
            }
        }
        resolver.registerContentObserver(Settings.Secure.getUriFor("high_text_contrast_enabled"), false, observer)
        observer.onChange(false)
        awaitDispose { resolver.unregisterContentObserver(observer) }
    }
    val policy = LocalDuskGlassPolicy.current
    val high = policy.highContrast || LocalDuskThemeOptions.current.highContrast || systemHighContrast
    val colors = if (high) scheme.copy(
        onSurface = contrastInk(scheme.surface),
        onBackground = contrastInk(scheme.background),
        onSurfaceVariant = contrastInk(scheme.surfaceVariant),
        onPrimary = contrastInk(scheme.primary),
        onPrimaryContainer = contrastInk(scheme.primaryContainer),
        onSecondaryContainer = contrastInk(scheme.secondaryContainer),
    ) else scheme
    CompositionLocalProvider(
        LocalDuskGlassPolicy provides policy.copy(highContrast = high),
        LocalDuskResolvedMotion provides reduced,
    ) {
        MaterialTheme(colorScheme = colors, typography = DuskTypography.material, shapes = DuskShapes.material, content = content)
    }
}

private fun contrastInk(fill: Color): Color =
    if (duskContrast(fill, Color.Black) >= duskContrast(fill, Color.White)) Color.Black else Color.White
