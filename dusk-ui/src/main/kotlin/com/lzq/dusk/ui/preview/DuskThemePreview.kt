/**
 * @projectName com.lzq.dusk.ui.preview
 * @author Lzq
 * @date "Created by Lzq on 2026/12/23 11:20"
 * @version 2.11.0
 * @description 固定输入的主题预览画布
 *
 * 隔离宿主外观策略，通过纯快照解析共享组件与设计令牌的主题环境。
 */
package com.lzq.dusk.ui.preview

import androidx.annotation.UiThread
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.lzq.dusk.ui.R
import com.lzq.dusk.ui.component.base.DuskText
import com.lzq.dusk.ui.theme.*
import com.lzq.dusk.ui.theme.export.DuskThemeExport
import com.lzq.dusk.ui.token.*

/**
 * 独立预览配置，不读取系统外观或动态色。
 * @param dark 是否选择暗色。
 * @param dynamicColor 是否请求显式动态色方案。
 * @param highContrast 是否提高对比度。
 * @param reducedMotion 是否立即完成组件动效。
 * @param glassEnabled 是否显示静态玻璃材质。
 * @param rtl 是否采用从右向左布局。
 * @param fontScale 画布内的绝对字体缩放，允许大字号。
 * @throws IllegalArgumentException 字体缩放非有限或不大于零时抛出。
 */
@Immutable
data class DuskThemePreviewConfig(
    val dark: Boolean = false,
    val dynamicColor: Boolean = false,
    val highContrast: Boolean = false,
    val reducedMotion: Boolean = true,
    val glassEnabled: Boolean = false,
    val rtl: Boolean = false,
    val fontScale: Float = 1f,
) {
    init {
        require(fontScale.isFinite() && fontScale > 0f) {
            resolveDuskUiError(null, "dusk_ui_error_preview_font_scale_must_positive_finite")
        }
    }
}

/**
 * 显式主题预览，仅改变画布子树，不注册观察者或访问容器。
 * @param skin 完整皮肤。
 * @param config 固定外观与布局配置。
 * @param dynamicColorScheme 调用方取得的动态色；请求但未提供时回退皮肤。
 * @param modifier 画布修饰符，宿主应提供有界高度。
 * @param content 画布内容，默认展示内部令牌与组件画廊。
 * @throws IllegalArgumentException 显式动态方案包含非法颜色时抛出。
 */
@UiThread
@Composable
fun DuskThemePreview(
    skin: DuskSkin,
    config: DuskThemePreviewConfig = DuskThemePreviewConfig(),
    dynamicColorScheme: ColorScheme? = null,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit = { DuskThemeTokenGallery() },
) {
    val snapshot = remember(skin, config, dynamicColorScheme) {
        DuskThemeExport.snapshot(skin, config.dark, config.highContrast, config.reducedMotion,
            config.glassEnabled, config.dynamicColor, dynamicColorScheme)
    }
    val density = LocalDensity.current
    CompositionLocalProvider(
        LocalDuskSkin provides skin,
        LocalDuskThemeOptions provides DuskThemeOptions(config.dynamicColor, config.highContrast),
        LocalDuskReducedMotion provides config.reducedMotion,
        LocalDuskResolvedMotion provides config.reducedMotion,
        LocalDuskGlassPolicy provides DuskGlassPolicy(effectsEnabled = false, scrolling = false, highContrast = config.highContrast),
        LocalDuskGlassThemeEnabled provides config.glassEnabled,
        LocalDensity provides Density(density.density, config.fontScale),
        LocalLayoutDirection provides if (config.rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
    ) {
        DuskThemeContent(snapshot.resolved) {
            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
            Column(modifier.background(MaterialTheme.colorScheme.background)) {
                if (snapshot.dynamicColorRequested && !snapshot.dynamicColorApplied) DuskText(
                    stringResource(R.string.dusk_ui_text_preview_dynamic_color_fallback),
                    color = MaterialTheme.colorScheme.onBackground,
                )
                DuskText(stringResource(R.string.dusk_ui_text_preview_static_glass_notice), color = MaterialTheme.colorScheme.onBackground,
                    style = MaterialTheme.typography.labelSmall)
                Box(Modifier.weight(1f).fillMaxWidth()) { content() }
            }
            }
        }
    }
}
