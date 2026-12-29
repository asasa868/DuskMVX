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

import androidx.annotation.UiThread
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
import androidx.compose.ui.platform.LocalContext
import com.lzq.dusk.ui.token.*

/** 动态色默认关闭以保持默认外观，显式高对比与系统设置取更严格的一侧。 */
@Immutable
data class DuskThemeOptions(val dynamicColor: Boolean = false, val highContrast: Boolean = false)

/** 在主题外提供选项，现有主题函数签名保持不变。 */
val LocalDuskThemeOptions = compositionLocalOf { DuskThemeOptions() }.also { options ->
    // 宿主可直接提供选项而不进入主题，必须在玻璃实际读取的位置合并最近的作用域。
    bindDuskGlassPolicy(compositionLocalWithComputedDefaultOf {
        val policy = LocalDuskGlassPolicy.currentValue
        val high = resolveDuskHighContrast(options.currentValue, policy, LocalDuskResolvedTheme.currentValue?.highContrast == true)
        if (policy.highContrast == high) policy else policy.copy(highContrast = high)
    })
}

internal fun resolveDuskHighContrast(options: DuskThemeOptions, policy: DuskGlassPolicy, required: Boolean): Boolean =
    options.highContrast || policy.highContrast || required

@UiThread
@Composable
internal fun duskColorScheme(dark: Boolean): ColorScheme {
    val context = LocalContext.current
    return if (LocalDuskThemeOptions.current.dynamicColor && Build.VERSION.SDK_INT >= 31) {
        if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else if (dark) DuskDarkColorScheme else DuskLightColorScheme
}

@UiThread
@Composable
internal fun DuskRuntimeTheme(
    skin: DuskSkin,
    dark: Boolean,
    consumeDynamic: Boolean = true,
    schemeOverride: ColorScheme? = null,
    content: @Composable () -> Unit,
) {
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
    val options = LocalDuskThemeOptions.current
    val inherited = LocalDuskResolvedTheme.current
    val dynamic = if (consumeDynamic && options.dynamicColor && Build.VERSION.SDK_INT >= 31) duskColorScheme(dark) else null
    val resolved = resolveDuskTheme(skin, dark, options, policy,
        systemHighContrast || inherited?.highContrast == true, reduced, false, dynamic, consumeDynamic, schemeOverride)
    DuskThemeContent(resolved, content)
}

@UiThread
@Composable
internal fun DuskThemeContent(resolved: DuskResolvedTheme, content: @Composable () -> Unit) {
    val policy = LocalDuskGlassPolicy.current
    CompositionLocalProvider(
        LocalDuskGlassPolicy provides policy.copy(highContrast = resolved.highContrast),
        LocalDuskResolvedMotion provides resolved.reducedMotion,
        LocalDuskResolvedTokens provides resolved.tokens,
        LocalDuskResolvedTheme provides resolved,
    ) {
        MaterialTheme(colorScheme = resolved.colors, typography = resolved.tokens.typography.material,
            shapes = resolved.tokens.shapes.material, content = content)
    }
}
