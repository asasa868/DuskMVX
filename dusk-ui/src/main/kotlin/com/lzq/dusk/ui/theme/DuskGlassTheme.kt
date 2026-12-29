/**
 * @projectName com.lzq.dusk.ui.theme
 * @author Lzq
 * @date : Created by Lzq on 2026/12/22 12:30
 * @version 2.10.0
 * @description: 通用组件玻璃主题显式开关
 *
 * 默认关闭时标准组件使用自绘中性表面；只有显式包裹后才启用玻璃材质与按压膨胀。
 */
package com.lzq.dusk.ui.theme

import androidx.annotation.UiThread
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf

/** 组件玻璃开关默认关闭，主题入口不会覆盖宿主已有的显式选择。 */
internal val LocalDuskGlassThemeEnabled = staticCompositionLocalOf { false }

/**
 * 显式启用或关闭标准组件的玻璃外观。
 *
 * 未包裹时组件不绘制玻璃填充、高光、阴影或玻璃按压膨胀；手动
 * [com.lzq.dusk.ui.component.glass.duskGlass] 与
 * [com.lzq.dusk.ui.component.glass.duskPressEffect] 不受开关影响。
 * 嵌套调用由最内层决定，`DuskTheme`、`DuskUiTheme` 与 `DuskBrandTheme`
 * 不会重置该状态。
 *
 * @param enabled 是否启用玻璃组件外观，默认启用。
 * @param content 页面内容。
 */
@UiThread
@Composable
fun DuskGlassTheme(enabled: Boolean = true, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalDuskGlassThemeEnabled provides enabled, content = content)
}
